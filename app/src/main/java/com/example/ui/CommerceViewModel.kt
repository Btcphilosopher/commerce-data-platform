package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiKeyEntity
import com.example.data.CommerceRepository
import com.example.data.IngestionLog
import com.example.data.ProductEntity
import com.example.data.ProductDatabase
import com.example.server.ApiLogEntry
import com.example.server.CommerceApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class CommerceViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CommerceRepository(application)
    private val apiService = CommerceApiService(repository)

    // Flow states linked to database
    val allProducts = repository.allProductsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val ingestionLogs = repository.ingestionLogsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val trendingProducts = repository.trendingProductsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    // Web Gateway Server States
    val isServerActive = apiService.isServerActive
    val serverPort = apiService.serverPort
    val apiLogs = apiService.apiLogs

    // Search and Filtering Parameters
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _searchCategory = MutableStateFlow("All")
    val searchCategory = _searchCategory.asStateFlow()

    private val _searchBrand = MutableStateFlow("All")
    val searchBrand = _searchBrand.asStateFlow()

    private val _minPrice = MutableStateFlow<Double?>(null)
    val minPrice = _minPrice.asStateFlow()

    private val _maxPrice = MutableStateFlow<Double?>(null)
    val maxPrice = _maxPrice.asStateFlow()

    private val _sortBy = MutableStateFlow("relevance") // "relevance", "price_asc", "price_desc", "rating_desc", "trending"
    val sortBy = _sortBy.asStateFlow()

    // Dynamically computed search state
    private val _searchResults = MutableStateFlow<List<ProductEntity>>(emptyList())
    val searchResults = _searchResults.asStateFlow()

    private val _autocompleteSuggestions = MutableStateFlow<List<String>>(emptyList())
    val autocompleteSuggestions = _autocompleteSuggestions.asStateFlow()

    // Ingestion Panel Simulation Variables
    private val _ingestRetailer = MutableStateFlow("Zenith Gadgets")
    val ingestRetailer = _ingestRetailer.asStateFlow()

    private val _ingestFormat = MutableStateFlow("CSV") // "CSV" or "JSON"
    val ingestFormat = _ingestFormat.asStateFlow()

    private val _ingestContent = MutableStateFlow("")
    val ingestContent = _ingestContent.asStateFlow()

    private val _isIngesting = MutableStateFlow(false)
    val isIngesting = _isIngesting.asStateFlow()

    // Embedding Widget Config Studio States
    private val _selectedWidgetProductId = MutableStateFlow("")
    val selectedWidgetProductId = _selectedWidgetProductId.asStateFlow()

    private val _widgetTheme = MutableStateFlow("light") // "light" or "dark"
    val widgetTheme = _widgetTheme.asStateFlow()

    private val _widgetShowPrice = MutableStateFlow(true)
    val widgetShowPrice = _widgetShowPrice.asStateFlow()

    private val _widgetShowRating = MutableStateFlow(true)
    val widgetShowRating = _widgetShowRating.asStateFlow()

    private val _widgetViewType = MutableStateFlow("card") // "card", "carousel"
    val widgetViewType = _widgetViewType.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Pre-seed mock values
            repository.seedMockDatabase()
            triggerSearch()
        }

        // Keep search results in sync whenever DB catalog products are modified
        viewModelScope.launch(Dispatchers.IO) {
            allProducts.collect {
                triggerSearch()
            }
        }

        // Set default text ingestion template and default web server
        updateIngestionTemplate()
        startServer()
    }

    fun triggerSearch() {
        viewModelScope.launch(Dispatchers.IO) {
            val query = _searchQuery.value
            val category = _searchCategory.value
            val min = _minPrice.value
            val max = _maxPrice.value
            val brand = _searchBrand.value
            val sort = _sortBy.value

            val catF = if (category == "All") null else category
            val brandF = if (brand == "All") null else brand

            val list = repository.searchAndRankProducts(query, catF, min, max, brandF, sort)
            _searchResults.value = list
        }
    }

    fun startServer(port: Int = 8899) {
        viewModelScope.launch(Dispatchers.IO) {
            apiService.startServer(port)
        }
    }

    fun stopServer() {
        apiService.stopServer()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        viewModelScope.launch(Dispatchers.IO) {
            _autocompleteSuggestions.value = repository.getAutocompleteSuggestions(query)
        }
        triggerSearch()
    }

    fun selectAutocomplete(suggestion: String) {
        _searchQuery.value = suggestion
        _autocompleteSuggestions.value = emptyList()
        triggerSearch()
    }

    fun updateCategory(category: String) {
        _searchCategory.value = category
        triggerSearch()
    }

    fun updateBrand(brand: String) {
        _searchBrand.value = brand
        triggerSearch()
    }

    fun updateMinPrice(price: Double?) {
        _minPrice.value = price
        triggerSearch()
    }

    fun updateMaxPrice(price: Double?) {
        _maxPrice.value = price
        triggerSearch()
    }

    fun updateSortBy(sort: String) {
        _sortBy.value = sort
        triggerSearch()
    }

    fun setIngestRetailer(retailer: String) {
        _ingestRetailer.value = retailer
    }

    fun setIngestFormat(format: String) {
        _ingestFormat.value = format
        updateIngestionTemplate()
    }

    fun setIngestContent(content: String) {
        _ingestContent.value = content
    }

    fun selectWidgetProduct(id: String) {
        _selectedWidgetProductId.value = id
    }

    fun setWidgetTheme(theme: String) {
        _widgetTheme.value = theme
    }

    fun setWidgetShowPrice(show: Boolean) {
        _widgetShowPrice.value = show
    }

    fun setWidgetShowRating(show: Boolean) {
        _widgetShowRating.value = show
    }

    fun setWidgetViewType(type: String) {
        _widgetViewType.value = type
    }

    fun triggerDeltaPriceUpdate(productId: String, customPrice: Double, availability: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = repository.updatePriceAndAvailability(productId, customPrice, availability)
            if (success) {
                val updated = repository.getProductById(productId)
                if (updated != null) {
                    apiService.broadcastPriceUpdate(updated)
                }
            }
        }
    }

    fun triggerCampaignDiscount(productId: String, discountPct: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = repository.triggerFlashSale(productId, discountPct)
            if (success) {
                val updated = repository.getProductById(productId)
                if (updated != null) {
                    apiService.broadcastPriceUpdate(updated)
                }
            }
        }
    }

    fun resetCampaignDiscount(productId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = repository.resetDiscounts(productId)
            if (success) {
                val updated = repository.getProductById(productId)
                if (updated != null) {
                    apiService.broadcastPriceUpdate(updated)
                }
            }
        }
    }

    fun runFeedsIngestion() {
        val retailer = _ingestRetailer.value
        val format = _ingestFormat.value
        val content = _ingestContent.value
        if (content.isBlank()) return

        _isIngesting.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val logResult = repository.ingestRetailerFeed(retailer, format, content)
            _isIngesting.value = false
            // Trigger UI update reset of search queries to fetch new items
            _searchQuery.value = ""
            triggerSearch()
        }
    }

    fun wipeCommerceCloud() {
        viewModelScope.launch(Dispatchers.IO) {
            // Clean up DB
            val db = ProductDatabase.getDatabase(getApplication())
            db.productDao().clearAllProducts()
            repository.seedMockDatabase()
            triggerSearch()
        }
    }

    private fun updateIngestionTemplate() {
        if (_ingestFormat.value == "CSV") {
            _ingestContent.value = """
                SKU,ItemName,BrandName,Price,InStock,CatPath,Desc,RatingScale
                BX-209,SonicWave SoundBar Elite,Aero,189.99,yes,Electronics -> Audio -> Speakers,Room-filling cinematic spatial audio,4.6
                E-882,AeroBuds Pro Gold Edition,Aero,112.50,low,Electronics -> Audio -> Headphones,Custom tuned audiophile golden frequency response,4.9
                K-11,KitchenGlow smart Kettle,Apex,49.00,yes,Home / Kitchen / Appliances,App-controlled rapid boils with temperature hold,4.2
                C-80,Apex Aero Sleep Bed Frame,Apex,299.00,no,Home / Bed / Furniture,Structural steel minimal assembly platform,4.4
            """.trimIndent()
        } else {
            _ingestContent.value = """
                [
                  {
                    "id": "ING_J901",
                    "title": "ZenAir Pocket Humidifier",
                    "brand": "Nova",
                    "price": 34.99,
                    "stock_count": 22,
                    "category": "Home / Living -> General Decor",
                    "description": "Silent micro-mist smart companion filter with organic wood trim.",
                    "rating": 4.5
                  },
                  {
                    "sku": "ING_J902",
                    "name": "SuperNova Studio Floodlight",
                    "brand": "Nova",
                    "price": 119.50,
                    "quantity": 3,
                    "category": "Home -> Lighting / Studio Decor",
                    "description": "Bi-color ultra-dense led soft panel for shadowless podcast streaming.",
                    "rating": 4.8
                  }
                ]
            """.trimIndent()
        }
    }

    override fun onCleared() {
        apiService.stopServer()
        super.onCleared()
    }
}
