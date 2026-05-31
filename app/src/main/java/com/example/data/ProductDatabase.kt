package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY id ASC")
    fun getAllProductsFlow(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY id ASC")
    suspend fun getAllProductsList(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE category = :category ORDER BY id ASC")
    fun getProductsByCategoryFlow(category: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE category = :category ORDER BY id ASC")
    suspend fun getProductsByCategoryList(category: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE retailer = :retailer ORDER BY id ASC")
    suspend fun getProductsByRetailerList(retailer: String): List<ProductEntity>

    @Query("SELECT * FROM products ORDER BY trendingScore DESC LIMIT 10")
    fun getTrendingProductsFlow(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY trendingScore DESC LIMIT 10")
    suspend fun getTrendingProductsList(): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity)

    @Query("UPDATE products SET price = :price, availability = :availability, lastUpdated = :lastUpdated WHERE id = :id")
    suspend fun updatePriceAndAvailability(id: String, price: Double, availability: String, lastUpdated: Long)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: String)

    @Query("DELETE FROM products")
    suspend fun clearAllProducts()

    // Ingestion Log operations
    @Query("SELECT * FROM ingestion_logs ORDER BY timestamp DESC LIMIT 50")
    fun getIngestionLogsFlow(): Flow<List<IngestionLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngestionLog(log: IngestionLog)

    // API Key operations
    @Query("SELECT * FROM api_keys")
    suspend fun getApiKeys(): List<ApiKeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApiKey(key: ApiKeyEntity)

    // Whitelist operations
    @Query("SELECT * FROM whitelisted_domains")
    suspend fun getWhitelistedDomains(): List<WhitelistedDomain>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWhitelistedDomain(domain: WhitelistedDomain)
}

@Database(
    entities = [ProductEntity::class, IngestionLog::class, ApiKeyEntity::class, WhitelistedDomain::class],
    version = 1,
    exportSchema = false
)
abstract class ProductDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao

    companion object {
        @Volatile
        private var INSTANCE: ProductDatabase? = null

        fun getDatabase(context: Context): ProductDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ProductDatabase::class.java,
                    "commerce_platform_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
