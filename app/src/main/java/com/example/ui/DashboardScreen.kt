package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.IngestionLog
import com.example.data.ProductEntity
import com.example.server.ApiLogEntry
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: CommerceViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabTitles = listOf("Gateway Hub", "Product Graph", "Ingestion", "Widget Studio")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        // Custom Brand badge
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "C",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                "PLATFORM",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            Text(
                                "Commerce Core Platform",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.wipeCommerceCloud() },
                        modifier = Modifier.testTag("reset_db_button")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Sync Index & Re-Seed",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        val icon = when (index) {
                            0 -> Icons.Filled.Settings
                            1 -> Icons.Filled.List
                            2 -> Icons.Filled.PlayArrow
                            else -> Icons.Filled.Share
                        }
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            label = { 
                                Text(
                                    title, 
                                    fontSize = 10.sp, 
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                                ) 
                            },
                            icon = { 
                                Icon(
                                    icon, 
                                    contentDescription = title,
                                    tint = if (selectedTab == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ) 
                            },
                            modifier = Modifier.testTag("nav_tab_$index"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.outline,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            )
                        )
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> GatewayHubTab(viewModel)
                1 -> ProductCatalogTab(viewModel)
                2 -> IngestionTab(viewModel)
                3 -> WidgetStudioTab(viewModel)
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 0: GATEWAY HUB (API CONSOLE)
// -------------------------------------------------------------
@Composable
fun GatewayHubTab(viewModel: CommerceViewModel) {
    val isServerActive by viewModel.isServerActive.collectAsStateWithLifecycle()
    val serverPort by viewModel.serverPort.collectAsStateWithLifecycle()
    val apiLogs by viewModel.apiLogs.collectAsStateWithLifecycle()
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()

    var showLogDetailDialog by remember { mutableStateOf<ApiLogEntry?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // High-Fidelity Unified Dynamic Highlights Card (The Premium centerpiece)
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "TOTAL UNIFIED KEY VALUE INDEX SIZE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        letterSpacing = 1.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = String.format("%,d SKUs", allProducts.size),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            letterSpacing = (-1).sp
                        )
                        Text(
                            "+12.4k today",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(14.dp))
                    
                    // Unified progress bar & health indicator
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.75f)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        
                        Text(
                            "98.2% Sync Health",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Active Gateway Status Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Core API-Gateway Engine",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                if (isServerActive) "● Active Ingestion Feed Ready" else "● Gateway Routing Stopped",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isServerActive) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        // Status Indicator Badge
                        Surface(
                            shape = CircleShape,
                            color = if (isServerActive) Color(0xFFE6F4EA) else Color(0xFFFCE8E6),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isServerActive) Color(0xFF10B981) else Color(0xFFEF4444))
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Local Routing Address",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                if (isServerActive) "http://localhost:$serverPort" else "Server Offline",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isServerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = (-0.3).sp
                            )
                        }

                        Button(
                            onClick = {
                                if (isServerActive) viewModel.stopServer() else viewModel.startServer()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isServerActive) Color(0xFFB3261E) else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("toggle_server_button")
                        ) {
                            Text(
                                if (isServerActive) "Stop" else "Start Engine",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // Gateway Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metric Card 1
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Avg Latency",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "<2ms",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        Text(
                            "API v1 Ready",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }
                // Metric Card 2
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Embed SLA",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "99.9%",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        Text(
                            "High Traffic",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF3B82F6)
                        )
                    }
                }
                // Metric Card 3
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Total Hits",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${apiLogs.size}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        Text(
                            "JSON Streams",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Live API Logs Ticker Title
        item {
            Text(
                "Request Stream Ticker",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (apiLogs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = "No requests",
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Waiting for incoming HTTP traffic...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        } else {
            items(apiLogs, key = { it.id }) { log ->
                ApiLogItemRow(log) {
                    showLogDetailDialog = log
                }
            }
        }
    }

    // Modal dialog to view request detail payload
    showLogDetailDialog?.let { log ->
        RequestDetailDialog(log = log) {
            showLogDetailDialog = null
        }
    }
}

