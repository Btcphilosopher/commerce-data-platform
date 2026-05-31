package com.example.data

import androidx.room.*

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val brand: String,
    val price: Double,
    val currency: String,
    val availability: String, // "in_stock", "low_stock", "out_of_stock"
    val category: String, // e.g., "electronics.audio.headphones"
    val images: String, // Comma-separated image URLs
    val description: String,
    val rating: Double,
    val retailer: String,
    val trendingScore: Double = 0.0,
    val originalPrice: Double = 0.0, // Used for discount tracking
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(tableName = "ingestion_logs")
data class IngestionLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val retailer: String,
    val sourceType: String, // "CSV", "JSON", "Webhook"
    val itemsProcessed: Int,
    val status: String, // "SUCCESS", "ERROR"
    val details: String
)

@Entity(tableName = "api_keys")
data class ApiKeyEntity(
    @PrimaryKey val apiKey: String,
    val retailerName: String,
    val rateLimitPerMin: Int = 60,
    val isActive: Boolean = true
)

@Entity(tableName = "whitelisted_domains")
data class WhitelistedDomain(
    @PrimaryKey val domain: String,
    val isSignedRequired: Boolean = false,
    val widgetToken: String
)
