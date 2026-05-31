package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

class CommerceRepository(context: Context) {
    private val productDao = ProductDatabase.getDatabase(context).productDao()
    
    // In-Memory Hot Product Cache simulating Redis (<50ms reads)
    private val redisEmptyLikeCache = ConcurrentHashMap<String, ProductEntity>()

    val allProductsFlow: Flow<List<ProductEntity>> = productDao.getAllProductsFlow()
    val ingestionLogsFlow: Flow<List<IngestionLog>> = productDao.getIngestionLogsFlow()
    val trendingProductsFlow: Flow<List<ProductEntity>> = productDao.getTrendingProductsFlow()

    suspend fun getProductById(id: String): ProductEntity? {
        // Redis-style Cache hit
        redisEmptyLikeCache[id]?.let {
            Log.d("CommerceRepository", "Redis cache HIT for product: $id")
            return it
        }

        // Database read on cache miss
        val dbProduct = productDao.getProductById(id)
        if (dbProduct != null) {
            redisEmptyLikeCache[id] = dbProduct
        }
        return dbProduct
    }

    suspend fun getProductsByCategory(category: String): List<ProductEntity> {
        return productDao.getProductsByCategoryList(category)
    }

    suspend fun getProductsByRetailer(retailer: String): List<ProductEntity> {
        return productDao.getProductsByRetailerList(retailer)
    }

    suspend fun updatePriceAndAvailability(id: String, price: Double, availability: String): Boolean {
        val lastUpdated = System.currentTimeMillis()
        productDao.updatePriceAndAvailability(id, price, availability, lastUpdated)
        
        // Evict/Update cache
        val current = getProductById(id)
        if (current != null) {
            val updated = current.copy(price = price, availability = availability, lastUpdated = lastUpdated)
            redisEmptyLikeCache[id] = updated
            Log.d("CommerceRepository", "Redis cache UPDATED for product: $id")
            return true
        }
        return false
    }

    // Trigger local simulation of Flash Sale
    suspend fun triggerFlashSale(id: String, discountPercentage: Double): Boolean {
        val product = getProductById(id) ?: return false
        val originalPrice = if (product.originalPrice <= 0.0) product.price else product.originalPrice
        val salePrice = originalPrice * (1.0 - (discountPercentage / 100.0))
        val updated = product.copy(
            price = Math.round(salePrice * 100.0) / 100.0,
            originalPrice = originalPrice,
            lastUpdated = System.currentTimeMillis()
        )
        productDao.insertProduct(updated)
        redisEmptyLikeCache[id] = updated
        return true
    }

    suspend fun resetDiscounts(id: String): Boolean {
        val product = getProductById(id) ?: return false
        if (product.originalPrice > 0.0) {
            val updated = product.copy(
                price = product.originalPrice,
                originalPrice = 0.0,
                lastUpdated = System.currentTimeMillis()
            )
            productDao.insertProduct(updated)
            redisEmptyLikeCache[id] = updated
            return true
        }
        return false
    }

