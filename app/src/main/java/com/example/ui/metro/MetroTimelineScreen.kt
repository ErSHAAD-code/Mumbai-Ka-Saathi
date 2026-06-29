package com.example.ui.metro

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.services.MetroRouteService
import com.example.services.TransitStation
import com.example.services.TransitRouteResult
import com.example.services.RouteSegment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetroTimelineScreen(
    onNavigateBack: () -> Unit
) {
    val metroService = remember { MetroRouteService.getInstance() }
    val coroutineScope = rememberCoroutineScope()
    
    var originQuery by remember { mutableStateOf("") }
    var destQuery by remember { mutableStateOf("") }
    
    var showOriginSuggestions by remember { mutableStateOf(false) }
    var showDestSuggestions by remember { mutableStateOf(false) }
    
    var selectedRoute by remember { mutableStateOf<TransitRouteResult?>(null) }
    var searchErrorMessage by remember { mutableStateOf<String?>(null) }
    
    val allStations = remember { metroService.stations }
    
    // Auto-filter suggestions based on text input
    val originSuggestions = remember(originQuery) {
        if (originQuery.length >= 2) {
            allStations.filter { 
                it.name.contains(originQuery, ignoreCase = true) || 
                it.stationCode.contains(originQuery, ignoreCase = true) 
            }.take(5)
        } else emptyList()
    }
    
    val destSuggestions = remember(destQuery) {
        if (destQuery.length >= 2) {
            allStations.filter { 
                it.name.contains(destQuery, ignoreCase = true) || 
                it.stationCode.contains(destQuery, ignoreCase = true) 
            }.take(5)
        } else emptyList()
    }

    // Trigger path calculation automatically when queries exactly match a station
    LaunchedEffect(originQuery, destQuery) {
        val oStat = allStations.firstOrNull { it.name.equals(originQuery.trim(), ignoreCase = true) }
        val dStat = allStations.firstOrNull { it.name.equals(destQuery.trim(), ignoreCase = true) }
        if (oStat != null && dStat != null) {
            selectedRoute = metroService.findRoute(oStat.name, dStat.name)
            searchErrorMessage = null
        } else {
            // Keep previous route, but don't clear if typing
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Metro Route & Timeline",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("metro_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.shadow(4.dp)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Input Fields Section (Search / Swap / Autocomplete)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .shadow(3.dp, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Plan Your Metro Journey",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Origin Input
                            Box {
                                OutlinedTextField(
                                    value = originQuery,
                                    onValueChange = {
                                        originQuery = it
                                        showOriginSuggestions = true
                                    },
                                    label = { Text("Origin Station") },
                                    leadingIcon = { 
                                        Icon(
                                            imageVector = Icons.Default.TripOrigin, 
                                            contentDescription = null,
                                            tint = Color(0xFF2E7D32) // Green for start
                                        ) 
                                    },
                                    trailingIcon = {
                                        if (originQuery.isNotEmpty()) {
                                            IconButton(onClick = { originQuery = "" }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("metro_origin_input")
                                )
                                
                                // Suggestions Dropdown list
                                if (showOriginSuggestions && originSuggestions.isNotEmpty()) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 66.dp)
                                            .shadow(8.dp, RoundedCornerShape(12.dp))
                                            .zIndex(10f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column {
                                            originSuggestions.forEach { station ->
                                                SuggestionRow(station) {
                                                    originQuery = station.name
                                                    showOriginSuggestions = false
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Destination Input
                            Box {
                                OutlinedTextField(
                                    value = destQuery,
                                    onValueChange = {
                                        destQuery = it
                                        showDestSuggestions = true
                                    },
                                    label = { Text("Destination Station") },
                                    leadingIcon = { 
                                        Icon(
                                            imageVector = Icons.Default.Place, 
                                            contentDescription = null,
                                            tint = Color(0xFFD32F2F) // Red for destination
                                        ) 
                                    },
                                    trailingIcon = {
                                        if (destQuery.isNotEmpty()) {
                                            IconButton(onClick = { destQuery = "" }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("metro_dest_input")
                                )
                                
                                // Suggestions Dropdown list
                                if (showDestSuggestions && destSuggestions.isNotEmpty()) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 66.dp)
                                            .shadow(8.dp, RoundedCornerShape(12.dp))
                                            .zIndex(10f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column {
                                            destSuggestions.forEach { station ->
                                                SuggestionRow(station) {
                                                    destQuery = station.name
                                                    showDestSuggestions = false
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Swap Button
                        IconButton(
                            onClick = {
                                val temp = originQuery
                                originQuery = destQuery
                                destQuery = temp
                                showOriginSuggestions = false
                                showDestSuggestions = false
                            },
                            modifier = Modifier
                                .shadow(2.dp, CircleShape)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .size(44.dp)
                                .testTag("metro_swap_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = "Swap Stations",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Find Route Button
                    Button(
                        onClick = {
                            showOriginSuggestions = false
                            showDestSuggestions = false
                            if (originQuery.isBlank() || destQuery.isBlank()) {
                                searchErrorMessage = "Please fill in both stations"
                                return@Button
                            }
                            
                            val oStat = allStations.firstOrNull { it.name.contains(originQuery.trim(), ignoreCase = true) }
                            val dStat = allStations.firstOrNull { it.name.contains(destQuery.trim(), ignoreCase = true) }
                            
                            if (oStat == null) {
                                searchErrorMessage = "Origin station not found. Try 'Kurla' or 'Andheri'"
                                return@Button
                            }
                            if (dStat == null) {
                                searchErrorMessage = "Destination station not found. Try 'Andheri' or 'Ghatkopar'"
                                return@Button
                            }
                            
                            // Load BFS Route
                            coroutineScope.launch {
                                selectedRoute = metroService.findRoute(oStat.name, dStat.name)
                                searchErrorMessage = if (selectedRoute == null) "No route found." else null
                            }
                        },
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("metro_search_route_btn")
                    ) {
                        Icon(imageVector = Icons.Default.DirectionsTransit, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Search Metro Route", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    searchErrorMessage?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // Results / Timeline Display Section
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val route = selectedRoute
                if (route != null) {
                    // 1. Top Summary Card
                    MetroSummaryCard(route)

                    // 2. Timeline Graphic Card
                    MetroTimelineCard(route)

                    // 3. Journey Tips Section
                    MetroJourneyTipsSection(route.tips)

                    // 4. Live Status Section
                    MetroLiveStatusSection()

                    Spacer(modifier = Modifier.height(24.dp))
                } else {
                    // Empty State Screen Styling (Attractive helper)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsTransit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                modifier = Modifier.size(72.dp)
                            )
                            Text(
                                text = "Discover Mumbai Metro Connections",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Try typing: 'Kurla' to 'Andheri' or\n'Ghatkopar' to 'Marol Naka' to see the timeline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestionRow(station: TransitStation, onSelect: () -> Unit) {
    val badgeColor = remember(station.lineCode) {
        getLineColor(station.lineCode)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = station.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = station.stationCode,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        
        // Line Badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = station.lineName.replace("Line ", ""),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MetroSummaryCard(route: TransitRouteResult) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with Route Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsTransit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "🚇 Metro Journey Summary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Divider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))

            // Origin -> Destination Breadcrumb
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Origin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = route.origin.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Destination",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = route.destination.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Grid of Stats (Estimated travel time, Fare, Stations, Interchanges)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatItem(
                    icon = Icons.Default.AccessTime,
                    label = "Est. Time",
                    value = "${route.estimatedTimeMinutes} mins",
                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                StatItem(
                    icon = Icons.Default.CurrencyRupee,
                    label = "Est. Fare",
                    value = "₹${route.estimatedFare}",
                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                StatItem(
                    icon = Icons.Default.PinDrop,
                    label = "Stations",
                    value = "${route.totalStations}",
                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                StatItem(
                    icon = Icons.Default.SyncAlt,
                    label = "Interchanges",
                    value = "${route.totalInterchanges}",
                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun StatItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    textColor: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor.copy(alpha = 0.8f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = textColor.copy(alpha = 0.7f),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
fun MetroTimelineCard(route: TransitRouteResult) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Route Timeline & Stations",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Timeline Graphics Layout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp)
            ) {
                route.path.forEachIndexed { index, segment ->
                    TimelineItemRow(
                        segment = segment,
                        isFirst = index == 0,
                        isLast = index == route.path.size - 1,
                        nextNodeLineColor = if (index < route.path.size - 1) {
                            getLineColor(route.path[index + 1].station.lineCode)
                        } else Color.Gray
                    )
                }
            }
        }
    }
}

@Composable
fun TimelineItemRow(
    segment: RouteSegment,
    isFirst: Boolean,
    isLast: Boolean,
    nextNodeLineColor: Color
) {
    val currentLineColor = remember(segment.station.lineCode) {
        getLineColor(segment.station.lineCode)
    }

    val circleColor = remember(isFirst, isLast, segment.isInterchangeNode) {
        when {
            isFirst -> Color(0xFF2E7D32) // Green for start
            isLast -> Color(0xFFD32F2F) // Red for destination
            segment.isInterchangeNode -> Color(0xFFF57C00) // Orange for interchanges
            else -> Color(0xFF757575) // Grey for intermediate
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min), // Essential to stretch line to match card heights dynamically
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Timeline graphics column
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp)
        ) {
            // Circle node
            Box(
                modifier = Modifier
                    .size(if (segment.isCurrentHighlight) 16.dp else 12.dp)
                    .clip(CircleShape)
                    .background(circleColor)
            )

            // Line component below
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .weight(1f)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(currentLineColor, nextNodeLineColor)
                            )
                        )
                )
            }
        }

        // Contents Column
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = segment.station.name,
                    style = if (segment.isCurrentHighlight) {
                        MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = if (segment.isCurrentHighlight) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                // Station Code
                Text(
                    text = "(${segment.station.stationCode})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Badges (Interchanges / Line Info)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Line Indicator Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(currentLineColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = segment.station.lineName,
                        color = currentLineColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Interchange Warning
                if (segment.station.isInterchange) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFFF3E0))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = Color(0xFFE65100),
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Interchange Available",
                                color = Color(0xFFE65100),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Specific Segment Instructions or Transition Note
            segment.notes?.let { note ->
                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsTransit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MetroJourneyTipsSection(tips: List<String>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = Color(0xFFFBC02D)
                )
                Text(
                    text = "💡 Transit Journey Tips",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f))

            tips.forEach { tip ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MetroLiveStatusSection() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline
            )
            Column {
                Text(
                    text = "Live Positioning Status",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Live route information is currently unavailable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

// Helper to determine Line Color
fun getLineColor(lineCode: String): Color {
    return when (lineCode) {
        "Blue" -> Color(0xFF0072BC) // Line 1 Blue
        "Yellow" -> Color(0xFFFBC02D) // Line 2A Yellow
        "Red" -> Color(0xFFD32F2F) // Line 7 Red
        "Aqua" -> Color(0xFF00ACC1) // Line 3 Aqua
        "Central" -> Color(0xFFE65100) // Central Suburban Rail (Orange)
        "Western" -> Color(0xFF0D47A1) // Western Suburban Rail (Dark Blue)
        else -> Color(0xFF757575)
    }
}