@Composable
fun ApiLogItemRow(log: ApiLogEntry, onClick: () -> Unit) {
    val methodColor = when (log.method) {
        "GET" -> Color(0xFF3B82F6)
        "POST" -> Color(0xFF10B981)
        "SYSTEM" -> Color(0xFF8B5CF6)
        else -> MaterialTheme.colorScheme.outline
    }

    val statusBadgeColor = when {
        log.statusCode in 200..299 -> Color(0xFFD1FAE5) to Color(0xFF065F46)
        log.statusCode in 300..399 -> Color(0xFFDBEAFE) to Color(0xFF1E40AF)
        else -> Color(0xFFFDE8E8) to Color(0xFF9B1C1C)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("log_row"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        log.method,
                        color = methodColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .background(methodColor.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        log.path,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "IP: ${log.ipAddress}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Time: ${SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(log.timestamp))}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = statusBadgeColor.first,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        "${log.statusCode}",
                        color = statusBadgeColor.second,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    "${log.durationMs}ms",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (log.durationMs < 10) Color(0xFF10B981) else Color(0xFFFBBF24)
                )
            }
        }
    }
}

@Composable
fun RequestDetailDialog(log: ApiLogEntry, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Transaction Log",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close detailed view")
                    }
                }
                
                Divider()
                Spacer(modifier = Modifier.height(12.dp))

                Row {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("REQUEST METADATA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        Text("Method: ${log.method}", fontSize = 12.sp)
                        Text("Path: ${log.path}", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text("Client Host: ${log.ipAddress}", fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("METRICS", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        Text("Status: ${log.statusCode}", fontSize = 12.sp)
                        Text("Latency: ${log.durationMs} ms", fontSize = 12.sp)
                        Text("Resp Size: ${log.responseSize} B", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("RECEIVED HTTP KEY-VALUE HEADERS", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        if (log.requestHeaders.isEmpty()) {
                            Text("No request headers.", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        } else {
                            log.requestHeaders.forEach { (key, valStr) ->
                                Text("$key: $valStr", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("API CAPABILITIES MET", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                Text(
                    when {
                        log.path.contains("search") -> "✓ Module 3: Ranked Multi-parameter Search"
                        log.path.contains("widget") -> "✓ Module 5: Client IFrame Render System"
                        log.path.contains("stream") -> "✓ Module 6: Live Price WebSocket SSE Event Loop"
                        log.path.contains("campaign") || log.path.contains("update") -> "✓ Module 6: Instant delta pricing pipeline"
                        else -> "✓ Standard Discovery JSON endpoint"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF10B981)
                )
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 1: PRODUCT GRAPH (VIEW / DELTA ADJUSTER)
// -------------------------------------------------------------
@Composable
fun ProductCatalogTab(viewModel: CommerceViewModel) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchCategory by viewModel.searchCategory.collectAsStateWithLifecycle()
    val searchBrand by viewModel.searchBrand.collectAsStateWithLifecycle()
    val sortBy by viewModel.sortBy.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val autocompleteSuggestions by viewModel.autocompleteSuggestions.collectAsStateWithLifecycle()

    var showAdjustProduct by remember { mutableStateOf<ProductEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & Filter header
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
                .padding(12.dp)
        ) {
            // Real-time custom-styled autocomplete search bar
            Box {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = { Text("Search catalog... (Fuzzy autocomplete)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("catalog_search_bar"),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search icon") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )

                // Autocomplete Floating Suggestions (Module 3)
                if (autocompleteSuggestions.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 66.dp)
                            .testTag("autocomplete_dropdown"),
                        elevation = CardDefaults.cardElevation(6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            autocompleteSuggestions.forEach { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectAutocomplete(suggestion) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Search, contentDescription = "Suggestion", size = 16.dp, tint = MaterialTheme.colorScheme.outline)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(suggestion, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Horizon Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Category standard dropdown
                item {
                    CategorySelectorMenu(
                        current = searchCategory,
                        onSelected = { viewModel.updateCategory(it) }
                    )
                }

                // Brand selection
                item {
                    BrandSelectorMenu(
                        current = searchBrand,
                        onSelected = { viewModel.updateBrand(it) }
                    )
                }

                // Sorting mechanism selection
                item {
                    SortSelectorMenu(
                        current = sortBy,
                        onSelected = { viewModel.updateSortBy(it) }
                    )
                }
            }
        }

        Divider()

        // Catalog List
        if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = "Empty graph",
                        tint = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No standardized matches found inside index.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Try relaxing filters, expanding terms, or importing feeds.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(results, key = { it.id }) { product ->
                    ProductCatalogCard(
                        product = product,
                        onDeltaAdjustClick = { showAdjustProduct = product }
                    )
                }
            }
        }
    }

    // Modal dialog for Delta Price & Stock Adjustments (Module 6)
    showAdjustProduct?.let { product ->
        DeltaAdjustmentDialog(
            product = product,
            viewModel = viewModel,
            onDismiss = { showAdjustProduct = null }
        )
    }
}

@Composable
fun ProductCatalogCard(product: ProductEntity, onDeltaAdjustClick: () -> Unit) {
    val isDiscounted = product.originalPrice > 0.0 && product.price < product.originalPrice
    val availabilityColor = when (product.availability) {
        "in_stock" -> Color(0xFF10B981)
        "low_stock" -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_catalog_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Visual representer (satisfying design rules)
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.ShoppingCart,
                        contentDescription = "Retail object",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        product.brand,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        product.retailer,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(availabilityColor)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        product.availability.replace("_", " "),
                        fontSize = 9.sp,
                        color = availabilityColor,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    product.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    product.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Standard path: ${product.category}",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                if (isDiscounted) {
                    Text(
                        "£${product.originalPrice}",
                        style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        "£${product.price}",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = Color(0xFFEF4444)
                    )
                } else {
                    Text(
                        "£${product.price}",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                IconButton(
                    onClick = onDeltaAdjustClick,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("adjust_delta_button")
                ) {
                    Icon(
                        Icons.Filled.Build,
                        contentDescription = "Delta edit panel",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DeltaAdjustmentDialog(
    product: ProductEntity,
    viewModel: CommerceViewModel,
    onDismiss: () -> Unit
) {
    var rawPrice by remember { mutableStateOf(product.price.toString()) }
    var availability by remember { mutableStateOf(product.availability) }
    var discountPercentInput by remember { mutableStateOf("20") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Delta Sync: ${product.name}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Simulates high-velocity retailer product graph edits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Price Field
                OutlinedTextField(
                    value = rawPrice,
                    onValueChange = { rawPrice = it },
                    label = { Text("Price (£)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Availability Option Selector Segment
                Text("Stock Level State", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("in_stock", "low_stock", "out_of_stock").forEach { option ->
                        val selected = availability == option
                        FilterChip(
                            selected = selected,
                            onClick = { availability = option },
                            label = { Text(option.replace("_", " "), fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Divider()
                Spacer(modifier = Modifier.height(12.dp))
                
                // Marketing Discount Campaign Module
                Text("Simulate Flash Sales Campaign", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = discountPercentInput,
                        onValueChange = { discountPercentInput = it },
                        label = { Text("Discount (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val pct = discountPercentInput.toDoubleOrNull() ?: 20.0
                            viewModel.triggerCampaignDiscount(product.id, pct)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Flash Pct")
                    }
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                if (product.originalPrice > 0.0) {
                    OutlinedButton(
                        onClick = {
                            viewModel.resetCampaignDiscount(product.id)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Reset Campaign Sale To Base")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val priceVal = rawPrice.toDoubleOrNull() ?: product.price
                            viewModel.triggerDeltaPriceUpdate(product.id, priceVal, availability)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Publish Delta Update")
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// UI COMPONENTS CHIP SELECTORS
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorySelectorMenu(current: String, onSelected: (String) -> Unit) {
    val items = listOf("All", "electronics.audio.headphones", "electronics.audio.speakers", "electronics.computing", "home.kitchen.appliances", "home.furniture", "home.decor", "sports.outdoors")
    var expanded by remember { mutableStateOf(false) }

    Box {
        FilterChip(
            selected = current != "All",
            onClick = { expanded = true },
            label = { Text(if (current == "All") "All Categories" else current.split(".").last()) },
            trailingIcon = { Icon(Icons.Filled.Menu, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.replace("All", "All Categories")) },
                    onClick = {
                        onSelected(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandSelectorMenu(current: String, onSelected: (String) -> Unit) {
    val items = listOf("All", "Zenith", "Aero", "Apex", "Nova")
    var expanded by remember { mutableStateOf(false) }

    Box {
        FilterChip(
            selected = current != "All",
            onClick = { expanded = true },
            label = { Text(if (current == "All") "All Brands" else current) },
            trailingIcon = { Icon(Icons.Filled.Menu, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.replace("All", "All Brands")) },
                    onClick = {
                        onSelected(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortSelectorMenu(current: String, onSelected: (String) -> Unit) {
    val items = mapOf(
        "relevance" to "Highest Relevance",
        "price_asc" to "Price: Low to High",
        "price_desc" to "Price: High to Low",
        "rating_desc" to "Avg Rating Scale",
        "trending" to "Trending Hot Rank"
    )
    var expanded by remember { mutableStateOf(false) }

    Box {
        FilterChip(
            selected = current != "relevance",
            onClick = { expanded = true },
            label = { Text(items[current] ?: "Highest Relevance") },
            trailingIcon = { Icon(Icons.Filled.Menu, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { (key, title) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        onSelected(key)
                        expanded = false
                    }
                )
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 2: INGESTION PIPELINE (PIPELINE ENGINE SIMULATOR)
// -------------------------------------------------------------
@Composable
fun IngestionTab(viewModel: CommerceViewModel) {
    val ingestRetailer by viewModel.ingestRetailer.collectAsStateWithLifecycle()
    val ingestFormat by viewModel.ingestFormat.collectAsStateWithLifecycle()
    val ingestContent by viewModel.ingestContent.collectAsStateWithLifecycle()
    val logs by viewModel.ingestionLogs.collectAsStateWithLifecycle()
    val isIngesting by viewModel.isIngesting.collectAsStateWithLifecycle()

    var showRetailerMenu by remember { mutableStateOf(false) }
    var showFormatMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Ingestion & Normalisation Engine",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Translate inconsistent feeds into standard schemas in real time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Ingest control card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Retailer selector dropdown
                    Box(modifier = Modifier.weight(1.5f)) {
                        OutlinedButton(
                            onClick = { showRetailerMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(ingestRetailer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = showRetailerMenu, onDismissRequest = { showRetailerMenu = false }) {
                            listOf("Zenith Gadgets", "Aero Audio", "Apex Bazaar", "Nova Living").forEach { r ->
                                DropdownMenuItem(text = { Text(r) }, onClick = {
                                    viewModel.setIngestRetailer(r)
                                    showRetailerMenu = false
                                })
                            }
                        }
                    }

                    // Format selector dropdown
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { showFormatMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(ingestFormat)
                        }
                        DropdownMenu(expanded = showFormatMenu, onDismissRequest = { showFormatMenu = false }) {
                            listOf("CSV", "JSON").forEach { f ->
                                DropdownMenuItem(text = { Text(f) }, onClick = {
                                    viewModel.setIngestFormat(f)
                                    showFormatMenu = false
                                })
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Text Feed editor
                OutlinedTextField(
                    value = ingestContent,
                    onValueChange = { viewModel.setIngestContent(it) },
                    label = { Text("Universal Raw Feed Draft Input") },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("feed_input_box"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.runFeedsIngestion() },
                    enabled = !isIngesting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trigger_ingestion_btn"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isIngesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Resolve & Standardise into Graph DB")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            "Transaction Pipeline Records",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium
        )

        Divider()
        Spacer(modifier = Modifier.height(12.dp))

        if (logs.isEmpty()) {
            Text("No automated imports triggered yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        } else {
            logs.forEach { log ->
                IngestionLogItem(log)
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun IngestionLogItem(log: IngestionLog) {
    val isSuccess = log.status == "SUCCESS"
    val badgeBg = if (isSuccess) Color(0xFFD1FAE5) else Color(0xFFFDE8E8)
    val badgeFg = if (isSuccess) Color(0xFF065F46) else Color(0xFF9B1C1C)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        log.retailer,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Timestamp: ${SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.US).format(Date(log.timestamp))}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                Surface(shape = RoundedCornerShape(4.dp), color = badgeBg) {
                    Text(
                        log.status,
                        color = badgeFg,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Format: ${log.sourceType}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    "Ingested: ${log.itemsProcessed} Products",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                log.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// -------------------------------------------------------------
// TAB 3: EMBED STUDIO (PLAYGROUND)
// -------------------------------------------------------------
@Composable
fun WidgetStudioTab(viewModel: CommerceViewModel) {
    val products by viewModel.searchResults.collectAsStateWithLifecycle()
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val activePort by viewModel.serverPort.collectAsStateWithLifecycle()

    val selectedWidgetProductId by viewModel.selectedWidgetProductId.collectAsStateWithLifecycle()
    val widgetTheme by viewModel.widgetTheme.collectAsStateWithLifecycle()
    val widgetShowPrice by viewModel.widgetShowPrice.collectAsStateWithLifecycle()
    val widgetShowRating by viewModel.widgetShowRating.collectAsStateWithLifecycle()
    val widgetViewType by viewModel.widgetViewType.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    // Automatically set default widget product ID if empty
    LaunchedEffect(allProducts) {
        if (selectedWidgetProductId.isBlank() && allProducts.isNotEmpty()) {
            viewModel.selectWidgetProduct(allProducts.first().id)
        }
    }

    val selectedProduct = allProducts.find { it.id == selectedWidgetProductId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Universal Embed Studio & Customizer",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Configure embedding scripts. Supports light/dark frames and pricing highlights.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Configuration Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Embedding Variables Selection", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(12.dp))

                // Product selector
                var showProductMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showProductMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            selectedProduct?.name ?: "No product selected",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = showProductMenu, onDismissRequest = { showProductMenu = false }) {
                        allProducts.forEach { prod ->
                            DropdownMenuItem(text = { Text(prod.name) }, onClick = {
                                viewModel.selectWidgetProduct(prod.id)
                                showProductMenu = false
                            })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    // Theme Select Segmented Toggles
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Widget Vibe", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("light", "dark").forEach { themeName ->
                                FilterChip(
                                    selected = widgetTheme == themeName,
                                    onClick = { viewModel.setWidgetTheme(themeName) },
                                    label = { Text(themeName.replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }

                    // Layout Render Style
                    Column(modifier = Modifier.weight(1.2f)) {
                        Text("Visual Card Layout", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("card", "panel").forEach { vName ->
                                FilterChip(
                                    selected = widgetViewType == vName,
                                    onClick = { viewModel.setWidgetViewType(vName) },
                                    label = { Text(if (vName == "card") "Card Grid" else "Highlight Banner") }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Checkboxes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = widgetShowPrice, onCheckedChange = { viewModel.setWidgetShowPrice(it) })
                        Text("Display pricing tag", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = widgetShowRating, onCheckedChange = { viewModel.setWidgetShowRating(it) })
                        Text("Display stars metric", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Code markup panel
        val loaderScriptUrl = "http://localhost:$activePort/widget.js"
        val iframeSrcUrl = "http://localhost:$activePort/api/v1/widget/render?product_id=$selectedWidgetProductId&theme=$widgetTheme&show_price=$widgetShowPrice&show_rating=$widgetShowRating&view=$widgetViewType"

        val generatedEmbedCode = """
            <!-- Universal Commerce Platform Widget Card -->
            <script src="$loaderScriptUrl"></script>
            <div data-widget="product-card"
                 data-product-id="$selectedWidgetProductId"
                 data-theme="$widgetTheme"
                 data-show-price="$widgetShowPrice"
                 data-show-rating="$widgetShowRating">
            </div>
        """.trimIndent()

        Text("Dynamic Script Embedding Payload", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    generatedEmbedCode,
                    style = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(generatedEmbedCode))
                    },
                    modifier = Modifier.align(Alignment.End),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Copy Code block")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Central Sandbox Visual Emulator
        Text("Sandbox External Web Page Preview", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text("A simulated 3rd party blog page displaying the active embed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)

        Spacer(modifier = Modifier.height(12.dp))

        SimulatedThirdPartyPage(
            product = selectedProduct,
            theme = widgetTheme,
            showPrice = widgetShowPrice,
            showRating = widgetShowRating,
            viewType = widgetViewType
        )
    }
}

// Simulated visual widget representation (satisfying high-fidelity custom design goals)
@Composable
fun SimulatedThirdPartyPage(
    product: ProductEntity?,
    theme: String,
    showPrice: Boolean,
    showRating: Boolean,
    viewType: String
) {
    val isDark = theme == "dark"
    val containerBg = if (isDark) Color(0xFF1E1E1E) else Color(0xFFFFFBFE)
    val textBase = if (isDark) Color(0xFFF3F4F6) else Color(0xFF1F2937)
    val descBase = if (isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563)
    val outlineBorder = if (isDark) Color(0xFF2D2D2D) else Color(0xFFE5E7EB)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preview_panel"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F4F6)),
        border = BorderStroke(1.dp, Color(0xFFD1D5DB).copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Simulated browser bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFE5E7EB), RoundedCornerShape(4.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF10B981)))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("https://techreviewerblog.com/deal-of-the-month", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text("THE EDITORS' AUDIO CHOICE OF THE WEEK", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
            Text("We teamed up with Commerce Data standard API ledgers to render real-time pricing cards straight from direct retailer repositories...", fontSize = 12.sp, color = Color.Black)
            
            Spacer(modifier = Modifier.height(16.dp))

            // RENDER THE EMULATED WIDGET DESIGN
            if (product == null) {
                Card(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    colors = CardDefaults.cardColors(containerColor = containerBg),
                    border = BorderStroke(1.dp, outlineBorder)
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Select valid SKU entity to render card frame")
                    }
                }
            } else {
                Card(
                    modifier = Modifier
                        .width(if (viewType == "card") 260.dp else 400.dp)
                        .align(Alignment.CenterHorizontally),
                    colors = CardDefaults.cardColors(containerColor = containerBg),
                    border = BorderStroke(1.dp, outlineBorder),
                    elevation = CardDefaults.cardElevation(4.dp)
                ) {
                    if (viewType == "card") {
                        // VERTICAL WIDGET CARD
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Img Placeholder
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF10B981).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(product.brand, fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color(0xFF10B981))
                                
                                // Tag
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .background(Color(0xFFDEF7EC), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("In Stock", fontSize = 8.sp, color = Color(0xFF03543F), fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "${product.brand} • DIRECT RETAIL FROM ${product.retailer}".uppercase(),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF10B981)
                            )
                            Text(
                                product.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = textBase,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                product.description,
                                fontSize = 10.sp,
                                color = descBase,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            if (showRating) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    repeat(product.rating.toInt()) {
                                        Icon(Icons.Filled.Star, contentDescription = null, size = 12.dp, tint = Color(0xFFFBBF24))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("(${product.rating})", fontSize = 10.sp, color = descBase)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (showPrice) {
                                    Column {
                                        if (product.originalPrice > 0.0) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("£${product.price}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFFDC2626))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("£${product.originalPrice}", fontSize = 10.sp, textDecoration = TextDecoration.LineThrough, color = descBase)
                                            }
                                        } else {
                                            Text("£${product.price}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = textBase)
                                        }
                                        Text("incl. VAT", fontSize = 8.sp, color = descBase)
                                    }
                                }
                                Button(
                                    onClick = {},
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("See Deal", fontSize = 10.sp)
                                }
                            }
                        }
                    } else {
                        // HORIZONTAL DEAL WIDGET MARKUP BANNER
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF8B5CF6).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(product.brand, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8B5CF6))
                            }
                            
                            Spacer(modifier = Modifier.width(12.dp))
                            
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    product.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textBase,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("Best deal courtesy of ${product.retailer}", fontSize = 9.sp, color = descBase)
                            }
                            
                            Spacer(modifier = Modifier.width(8.dp))
                            
                            Column(horizontalAlignment = Alignment.End) {
                                if (showPrice) {
                                    Text("£${product.price}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = textBase)
                                }
                                Button(
                                    onClick = {},
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Text("Deal Info", fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Small extensions to resolve missing Compose material-3 icons sizing
// -----------------------------------------------------------------------------
@Composable
private fun Icon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    size: androidx.compose.ui.unit.Dp,
    tint: Color = Color.Unspecified
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size)
    )
}