    /**
     * MODULE 3 & 7: SEARCH AND PRODUCT RANKING ENGINE
     * Query relevance matching, scoring based on rating, availability, price competitiveness
     */
    suspend fun searchAndRankProducts(
        queryString: String,
        categoryFilter: String?,
        minPrice: Double?,
        maxPrice: Double?,
        brandFilter: String?,
        sortBy: String // "relevance", "price_asc", "price_desc", "rating_desc", "trending"
    ): List<ProductEntity> {
        var products = productDao.getAllProductsList()

        // 1. Hard filters
        if (!categoryFilter.isNullOrBlank() && categoryFilter != "All") {
            products = products.filter { it.category.startsWith(categoryFilter) }
        }
        if (minPrice != null) {
            products = products.filter { it.price >= minPrice }
        }
        if (maxPrice != null) {
            products = products.filter { it.price <= maxPrice }
        }
        if (!brandFilter.isNullOrBlank() && brandFilter != "All") {
            products = products.filter { it.brand.equals(brandFilter, ignoreCase = true) }
        }

        // 2. Rank based on formula
        val searchTerms = queryString.lowercase().split("\\s+".toRegex()).filter { it.isNotBlank() }
        
        // Compute category averages for price competitiveness score
        val categoryAverages = products.groupBy { it.category }.mapValues { entry ->
            entry.value.map { it.price }.average()
        }

        data class ScoredProduct(val product: ProductEntity, val score: Double)

        val scoredList = products.map { prod ->
            var relevanceScore = 0.0
            
            if (searchTerms.isNotEmpty()) {
                val fullText = "${prod.name} ${prod.brand} ${prod.description} ${prod.category} ${prod.retailer}".lowercase()
                
                // Absolute exact match check
                if (prod.name.lowercase().contains(queryString.lowercase())) {
                    relevanceScore += 15.0
                }
                
                // Matches individual words
                for (term in searchTerms) {
                    if (prod.name.lowercase().contains(term)) {
                        relevanceScore += 5.0
                    }
                    if (prod.brand.lowercase().contains(term)) {
                        relevanceScore += 3.0
                    }
                    if (prod.category.lowercase().contains(term)) {
                        relevanceScore += 2.0
                    }
                    if (prod.description.lowercase().contains(term)) {
                        relevanceScore += 1.0
                    }
                    
                    // Fuzzy match (allow 1 character deviation for short terms, 2 for longer ones)
                    if (relevanceScore == 0.0) {
                        val nameWords = prod.name.lowercase().split("\\s+".toRegex())
                        for (word in nameWords) {
                            if (levenshteinDistance(word, term) <= (if (term.length > 5) 2 else 1)) {
                                relevanceScore += 2.0
                                break
                            }
                        }
                    }
                }
            } else {
                relevanceScore = 1.0 // Base relevance when no query
            }

            // Price competitiveness: Compare price with category average. Lower price gets boost.
            val catAvg = categoryAverages[prod.category] ?: prod.price
            val priceRatio = if (catAvg > 0.0) prod.price / catAvg else 1.0
            val competitivenessScore = if (priceRatio < 1.0) {
                (1.0 - priceRatio) * 10.0 // Discount boost: up to +10
            } else {
                0.0
            }

            // Availability multiplier: Penalty for out-of-stock items
            val availabilityMultiplier = when(prod.availability) {
                "in_stock" -> 1.0
                "low_stock" -> 0.75
                "out_of_stock" -> 0.1 // Pushes out of stock to the very bottom
                else -> 0.5
            }

            // Standard ranking formula
            // Score = [(Relevance * 8) + (Rating * 4) + Competitiveness] * AvailabilityMultiplier
            val baseScore = (relevanceScore * 8.0) + (prod.rating * 4.0) + competitivenessScore
            val finalScore = baseScore * availabilityMultiplier

            ScoredProduct(prod, finalScore)
        }

        // 3. Sorting routing
        val sortedList = when (sortBy) {
            "relevance" -> scoredList.sortedByDescending { it.score }.map { it.product }
            "price_asc" -> scoredList.map { it.product }.sortedBy { it.price }
            "price_desc" -> scoredList.map { it.product }.sortedByDescending { it.price }
            "rating_desc" -> scoredList.map { it.product }.sortedByDescending { it.rating }
            "trending" -> scoredList.map { it.product }.sortedByDescending { it.trendingScore }
            else -> scoredList.sortedByDescending { it.score }.map { it.product }
        }

        return sortedList
    }

    /**
     * Autocomplete suggestion generator (Module 3)
     */
    suspend fun getAutocompleteSuggestions(query: String): List<String> {
        if (query.length < 2) return emptyList()
        val products = productDao.getAllProductsList()
        val q = query.lowercase()
        
        val suggestions = mutableSetOf<String>()
        for (prod in products) {
            if (prod.name.lowercase().startsWith(q)) {
                suggestions.add(prod.name)
            }
            if (prod.brand.lowercase().startsWith(q)) {
                suggestions.add(prod.brand)
            }
            if (suggestions.size >= 5) break
        }
        
        // Add categories if matching
        if (suggestions.size < 5) {
            for (prod in products) {
                val catLast = prod.category.split(".").lastOrNull() ?: ""
                if (catLast.startsWith(q)) {
                    suggestions.add(catLast.replaceFirstChar { it.uppercase() })
                }
                if (suggestions.size >= 6) break
            }
        }
        
        return suggestions.toList()
    }

