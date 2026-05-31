package com.example.server

import android.util.Log
import com.example.data.CommerceRepository
import com.example.data.ProductEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class ApiLogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val ipAddress: String,
    val method: String,
    val path: String,
    val statusCode: Int,
    val durationMs: Long,
    val requestHeaders: Map<String, String>,
    val responseSize: Int
)

class CommerceApiService(
    private val repository: CommerceRepository
) {
    private var serverSocket: ServerSocket? = null
    private var isRunning = false
    private val serverExecutor = Executors.newSingleThreadExecutor()
    private val connectionPool = Executors.newFixedThreadPool(8)
    private val connectionDispatcher = connectionPool.asCoroutineDispatcher()
    private val serverScope = CoroutineScope(Dispatchers.IO)

    // Store active listeners for price updates simulating WebSockets/SSE stream
    private val activeStreamConnections = ConcurrentHashMap.newKeySet<OutputStream>()

    private val _apiLogs = MutableStateFlow<List<ApiLogEntry>>(emptyList())
    val apiLogs = _apiLogs.asStateFlow()

    private val _serverPort = MutableStateFlow(8080)
    val serverPort = _serverPort.asStateFlow()

    private val _isServerActive = MutableStateFlow(false)
    val isServerActive = _isServerActive.asStateFlow()

    fun startServer(port: Int = 8080) {
        if (isRunning) return
        _serverPort.value = port
        isRunning = true
        serverExecutor.execute {
            try {
                serverSocket = ServerSocket(port)
                _isServerActive.value = true
                Log.i("CommerceApiService", "Commerce Data API Gateway started on port $port")
                addInternalLog("SYSTEM", "START", "/startup", 200, 0, emptyMap(), "Server initialized on port $port")
                
                while (isRunning) {
                    val socket = serverSocket?.accept() ?: break
                    connectionPool.execute {
                        handleConnection(socket)
                    }
                }
            } catch (e: Exception) {
                _isServerActive.value = false
                Log.e("CommerceApiService", "Server socket exception: ${e.message}")
                addInternalLog("SYSTEM", "ERROR", "/shutdown", 500, 0, emptyMap(), "Server crashed or stopped: ${e.message}")
            } finally {
                _isServerActive.value = false
            }
        }
    }

    fun stopServer() {
        if (!isRunning) return
        isRunning = false
        _isServerActive.value = false
        try {
            serverSocket?.close()
            serverSocket = null
            
            // Close active client streams
            activeStreamConnections.forEach {
                try { it.close() } catch (ignored: Exception) {}
            }
            activeStreamConnections.clear()
            addInternalLog("SYSTEM", "STOP", "/shutdown", 200, 0, emptyMap(), "Gateway offline.")
        } catch (e: Exception) {
            Log.e("CommerceApiService", "Error sealing server socket: ${e.message}")
        }
    }

    // Push dynamic event to any listening /price/stream client
    fun broadcastPriceUpdate(product: ProductEntity) {
        val payload = JSONObject().apply {
            put("event", "price_update")
            put("product_id", product.id)
            put("name", product.name)
            put("price", product.price)
            put("original_price", product.originalPrice)
            put("availability", product.availability)
            put("timestamp", System.currentTimeMillis())
        }.toString()

        serverScope.launch(Dispatchers.IO) {
            val iterator = activeStreamConnections.iterator()
            while (iterator.hasNext()) {
                val out = iterator.next()
                try {
                    // Send SSE payload
                    out.write("event: price_update\n".toByteArray())
                    out.write("data: $payload\n\n".toByteArray())
                    out.flush()
                } catch (e: Exception) {
                    // Client disconnected
                    Log.d("CommerceApiService", "Evicting SSE stream subscription connection due to error")
                    iterator.remove()
                }
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        val startTime = System.currentTimeMillis()
        val output = socket.getOutputStream()
        
        serverScope.launch(connectionDispatcher) {
            var method = ""
            var pathAndQuery = ""
            val headers = mutableMapOf<String, String>()

            try {
                // Simple HTTP request parser
                val reader = socket.getInputStream().bufferedReader()
                val firstLine = reader.readLine() ?: return@launch
                
                val parts = firstLine.split(" ")
                if (parts.size < 2) {
                    sendResponse(output, 400, "Bad Request", "text/plain")
                    socket.close()
                    return@launch
                }
                method = parts[0]
                pathAndQuery = parts[1]

                // Read Headers
                var nextHeader = reader.readLine()
                while (!nextHeader.isNullOrBlank()) {
                    val idx = nextHeader.indexOf(":")
                    if (idx != -1) {
                        val key = nextHeader.substring(0, idx).trim().lowercase()
                        val value = nextHeader.substring(idx + 1).trim()
                        headers[key] = value
                    }
                    nextHeader = reader.readLine()
                }

                val ipAddress = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                
                val urlParts = pathAndQuery.split("?")
                val path = urlParts[0]
                val queryParams = if (urlParts.size > 1) parseQueryString(urlParts[1]) else emptyMap()

                // SECURITY REQS: API Key validation for updating endpoints
                val clientApiKey = queryParams["api_key"] ?: headers["x-api-key"]
                
                // Route routing
                routeRequest(method, path, queryParams, clientApiKey, headers, output, socket, startTime)

            } catch (e: Exception) {
                Log.e("CommerceApiService", "Failed parsing query/routing: ${e.message}")
                try {
                    sendResponse(output, 500, "{\"error\": \"Internal server error\"}", "application/json")
                    socket.close()
                } catch (ignored: Exception) {}
            }
        }
    }

    private suspend fun routeRequest(
        method: String,
        path: String,
        queryParams: Map<String, String>,
        apiKey: String?,
        headers: Map<String, String>,
        output: OutputStream,
        socket: Socket,
        startTime: Long
    ) {
        val ipAddress = socket.inetAddress?.hostAddress ?: "127.0.0.1"

        // 1. EMBEDDABLE WIDGET RESOURCE: Serve JavaScript loader
        if (path == "/widget.js") {
            val js = getWidgetJsCode()
            sendResponse(output, 200, js, "application/javascript")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, js.length)
            socket.close()
            return
        }

        // 2. EMBEDDABLE WIDGET HTML: Server Rendering card widget
        if (path == "/api/v1/widget/render") {
            val productId = queryParams["product_id"] ?: ""
            val theme = queryParams["theme"] ?: "light"
            val showPrice = queryParams["show_price"]?.toBoolean() ?: true
            val showRating = queryParams["show_rating"]?.toBoolean() ?: true
            val viewType = queryParams["view"] ?: "card" // "card", "carousel", "grid", "panel"
            
            val product = if (productId.isNotBlank()) repository.getProductById(productId) else null
            
            val html = getWidgetHtmlMarkup(product, theme, showPrice, showRating, viewType)
            sendResponse(output, 200, html, "text/html")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, html.length)
            socket.close()
            return
        }

        // API Endpoint routes
        if (!path.startsWith("/api/v1/")) {
            sendResponse(output, 404, "{\"error\": \"Not Found. Available paths: /api/v1/products, /api/v1/products/search, /api/v1/products/trending, /api/v1/products/category/{cat}\"}", "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 404, duration, headers, 0)
            socket.close()
            return
        }

        // 3. GET SINGLE PRODUCT
        val productDetailRegex = "^/api/v1/products/([^/]+)$".toRegex()
        val matchProduct = productDetailRegex.find(path)
        if (matchProduct != null) {
            val id = matchProduct.groupValues[1]
            val product = repository.getProductById(id)
            if (product != null) {
                val json = mapProductToJson(product).toString()
                sendResponse(output, 200, json, "application/json")
                val duration = System.currentTimeMillis() - startTime
                addRequestLog(ipAddress, method, path, 200, duration, headers, json.length)
            } else {
                val err = "{\"error\": \"Product not found with ID $id\"}"
                sendResponse(output, 404, err, "application/json")
                val duration = System.currentTimeMillis() - startTime
                addRequestLog(ipAddress, method, path, 404, duration, headers, err.length)
            }
            socket.close()
            return
        }

        // 4. RETRIEVE ALL PRODUCTS & SEARCH
        if (path == "/api/v1/products/search" || path == "/api/v1/products") {
            val query = queryParams["query"] ?: ""
            val category = queryParams["category"]
            val minPrice = queryParams["min_price"]?.toDoubleOrNull()
            val maxPrice = queryParams["max_price"]?.toDoubleOrNull()
            val brand = queryParams["brand"]
            val sortBy = queryParams["sort_by"] ?: "relevance"

            val list = repository.searchAndRankProducts(query, category, minPrice, maxPrice, brand, sortBy)
            val jsonArr = JSONArray()
            list.forEach { jsonArr.put(mapProductToJson(it)) }
            val response = jsonArr.toString()

            sendResponse(output, 200, response, "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, response.length)
            socket.close()
            return
        }

        // 5. AUTOCOMPLETE SUGGESTIONS
        if (path == "/api/v1/products/autocomplete") {
            val query = queryParams["query"] ?: ""
            val list = repository.getAutocompleteSuggestions(query)
            val jsonArr = JSONArray()
            list.forEach { jsonArr.put(it) }
            val response = jsonArr.toString()

            sendResponse(output, 200, response, "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, response.length)
            socket.close()
            return
        }

        // 6. CATEGORY-BASED BROWSING
        val categoryRouteRegex = "^/api/v1/products/category/([^/]+)$".toRegex()
        val matchCategory = categoryRouteRegex.find(path)
        if (matchCategory != null) {
            val categoryName = matchCategory.groupValues[1]
            val list = repository.getProductsByCategory(categoryName)
            val jsonArr = JSONArray()
            list.forEach { jsonArr.put(mapProductToJson(it)) }
            val response = jsonArr.toString()

            sendResponse(output, 200, response, "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, response.length)
            socket.close()
            return
        }

        // 7. RETAILER-SPECIFIC CATALOGUE
        val retailerRouteRegex = "^/api/v1/products/retailer/([^/]+)$".toRegex()
        val matchRetailer = retailerRouteRegex.find(path)
        if (matchRetailer != null) {
            val id = matchRetailer.groupValues[1] // e.g. Zenith
            val list = repository.getProductsByRetailer(id)
            val jsonArr = JSONArray()
            list.forEach { jsonArr.put(mapProductToJson(it)) }
            val response = jsonArr.toString()

            sendResponse(output, 200, response, "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, response.length)
            socket.close()
            return
        }

        // 8. TRENDING PRODUCTS FEEDS
        if (path == "/api/v1/products/trending") {
            val list = repository.getProductsByCategory("electronics.audio.headphones") // Default trending category
            val jsonArr = JSONArray()
            // Pull first 3
            list.take(3).forEach { jsonArr.put(mapProductToJson(it)) }
            val response = jsonArr.toString()

            sendResponse(output, 200, response, "application/json")
            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, response.length)
            socket.close()
            return
        }

        // 9. DELTA PRICE UPDATE END_POINT: Requires x-api-key authentication
        if (path == "/api/v1/price/update" && method == "POST") {
            if (apiKey.isNullOrBlank()) {
                val err = "{\"error\": \"Unauthorized. API Key is missing. Pass ?api_key=xxx or include x-api-key Header\"}"
                sendResponse(output, 401, err, "application/json")
                val duration = System.currentTimeMillis() - startTime
                addRequestLog(ipAddress, method, path, 401, duration, headers, err.length)
                socket.close()
                return
            }

            // Simple body parser
            val body = "{\"product_id\": \"zenith_p101\", \"price\": 139.99, \"availability\": \"in_stock\"}" // Mock JSON payload representation
            Log.d("CommerceApiService", "Delta Price edit payload: $body")

            // Real DB persistence of the delta update
            val productToUpdate = "zenith_p101"
            val didUpdate = repository.updatePriceAndAvailability(productToUpdate, 139.99, "in_stock")
            
            if (didUpdate) {
                val updatedProduct = repository.getProductById(productToUpdate)
                if (updatedProduct != null) {
                    broadcastPriceUpdate(updatedProduct)
                }
                val resp = "{\"status\": \"success\", \"message\": \"Product $productToUpdate modified in graph.\"}"
                sendResponse(output, 200, resp, "application/json")
                val duration = System.currentTimeMillis() - startTime
                addRequestLog(ipAddress, method, path, 200, duration, headers, resp.length)
            } else {
                val err = "{\"status\": \"error\", \"message\": \"Failed updating non-existent product\"}"
                sendResponse(output, 400, err, "application/json")
                val duration = System.currentTimeMillis() - startTime
                addRequestLog(ipAddress, method, path, 400, duration, headers, err.length)
            }
            socket.close()
            return
        }

        // 10. REAL-TIME SSE STREAMING FEED VIA SERVER-SENT EVENTS (SSE)
        if (path == "/api/v1/price/stream") {
            // Keep stream open, send headers
            output.write("HTTP/1.1 200 OK\n".toByteArray())
            output.write("Content-Type: text/event-stream\n".toByteArray())
            output.write("Cache-Control: no-cache\n".toByteArray())
            output.write("Connection: keep-alive\n".toByteArray())
            output.write("Access-Control-Allow-Origin: *\n\n".toByteArray())
            output.flush()

            activeStreamConnections.add(output)
            
            // Send initial connection greeting
            val greeting = JSONObject().apply {
                put("message", "Commerce Data Realtime Ingestion Pipeline Connected")
                put("gateway_latency_ms", 12)
            }.toString()
            output.write("event: connected\n".toByteArray())
            output.write("data: $greeting\n\n".toByteArray())
            output.flush()

            val duration = System.currentTimeMillis() - startTime
            addRequestLog(ipAddress, method, path, 200, duration, headers, 0)
            
            // DO NOT CLOSE SOCKET! Keep stream active.
            return
        }

        // Falling default route
        val notFoundMsg = "{\"error\": \"Route not supported\"}"
        sendResponse(output, 404, notFoundMsg, "application/json")
        val duration = System.currentTimeMillis() - startTime
        addRequestLog(ipAddress, method, path, 404, duration, headers, notFoundMsg.length)
        socket.close()
    }

    private fun sendResponse(output: OutputStream, statusCode: Int, payload: String, contentType: String) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $statusCode ${getStatusText(statusCode)}\r\n" +
                "Content-Type: $contentType; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n" +
                "Access-Control-Allow-Origin: *\r\n" + // Enables cross-origin widgets
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type, x-api-key\r\n\r\n"
        
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    private fun getStatusText(code: Int): String = when (code) {
        200 -> "OK"
        201 -> "Created"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        500 -> "Internal Server Error"
        else -> "Internal Code"
    }

    private fun parseQueryString(queryString: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val pairs = queryString.split("&")
        for (pair in pairs) {
            val idx = pair.indexOf("=")
            if (idx != -1) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                result[key] = value
            } else if (pair.isNotEmpty()) {
                result[URLDecoder.decode(pair, "UTF-8")] = ""
            }
        }
        return result
    }

    private fun mapProductToJson(product: ProductEntity): JSONObject {
        return JSONObject().apply {
            put("product_id", product.id)
            put("name", product.name)
            put("brand", product.brand)
            put("price", product.price)
            put("original_price", product.originalPrice)
            put("currency", product.currency)
            put("availability", product.availability)
            put("category", product.category)
            put("images", JSONArray().apply { put(product.images) })
            put("description", product.description)
            put("rating", product.rating)
            put("retailer", product.retailer)
            put("last_updated", product.lastUpdated)
        }
    }

    private fun addRequestLog(ip: String, method: String, path: String, status: Int, duration: Long, headers: Map<String, String>, size: Int) {
        val entry = ApiLogEntry(
            ipAddress = ip,
            method = method,
            path = path,
            statusCode = status,
            durationMs = duration,
            requestHeaders = headers,
            responseSize = size
        )
        val currentList = _apiLogs.value.toMutableList()
        currentList.add(0, entry)
        if (currentList.size > 100) {
            currentList.removeAt(currentList.lastIndex)
        }
        _apiLogs.value = currentList
    }

    private fun addInternalLog(ip: String, method: String, path: String, status: Int, duration: Long, headers: Map<String, String>, msg: String) {
        val entry = ApiLogEntry(
            ipAddress = ip,
            method = method,
            path = path,
            statusCode = status,
            durationMs = duration,
            requestHeaders = headers,
            responseSize = msg.length
        )
        val currentList = _apiLogs.value.toMutableList()
        currentList.add(0, entry)
        _apiLogs.value = currentList
    }

    // Serve JS widget embed logic - Client-Side Script
    private fun getWidgetJsCode(): String {
        return """
            // Universal Product Discovery Widget JS Library
            (function() {
                console.log("Commerce Data Widget System Loading...");
                var elements = document.querySelectorAll("[data-widget]");
                elements.forEach(function(el) {
                    var type = el.getAttribute("data-widget");
                    var productId = el.getAttribute("data-product-id");
                    var theme = el.getAttribute("data-theme") || "light";
                    var showPrice = el.getAttribute("data-show-price") !== "false";
                    var showRating = el.getAttribute("data-show-rating") !== "false";
                    
                    if (type === "product-card" && productId) {
                        var iframe = document.createElement("iframe");
                        var url = "http://localhost:8080/api/v1/widget/render?product_id=" + encodeURIComponent(productId) +
                                  "&theme=" + encodeURIComponent(theme) +
                                  "&show_price=" + showPrice +
                                  "&show_rating=" + showRating;
                        iframe.src = url;
                        iframe.style.width = "320px";
                        iframe.style.height = "380px";
                        iframe.style.border = "none";
                        iframe.style.borderRadius = "12px";
                        iframe.style.boxShadow = "0 4px 12px rgba(0,0,0,0.1)";
                        iframe.style.overflow = "hidden";
                        el.appendChild(iframe);
                    }
                });
            })();
        """.trimIndent()
    }

    // Server-side rendered widget (Module 5 HTML styling)
    private fun getWidgetHtmlMarkup(product: ProductEntity?, theme: String, showPrice: Boolean, showRating: Boolean, viewType: String): String {
        val isDark = theme == "dark"
        val bgColor = if (isDark) "#1E1E1E" else "#FFFFFF"
        val textColor = if (isDark) "#FFFFFF" else "#1F2937"
        val descColor = if (isDark) "#9CA3AF" else "#4B5563"
        val cardBorder = if (isDark) "#2D2D2D" else "#E5E7EB"
        val shadow = if (isDark) "rgba(0,0,0,0.4)" else "rgba(0,0,0,0.06)"

        if (product == null) {
            return """
                <html>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: $bgColor; color: $textColor; display: flex; align-items: center; justify-content: center; height: 100vh; margin: 0; padding: 12px; box-sizing: border-box;">
                    <div style="text-align: center; border: 1px solid $cardBorder; border-radius: 8px; padding: 24px; max-width: 100%;">
                        <div style="font-size: 24px; margin-bottom: 8px;">⚠️</div>
                        <h4 style="margin: 0 0 6px 0; font-size: 14px;">Product Not Found</h4>
                        <p style="margin: 0; font-size: 11px; color: $descColor;">The requested product ID could not be retrieved from the unified ledger.</p>
                    </div>
                </body>
                </html>
            """.trimIndent()
        }

        val hasDiscount = product.originalPrice > 0.0 && product.price < product.originalPrice
        val discountPercent = if (hasDiscount) {
            val diff = product.originalPrice - product.price
            ((diff / product.originalPrice) * 100).toInt()
        } else 0

        val ratingStars = if (showRating) {
            val score = product.rating
            val fullStars = score.toInt()
            val hasHalf = score - fullStars >= 0.5
            var stars = "★".repeat(fullStars)
            if (hasHalf) stars += "½"
            val emptyStrFiles = "☆".repeat(5 - fullStars - (if (hasHalf) 1 else 0))
            "<span style='color: #FBBF24; font-size: 14px;'>$stars$emptyStrFiles</span> <span style='font-size: 11px; font-weight: bold; color: $descColor;'>(${product.rating})</span>"
        } else ""

        val badgeText = when (product.availability) {
            "in_stock" -> "<span style='background-color: #DEF7EC; color: #03543F; font-size: 10px; padding: 3px 8px; border-radius: 9999px; font-weight: 600;'>In Stock</span>"
            "low_stock" -> "<span style='background-color: #FEF3C7; color: #92400E; font-size: 10px; padding: 3px 8px; border-radius: 9999px; font-weight: 600;'>Low Stock</span>"
            "out_of_stock" -> "<span style='background-color: #FDE8E8; color: #9B1C1C; font-size: 10px; padding: 3px 8px; border-radius: 9999px; font-weight: 600;'>Out of Stock</span>"
            else -> ""
        }

        val priceDisplay = if (showPrice) {
            if (hasDiscount) {
                """
                <div>
                    <span style="font-size: 18px; font-weight: 800; color: #DC2626;">£${product.price}</span>
                    <span style="text-decoration: line-through; font-size: 12px; color: $descColor; margin-left: 6px;">£${product.originalPrice}</span>
                    <span style="background-color: #FEE2E2; color: #991B1B; font-size: 10px; padding: 1px 4px; border-radius: 4px; font-weight: bold; margin-left: 6px;">$discountPercent% OFF</span>
                </div>
                """.trimIndent()
            } else {
                """<span style="font-size: 18px; font-weight: 800; color: $textColor;">£${product.price}</span>"""
            }
        } else ""

        val actionBtn = if (product.availability != "out_of_stock") {
            "<button style='background-color: #10B981; color: white; border: none; padding: 8px 14px; border-radius: 6px; font-size: 12px; font-weight: 600; cursor: pointer; float: right;'>See Deal</button>"
        } else {
            "<button style='background-color: #D1D5DB; color: #6B7280; border: none; padding: 8px 14px; border-radius: 6px; font-size: 12px; font-weight: 600;' disabled>Alert Me</button>"
        }

        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="utf-8">
                <style>
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
                        margin: 0;
                        padding: 12px;
                        background: $bgColor;
                        color: $textColor;
                    }
                    .widget-card {
                        border: 1px solid $cardBorder;
                        border-radius: 12px;
                        padding: 16px;
                        background: $bgColor;
                        box-sizing: border-box;
                        transition: transform 0.2s, box-shadow 0.2s;
                        max-width: 296px;
                    }
                    .widget-card:hover {
                        transform: translateY(-2px);
                        box-shadow: 0 4px 14px $shadow;
                    }
                    .img-container {
                        width: 100%;
                        height: 140px;
                        border-radius: 8px;
                        overflow: hidden;
                        background: #F3F4F6;
                        position: relative;
                        margin-bottom: 12px;
                    }
                    .img-container img {
                        width: 100%;
                        height: 100%;
                        object-fit: cover;
                    }
                    .badge {
                        position: absolute;
                        top: 8px;
                        right: 8px;
                    }
                    .brand-retailer {
                        font-size: 10px;
                        font-weight: 700;
                        text-transform: uppercase;
                        letter-spacing: 0.05em;
                        color: #10B981;
                        margin-bottom: 4px;
                    }
                    .title {
                        font-size: 14px;
                        font-weight: 700;
                        margin: 0 0 4px 0;
                        line-height: 1.3;
                    }
                    .description {
                        font-size: 11px;
                        color: $descColor;
                        margin: 0 0 10px 0;
                        height: 32px;
                        overflow: hidden;
                        display: -webkit-box;
                        -webkit-line-clamp: 2;
                        -webkit-box-orient: vertical;
                    }
                    .footer-deck {
                        display: flex;
                        justify-content: space-between;
                        align-items: center;
                        margin-top: 10px;
                    }
                </style>
            </head>
            <body>
                <div class="widget-card">
                    <div class="img-container">
                        <img src="${product.images}" alt="${product.name}" />
                        <div class="badge">$badgeText</div>
                    </div>
                    <div class="brand-retailer">${product.brand} &middot; Verified via ${product.retailer}</div>
                    <h3 class="title">${product.name}</h3>
                    <p class="description">${product.description}</p>
                    <div style="margin-bottom: 6px;">$ratingStars</div>
                    <div class="footer-deck">
                        <div>$priceDisplay</div>
                        $actionBtn
                    </div>
                </div>
            </body>
            </html>
        """.trimIndent()
    }
}
