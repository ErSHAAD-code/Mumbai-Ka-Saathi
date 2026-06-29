package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.navigation.AppSharedState
import com.example.navigation.ComplaintItem
import com.example.services.AuthService
import com.example.services.GeminiService
import com.example.services.EmergencySosService
import com.example.services.LocationResult
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.widget.Toast
import kotlinx.coroutines.launch
import java.util.Calendar
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToChat: () -> Unit,
    onNavigateToComplaint: () -> Unit,
    onNavigateToComplaintHistory: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToMetroTimeline: () -> Unit,
    onNavigateToEmergencySos: () -> Unit,
    onLogout: () -> Unit
) {
    val authService = remember { AuthService.getInstance() }
    val currentUserState by authService.authStateChanges().collectAsState(initial = authService.currentUser())
    
    var aiPartnerQuery by remember { mutableStateOf("") }
    var aiPartnerResponse by remember { mutableStateOf("") }
    var isAiPartnerGenerating by remember { mutableStateOf(false) }
    val geminiService = remember { GeminiService.getInstance() }
    val coroutineScope = rememberCoroutineScope()
    
    val context = LocalContext.current
    val sosService = remember { EmergencySosService.getInstance(context) }
    var showSosConfirmationBottomSheet by remember { mutableStateOf(false) }
    var isActivatingSos by remember { mutableStateOf(false) }
    var sosStatusMessage by remember { mutableStateOf("") }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[android.Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[android.Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineGranted || coarseGranted) {
            isActivatingSos = true
            sosStatusMessage = "Fetching GPS coordinates..."
            coroutineScope.launch {
                try {
                    val locationRes = sosService.getCurrentLocation()
                    if (locationRes is LocationResult.Success) {
                        sosStatusMessage = "Logging emergency alert on servers..."
                        val user = currentUserState
                        val uid = user?.uid ?: "guest_${System.currentTimeMillis()}"
                        val uName = user?.displayName ?: "Guest Mumbaikar"
                        val uPhone = user?.phoneNumber ?: "9876543210"
                        
                        sosService.saveSosRecord(
                            userId = uid,
                            userName = uName,
                            phoneNumber = uPhone,
                            latitude = locationRes.latitude,
                            longitude = locationRes.longitude,
                            address = locationRes.address
                        )
                        
                        isActivatingSos = false
                        onNavigateToEmergencySos()
                    } else {
                        isActivatingSos = false
                        Toast.makeText(context, "Error retrieving location coordinates.", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    isActivatingSos = false
                    Toast.makeText(context, "SOS activation failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            Toast.makeText(context, "GPS Location permission is required for Emergency SOS.", Toast.LENGTH_LONG).show()
        }
    }
    
    // Determine welcome name based on current user session
    val displayName = remember(currentUserState) {
        val user = currentUserState
        if (user != null) {
            if (user.displayName.isNotBlank()) {
                user.displayName
            } else {
                val rawPhone = user.phoneNumber.removePrefix("+91")
                "Mumbaikar ($rawPhone)"
            }
        } else {
            "Mumbaikar Guest"
        }
    }

    // Determine greeting time of day
    val greetingText = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 0..11 -> "👋 Good Morning"
            in 12..16 -> "👋 Good Afternoon"
            else -> "👋 Good Evening"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val context = LocalContext.current
                        val homeAvatarInitials = remember(displayName) {
                            if (displayName.isNotBlank()) {
                                val cleanName = displayName.replace("Mumbaikar (", "").replace(")", "")
                                val words = cleanName.trim().split("\\s+".toRegex())
                                if (words.size > 1) {
                                    "${words[0].take(1)}${words[1].take(1)}".uppercase()
                                } else {
                                    words[0].take(2).uppercase()
                                }
                            } else {
                                "M"
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable { onNavigateToProfile() }
                                .testTag("home_profile_avatar"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            val picPath = currentUserState?.profilePictureUrl
                            if (!picPath.isNullOrEmpty()) {
                                AsyncImage(
                                    model = File(picPath),
                                    contentDescription = "User Profile",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = homeAvatarInitials.take(2),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Column {
                            Text(
                                text = greetingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = "Location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Mumbai, MH",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        IconButton(
                            onClick = onLogout,
                            modifier = Modifier.testTag("home_logout_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Logout,
                                contentDescription = "Log Out",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showSosConfirmationBottomSheet = true },
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                shape = CircleShape,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("floating_sos_button")
            ) {
                Text(
                    text = "SOS",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = Color.White
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // WELCOME HERO CARD (AI PARTNER FIELD)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    )
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "AI PARTNER",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        letterSpacing = 1.sp
                                    )
                                }
                                
                                Text(
                                    text = "Gemini 3.5 Flash",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }
                            
                            Text(
                                text = "Welcome to Mumbai Ka Saathi",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            
                            Text(
                                text = "Your Live AI Assistant & Companion. Ask me anything about local transit, weather, MCGM services, or tap a chip to generate live reports.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            
                            Spacer(modifier = Modifier.height(4.dp))
                            
                            // QUICK COMPANION PROMPTS
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Generate Live Reports:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val quickPrompts = listOf(
                                        "🚇 Train Status" to "Check the latest Mumbai local train, metro and rail transit status updates for today.",
                                        "🌧️ Weather & Tide" to "Provide a detailed weather report and high/low tide timings for Mumbai city today.",
                                        "📞 Emergency Helplines" to "List the essential MCGM, BMC, police, fire, and disaster management emergency helpline numbers in Mumbai."
                                    )
                                    
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(quickPrompts) { (label, promptText) ->
                                            AssistChip(
                                                onClick = {
                                                    if (!isAiPartnerGenerating) {
                                                        aiPartnerQuery = label
                                                        isAiPartnerGenerating = true
                                                        aiPartnerResponse = ""
                                                        coroutineScope.launch {
                                                            try {
                                                                val prompt = "You are a live Mumbai AI assistant. Provide a highly accurate, structured, and helpful response for the user's request: $promptText. Make sure to use emojis and clear sections."
                                                                val response = geminiService.sendMessage(prompt)
                                                                aiPartnerResponse = response
                                                            } catch (e: Exception) {
                                                                aiPartnerResponse = "Failed to fetch report: ${e.localizedMessage}"
                                                            } finally {
                                                                isAiPartnerGenerating = false
                                                            }
                                                        }
                                                    }
                                                },
                                                label = { Text(label, fontSize = 11.sp) },
                                                colors = AssistChipDefaults.assistChipColors(
                                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            
                            // INPUT AND ACTION ROW
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = aiPartnerQuery,
                                    onValueChange = { aiPartnerQuery = it },
                                    placeholder = { Text("Ask your AI Partner...", fontSize = 14.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_partner_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    trailingIcon = {
                                        if (aiPartnerQuery.isNotEmpty()) {
                                            IconButton(onClick = { aiPartnerQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Clear input",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                )
                                
                                Button(
                                    onClick = {
                                        if (aiPartnerQuery.isNotBlank() && !isAiPartnerGenerating) {
                                            isAiPartnerGenerating = true
                                            aiPartnerResponse = ""
                                            val queryToSend = aiPartnerQuery
                                            coroutineScope.launch {
                                                try {
                                                    val prompt = "You are a live Mumbai AI assistant. Provide a highly accurate, structured, and helpful response for the user's request: $queryToSend. Make sure to use emojis and clear sections."
                                                    val response = geminiService.sendMessage(prompt)
                                                    aiPartnerResponse = response
                                                } catch (e: Exception) {
                                                    aiPartnerResponse = "Failed to connect to Gemini: ${e.localizedMessage}"
                                                } finally {
                                                    isAiPartnerGenerating = false
                                                }
                                            }
                                        }
                                    },
                                    enabled = aiPartnerQuery.isNotBlank() && !isAiPartnerGenerating,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier.testTag("ai_partner_submit")
                                ) {
                                    if (isAiPartnerGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Submit query",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            
                            // LIVE AI PARTNER REPORTS & RESPONSE FIELD
                            AnimatedVisibility(visible = aiPartnerResponse.isNotEmpty() || isAiPartnerGenerating) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    border = CardDefaults.outlinedCardBorder()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SmartToy,
                                                    contentDescription = "Gemini",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Live Assistant Report",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            
                                            IconButton(
                                                onClick = {
                                                    aiPartnerResponse = ""
                                                    aiPartnerQuery = ""
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Dismiss",
                                                    tint = MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        
                                        if (isAiPartnerGenerating && aiPartnerResponse.isEmpty()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 12.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "Generating live Gemini report...",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = aiPartnerResponse,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // REAL-TIME ALERTS SECTION WITH GOOGLE SEARCH GROUNDING
            item {
                LiveAlertsSection()
            }

            // HOME ACTION CARDS SECTION
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Quick Actions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    // Card 1: Talk to Saathi AI
                    HomeActionCard(
                        title = "Talk to Saathi AI",
                        subtitle = "Instant localized guide for routes, support & MCGM info",
                        icon = Icons.Default.SmartToy,
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconColor = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToChat,
                        testTag = "home_ai_chat_card"
                    )

                    // Card 2: Report Civic Complaint
                    HomeActionCard(
                        title = "Report Civic Complaint",
                        subtitle = "File potholes, waste, or supply issues directly to MCGM",
                        icon = Icons.Default.Campaign,
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconColor = MaterialTheme.colorScheme.secondary,
                        onClick = onNavigateToComplaint,
                        testTag = "home_complaint_card"
                    )

                    // Card 3: Metro Route & Timeline
                    HomeActionCard(
                        title = "Metro Route & Timeline",
                        subtitle = "Search metro lines, vertical timelines, fares & transit tips",
                        icon = Icons.Default.DirectionsTransit,
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconColor = MaterialTheme.colorScheme.tertiary,
                        onClick = onNavigateToMetroTimeline,
                        testTag = "home_metro_timeline_card"
                    )
                }
            }

            // REGISTERED CIVIC GRIEVANCES SECTION
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Registered Civic Grievances",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onNavigateToComplaintHistory,
                        modifier = Modifier.testTag("home_view_history_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "View History",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (AppSharedState.complaintsList.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "No Complaints",
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "No active complaints registered.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(AppSharedState.complaintsList, key = { it.id }) { complaint ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = complaint.category.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )

                                val badgeColor = when (complaint.status) {
                                    "Resolved" -> Color(0xFF2E7D32)
                                    "Assigned" -> Color(0xFF0288D1)
                                    else -> Color(0xFFE65100)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(badgeColor.copy(alpha = 0.12f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = complaint.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = complaint.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = complaint.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = "Location Pin",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = complaint.location,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                Text(
                                    text = complaint.date,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSosConfirmationBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSosConfirmationBottomSheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = "Emergency SOS",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Do you want to activate Emergency SOS? This will immediately request your location permission, fetch current coordinates, log an emergency alert, and show active dashboard actions.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            showSosConfirmationBottomSheet = false
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("confirm_send_sos_btn")
                    ) {
                        Text(
                            text = "Send SOS",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = { showSosConfirmationBottomSheet = false },
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("cancel_sos_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }

    if (isActivatingSos) {
        AlertDialog(
            onDismissRequest = {},
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            confirmButton = {},
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Activating Emergency SOS",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = sosStatusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Please keep this screen open while we connect to GPS satellites and log your alert with MCGM emergency dispatcher.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
fun LiveAlertsSection() {
    val geminiService = remember { GeminiService.getInstance() }
    val coroutineScope = rememberCoroutineScope()
    
    val mumbaiRegions = remember {
        listOf(
            "City-wide (Mumbai)",
            "Ward A (Colaba/Fort)",
            "Ward G-North (Dharavi/Dadar)",
            "Ward H-West (Bandra)",
            "Ward K-East (Andheri East)",
            "Western Suburbs",
            "Eastern Suburbs"
        )
    }
    
    val demoAlertsMap = remember {
        mapOf(
            "City-wide (Mumbai)" to """
                🌧️ **Weather Advisory**: Heavy rain alert issued by IMD for Mumbai and suburbs over the next 24 hours. High tide of 4.5m expected at 4:15 PM. Residents advised to avoid beaches.
                🚇 **Transit Alert**: Central and Western railway local trains are running 10-15 minutes behind schedule due to waterlogging near Kurla and Sion.
                ⚠️ **Traffic Update**: Slow moving traffic reported on Western Express Highway near Santacruz due to a minor breakdown.
                📢 **BMC Notification**: Disaster Management helpline 1916 is active. Temporary shelters set up at municipal schools in low-lying areas.
            """.trimIndent(),
            "Ward A (Colaba/Fort)" to """
                🌧️ **Weather Advisory**: Light to moderate rain. Seafront areas under high tide warning. High waves expected at Marine Drive.
                ⚠️ **Advisory**: BMC has deployed extra dewatering pumps at Netaji Subhash Chandra Bose Road to prevent waterlogging.
                📢 **MCGM Update**: Water supply pressure might be slightly lower today in Colaba area due to ongoing main line repairs.
            """.trimIndent(),
            "Ward G-North (Dharavi/Dadar)" to """
                🌧️ **Weather Update**: Heavy showers over Dadar. High risk of waterlogging near Hindmata.
                ⚠️ **Displacement Warning**: Residents in low-lying areas near Dharavi transition camps requested to remain alert and contact Ward G-North Disaster Room if water rises.
                🚇 **Railway Station**: Dadar junction platform dewatering pumps operating at full capacity. Express trains delayed by 10 mins.
            """.trimIndent(),
            "Ward H-West (Bandra)" to """
                ⚠️ **Road Closure**: Carter Road promenade partially barricaded due to high tide waves washing onto the walking track.
                🌧️ **Weather Update**: Intermittent heavy rain with gusty winds up to 45 km/h. Avoid parking under large trees.
                📢 **BMC Ward Alert**: Ward H-West helpline is fully active. Waterlogging at Linking Road cleared by municipal crews.
            """.trimIndent(),
            "Ward K-East (Andheri East)" to """
                ⚠️ **Underpass Warning**: Andheri subway is temporarily closed for traffic due to 2 feet of waterlogging. Traffic diverted to Gokhale Bridge.
                🌧️ **Weather Advisory**: Heavy localized downpours expected in Andheri and Marol.
                🚇 **Metro Update**: Mumbai Metro Line 1 operating normally with extra trains scheduled to accommodate diverted road commuters.
            """.trimIndent(),
            "Western Suburbs" to """
                🌧️ **Weather Advisory**: Red alert issued for Western Suburbs. Localized flooding reported in parts of Malad and Borivali.
                ⚠️ **Traffic Advisory**: Traffic congestion on JVLR due to water accumulation near Powai lake.
                🚇 **Railway Line**: Western Railway local trains operating with caution speed of 30 km/h in low-lying tracks.
            """.trimIndent(),
            "Eastern Suburbs" to """
                🌧️ **Weather Advisory**: Heavy rain. High alert for areas surrounding Mithi River.
                ⚠️ **Disaster Ward**: Water levels in Mithi River are currently being monitored closely; currently below danger mark.
                🚇 **Transit Alert**: Harbour line train service suspended between Chhatrapati Shivaji Maharaj Terminus (CSMT) and Vashi due to water on tracks at Chunabhatti.
            """.trimIndent()
        )
    }

    var selectedWard by remember { mutableStateOf("City-wide (Mumbai)") }
    var alertText by remember { mutableStateOf("") }
    var searchQueries by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var useDemoMode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun loadAlerts() {
        if (useDemoMode) {
            alertText = demoAlertsMap[selectedWard] ?: "No active alerts."
            searchQueries = listOf("mumbai monsoon live updates", "civic alerts $selectedWard")
            errorMessage = null
            isLoading = false
            return
        }

        isLoading = true
        errorMessage = null
        coroutineScope.launch {
            try {
                val (result, queries) = geminiService.fetchLiveAlerts(selectedWard)
                if (result.contains("API Key not configured", ignoreCase = true) || result.contains("Unable to load real-time alerts", ignoreCase = true)) {
                    errorMessage = result
                    // Fall back to demo mode gracefully but let the user know
                    useDemoMode = true
                    alertText = demoAlertsMap[selectedWard] ?: "No active alerts."
                    searchQueries = listOf("mumbai monsoon live updates", "civic alerts $selectedWard")
                } else {
                    alertText = result
                    searchQueries = queries
                }
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Failed to fetch live alerts."
                useDemoMode = true
                alertText = demoAlertsMap[selectedWard] ?: "No active alerts."
                searchQueries = listOf("mumbai monsoon live updates", "civic alerts $selectedWard")
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedWard, useDemoMode) {
        loadAlerts()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_alerts_section_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // HEADER SECTION
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = "Alerts",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Mumbai Live Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (useDemoMode && errorMessage != null) "Demo Mode (API Offline)" else "Grounded by Google Search",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useDemoMode && errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                
                // Refresh Button
                IconButton(
                    onClick = { loadAlerts() },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("live_alerts_refresh_btn"),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Alerts",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // REGIONAL HORIZONTAL SCROLL CHIPS
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                items(mumbaiRegions) { region ->
                    val isSelected = selectedWard == region
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedWard = region },
                        label = {
                            Text(
                                text = region,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("region_chip_${region.replace(" ", "_").replace("/", "_")}")
                    )
                }
            }

            // ALERT CONTENT
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Box(
                    modifier = Modifier
                        .padding(14.dp)
                        .fillMaxWidth()
                ) {
                    if (isLoading) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Searching web & generating latest updates...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GroundedAlertMarkdownText(text = alertText)

                            // Render Search queries if available to show grounding
                            if (searchQueries.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TravelExplore,
                                        contentDescription = "Search sources",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Search terms: " + searchQueries.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Gentle toggle option to switch modes manually if desired
            if (errorMessage != null && !useDemoMode) {
                Text(
                    text = errorMessage ?: "",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun GroundedAlertMarkdownText(text: String) {
    val lines = remember(text) { text.split("\n") }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        lines.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                val isBullet = trimmed.startsWith("*") || trimmed.startsWith("-") || trimmed.startsWith("•")
                val content = if (isBullet) {
                    trimmed.removePrefix("*").removePrefix("-").removePrefix("•").trim()
                } else {
                    trimmed
                }
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (isBullet) 6.dp else 0.dp)
                ) {
                    if (isBullet) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    
                    // Parse simple **bold** blocks
                    val annotatedContent = remember(content) {
                        content.split("**")
                    }
                    
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        annotatedContent.forEachIndexed { index, part ->
                            val isBold = index % 2 != 0
                            Text(
                                text = part,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                                color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