    /**
     * MODULE 1: PRODUCT INGESTION & NORMALIZATION ENGINE
     * Parses custom retailer feeds and converts to standard schema format.
     */
    suspend fun ingestRetailerFeed(
        retailer: String,
        sourceType: String, // "CSV" or "JSON"
        feedContent: String
    ): IngestionLog {
        var itemsProcessed = 0
        val productsToUpsert = mutableListOf<ProductEntity>()
        var errorMessageLog = ""

        try {
            if (sourceType.equals("CSV", ignoreCase = true)) {
                // Expected Headers: SKU,ItemName,BrandName,Price,InStock,CatPath,Desc,RatingScale
                val reader = BufferedReader(StringReader(feedContent))
                val headerLine = reader.readLine() // Read header
                if (headerLine != null) {
                    var lineNum = 2
                    var line = reader.readLine()
                    while (line != null) {
                        val tokens = parseCsvLine(line)
                        if (tokens.size >= 7) {
                            val sku = tokens.getOrNull(0)?.trim() ?: ""
                            val rawName = tokens.getOrNull(1)?.trim() ?: ""
                            val rawBrand = tokens.getOrNull(2)?.trim() ?: "Generic"
                            val rawPrice = tokens.getOrNull(3)?.trim()?.toDoubleOrNull() ?: 0.0
                            val inStockStr = tokens.getOrNull(4)?.trim() ?: "yes"
                            val rawCategory = tokens.getOrNull(5)?.trim() ?: "other"
                            val desc = tokens.getOrNull(6)?.trim() ?: ""
                            val ratingStr = tokens.getOrNull(7)?.trim()?.toDoubleOrNull() ?: 4.0

                            if (sku.isNotBlank() && rawName.isNotBlank()) {
                                // MODULE 8: TAXONOMY ENGINE (Standardizes Category paths)
                                val standardCategory = standardizeCategory(rawCategory)

                                // Standardize items to standardized availability
                                val availability = when {
                                    inStockStr.equals("no", ignoreCase = true) || inStockStr.equals("out", ignoreCase = true) -> "out_of_stock"
                                    inStockStr.equals("low", ignoreCase = true) -> "low_stock"
                                    else -> "in_stock"
                                }

                                // Create standard normalized product entity
                                val product = ProductEntity(
                                    id = "${retailer.lowercase().replace(" ", "_")}_$sku",
                                    name = rawName,
                                    brand = rawBrand,
                                    price = rawPrice,
                                    currency = "GBP", // Base currency standard
                                    availability = availability,
                                    category = standardCategory,
                                    images = "https://images.unsplash.com/photo-1546435770-a3e426bf472b?w=400", // standard default image
                                    description = desc,
                                    rating = ratingStr,
                                    retailer = retailer,
                                    trendingScore = (4..8).random().toDouble(),
                                    lastUpdated = System.currentTimeMillis()
                                )
                                productsToUpsert.add(product)
                                itemsProcessed++
                            }
                        } else {
                            errorMessageLog += "Line $lineNum skipped: insufficient columns. "
                        }
                        line = reader.readLine()
                        lineNum++
                    }
                }
            } else if (sourceType.equals("JSON", ignoreCase = true)) {
                // Expected formatting: Array of items, e.g. [{"id": "...", "title": "...", "maker": "...", ...}]
                val root = JSONArray(feedContent)
                for (i in 0 until root.length()) {
                    val obj = root.getJSONObject(i)
                    
                    // Parse various known retailer variants to unify
                    val id = obj.optString("id", obj.optString("sku", ""))
                    val title = obj.optString("title", obj.optString("name", ""))
                    val brand = obj.optString("brand", obj.optString("maker", obj.optString("manufacturer", "Generic")))
                    val price = obj.optDouble("price", obj.optDouble("retail_price", obj.optDouble("cost", 0.0)))
                    val stockCount = obj.optInt("stock_count", obj.optInt("quantity", if (obj.optBoolean("in_stock", true)) 10 else 0))
                    val dept = obj.optString("category", obj.optString("department", "general"))
                    val desc = obj.optString("description", obj.optString("desc", ""))
                    val rating = obj.optDouble("rating", 4.2)

                    if (id.isNotBlank() && title.isNotBlank()) {
                        val availability = when {
                            stockCount <= 0 -> "out_of_stock"
                            stockCount < 5 -> "low_stock"
                            else -> "in_stock"
                        }
                        val standardCategory = standardizeCategory(dept)

                        val product = ProductEntity(
                            id = "${retailer.lowercase().replace(" ", "_")}_$id",
                            name = title,
                            brand = brand,
                            price = price,
                            currency = "GBP",
                            availability = availability,
                            category = standardCategory,
                            images = "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=400",
                            description = desc,
                            rating = rating,
                            retailer = retailer,
                            trendingScore = (5..10).random().toDouble(),
                            lastUpdated = System.currentTimeMillis()
                        )
                        productsToUpsert.add(product)
                        itemsProcessed++
                    }
                }
            }

            if (productsToUpsert.isNotEmpty()) {
                productDao.insertProducts(productsToUpsert)
                // Invalidate all caches for these products
                for (p in productsToUpsert) {
                    redisEmptyLikeCache[p.id] = p
                }
            }

            val log = IngestionLog(
                retailer = retailer,
                sourceType = sourceType,
                itemsProcessed = itemsProcessed,
                status = "SUCCESS",
                details = "Successfully processed and normalized $itemsProcessed products into unified product graph. Errors/Notes: $errorMessageLog"
            )
            productDao.insertIngestionLog(log)
            return log

        } catch (e: Exception) {
            e.printStackTrace()
            val errLog = IngestionLog(
                retailer = retailer,
                sourceType = sourceType,
                itemsProcessed = itemsProcessed,
                status = "ERROR",
                details = "Ingestion failed: ${e.message}. StackTrace snippet: ${e.stackTrace.take(2).joinToString()}"
            )
            productDao.insertIngestionLog(errLog)
            return errLog
        }
    }

    /**
     * MODULE 8: CATEGORY TAXONOMY ENGINE
     * Translates inconsistent retailer hierarchy strings into standardized categorizations.
     * Examples:
     *   "Electronics -> Audio -> Headphones" -> "electronics.audio.headphones"
     *   "Home / Kitchen Appliances / Coffee" -> "home.kitchen.appliances"
     *   "Audio -> Accessory" -> "electronics.audio.accessories"
     */
    fun standardizeCategory(rawPath: String): String {
        val clean = rawPath.replace("[/\\->]".toRegex(), ".").lowercase()
        val tokens = clean.split(".").map { it.trim() }.filter { it.isNotBlank() }
        
        if (tokens.isEmpty()) return "general.other"

        val t1 = tokens[0]
        return when {
            t1.contains("elect") || t1.contains("gadget") || t1.contains("tech") -> {
                val t2 = tokens.getOrNull(1) ?: "general"
                when {
                    t2.contains("audio") || t2.contains("sound") || t2.contains("headphone") || t2.contains("speaker") -> {
                        val t3 = tokens.getOrNull(2) ?: "accessory"
                        if (t3.contains("headphone") || t3.contains("earbud")) {
                            "electronics.audio.headphones"
                        } else if (t3.contains("speaker")) {
                            "electronics.audio.speakers"
                        } else {
                            "electronics.audio.accessories"
                        }
                    }
                    t2.contains("phone") || t2.contains("mobile") -> "electronics.mobile"
                    t2.contains("computer") || t2.contains("laptop") || t2.contains("pc") -> "electronics.computing"
                    else -> "electronics.general"
                }
            }
            t1.contains("home") || t1.contains("house") || t1.contains("living") -> {
                val t2 = tokens.getOrNull(1) ?: "general"
                when {
                    t2.contains("kitchen") || t2.contains("cook") -> "home.kitchen.appliances"
                    t2.contains("furnit") || t2.contains("bed") || t2.contains("sofa") -> "home.furniture"
                    t2.contains("decor") || t2.contains("light") -> "home.decor"
                    else -> "home.general"
                }
            }
            t1.contains("sport") || t1.contains("outdoor") || t1.contains("run") -> {
                "sports.outdoors"
            }
            t1.contains("cloth") || t1.contains("wear") || t1.contains("apparel") || t1.contains("fashion") -> {
                val t2 = tokens.getOrNull(1) ?: "clothing"
                if (t2.contains("shoe") || t2.contains("footwear")) {
                    "fashion.footwear"
                } else {
                    "fashion.apparel"
                }
            }
            else -> "general.other"
        }
    }

    // Helper: Parse comma separated value lines properly taking quotes into account
    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var currentToken = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '\"') {
                inQuotes = !inQuotes
            } else if (c == ',' && !inQuotes) {
                result.add(currentToken.toString())
                currentToken = StringBuilder()
            } else {
                currentToken.append(c)
            }
            i++
        }
        result.add(currentToken.toString())
        return result
    }

    // Helper: Levenshtein distance for fuzzy queries
    private fun levenshteinDistance(s: String, t: String): Int {
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length

        val d = Array(s.length + 1) { IntArray(t.length + 1) }

        for (i in 0..s.length) d[i][0] = i
        for (j in 0..t.length) d[0][j] = j

        for (i in 1..s.length) {
            for (j in 1..t.length) {
                val cost = if (s[i - 1] == t[j - 1]) 0 else 1
                d[i][j] = minOf(
                    d[i - 1][j] + 1,
                    d[i][j - 1] + 1,
                    d[i - 1][j - 1] + cost
                )
            }
        }
        return d[s.length][t.length]
    }

    // Setup initial API Keys and Seeds
    suspend fun seedMockDatabase() {
        // Only seed if empty
        val list = productDao.getAllProductsList()
        if (list.isNotEmpty()) return

        // 1. Core default API keys
        productDao.insertApiKey(ApiKeyEntity("key_zenith_ecom_9921", "Zenith Gadgets", rateLimitPerMin = 100))
        productDao.insertApiKey(ApiKeyEntity("key_aero_audio_3345", "Aero Audio", rateLimitPerMin = 40))
        productDao.insertApiKey(ApiKeyEntity("key_apex_bazaar_1120", "Apex Bazaar", rateLimitPerMin = 150))
        productDao.insertApiKey(ApiKeyEntity("key_nova_living_8876", "Nova Living", rateLimitPerMin = 80))

        // 2. Domain Whitelisting for signed widget embeds
        productDao.insertWhitelistedDomain(WhitelistedDomain("partnerblog.com", isSignedRequired = true, "sig_sec_partner_7721"))
        productDao.insertWhitelistedDomain(WhitelistedDomain("shopcompare.org", isSignedRequired = false, "sig_sec_compare_9981"))
        productDao.insertWhitelistedDomain(WhitelistedDomain("dealhub.net", isSignedRequired = true, "sig_sec_dealhub_1211"))

        // 3. Normalized Seed Products
        val seedProducts = listOf(
            ProductEntity(
                id = "zenith_p101",
                name = "Acoustix Pro Wireless Headphones",
                brand = "Zenith",
                price = 149.99,
                currency = "GBP",
                availability = "in_stock",
                category = "electronics.audio.headphones",
                images = "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=400",
                description = "Active noise cancelling premium over-ear headphones with 40-hour battery life.",
                rating = 4.8,
                retailer = "Zenith Gadgets",
                trendingScore = 95.0
            ),
            ProductEntity(
                id = "zenith_p102",
                name = "ZenBook Slim Ultra Ultrabook",
                brand = "Zenith",
                price = 899.00,
                currency = "GBP",
                availability = "in_stock",
                category = "electronics.computing",
                images = "https://images.unsplash.com/photo-1496181130204-7552cc15464f?w=400",
                description = "Thinnest 14 inch OLED display laptop with 16GB RAM and latest mobile chip.",
                rating = 4.5,
                retailer = "Zenith Gadgets",
                trendingScore = 88.0
            ),
            ProductEntity(
                id = "aero_p501",
                name = "AeroBuds Air In-Ear Earbuds",
                brand = "Aero",
                price = 79.99,
                currency = "GBP",
                availability = "in_stock",
                category = "electronics.audio.headphones",
                images = "https://images.unsplash.com/photo-1590658268037-6bf12165a8df?w=400",
                description = "Feather-light true wireless touch-control earbuds with micro dual-drivers.",
                rating = 4.3,
                retailer = "Aero Audio",
                trendingScore = 72.0
            ),
            ProductEntity(
                id = "aero_p502",
                name = "SoundBar 360 Theater System",
                brand = "Aero",
                price = 249.99,
                currency = "GBP",
                availability = "low_stock",
                category = "electronics.audio.speakers",
                images = "https://images.unsplash.com/photo-1545454675-3531b543be5d?w=400",
                description = "Fill your living room with spatial multi-dimensional audio with wireless subwoofer.",
                rating = 4.6,
                retailer = "Aero Audio",
                trendingScore = 64.0
            ),
            ProductEntity(
                id = "apex_p901",
                name = "Apex Chef Espresso Machine Duo",
                brand = "Apex",
                price = 399.00,
                currency = "GBP",
                availability = "in_stock",
                category = "home.kitchen.appliances",
                images = "https://images.unsplash.com/photo-1517701604599-bb29b565090c?w=400",
                description = "Professional grade dual-pump automatic espresso maker with integrated burr grinder.",
                rating = 4.9,
                retailer = "Apex Bazaar",
                trendingScore = 91.0
            ),
            ProductEntity(
                id = "apex_p902",
                name = "HyperFit Sports Smartwatch",
                brand = "Apex",
                price = 129.50,
                currency = "GBP",
                availability = "out_of_stock",
                category = "sports.outdoors",
                images = "https://images.unsplash.com/photo-1579586337278-3befd40fd17a?w=400",
                description = "Next-generation multi-sport GPS tracker, real-time stress advisor, and oxygen monitor.",
                rating = 4.1,
                retailer = "Apex Bazaar",
                trendingScore = 40.0
            ),
            ProductEntity(
                id = "nova_p301",
                name = "Nordic Velvet Lounge Ergonomic Chair",
                brand = "Nova",
                price = 189.00,
                currency = "GBP",
                availability = "in_stock",
                category = "home.furniture",
                images = "https://images.unsplash.com/photo-1567538096630-e0c55bd6374c?w=400",
                description = "Rich velvet design combined with solid oak legs. Built for hours of ergonomic leisure.",
                rating = 4.7,
                retailer = "Nova Living",
                trendingScore = 82.0
            ),
            ProductEntity(
                id = "nova_p302",
                name = "Aether Lumina Minimal Smart Lamp",
                brand = "Nova",
                price = 59.99,
                currency = "GBP",
                availability = "in_stock",
                category = "home.decor",
                images = "https://images.unsplash.com/photo-1507473885765-e6ed057f782c?w=400",
                description = "Dimmable warm glow task lamp featuring integrated smartphone wireless charge coil base.",
                rating = 4.4,
                retailer = "Nova Living",
                trendingScore = 78.0
            )
        )

        productDao.insertProducts(seedProducts)
        for (p in seedProducts) {
            redisEmptyLikeCache[p.id] = p
        }

        // Seed logs
        productDao.insertIngestionLog(
            IngestionLog(
                retailer = "SYSTEM_SEED",
                sourceType = "SQL",
                itemsProcessed = seedProducts.size,
                status = "SUCCESS",
                details = "Initialized standard product catalog with ${seedProducts.size} high-quality seed products."
            )
        )
    }
}
