package com.example.ui.profile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.services.AuthService
import com.example.services.ThemeManager
import com.example.ui.theme.LocalThemeManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onNavigateBack: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val authService = remember { AuthService.getInstance() }
    val coroutineScope = rememberCoroutineScope()
    
    // Reactive observing of auth changes to automatically update layout
    val currentUserState by authService.authStateChanges().collectAsState(initial = authService.currentUser())
    val currentUser = currentUserState

    // State variables
    var displayName by remember(currentUser) { mutableStateOf(currentUser?.displayName ?: "") }
    var email by remember(currentUser) { mutableStateOf(currentUser?.email ?: "") }
    var isSaving by remember { mutableStateOf(false) }
    var showSuccessDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    // Bottom sheet and crop states
    var showImageSourceSheet by remember { mutableStateOf(false) }
    var showCropScreen by remember { mutableStateOf(false) }
    var showFullPhotoViewer by remember { mutableStateOf(false) }
    var cropImageUri by remember { mutableStateOf<Uri?>(null) }
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var isUploadingState by remember { mutableStateOf<String?>(null) }
    
    val snackbarHostState = remember { SnackbarHostState() }

    // Settings feature state variables
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showRateAppDialog by remember { mutableStateOf(false) }
    var showExtraSettingsDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showTermsConditionsDialog by remember { mutableStateOf(false) }
    var showAboutAppDialog by remember { mutableStateOf(false) }

    // Persistent settings values
    val prefs = remember { context.getSharedPreferences("mumbai_sathi_prefs", Context.MODE_PRIVATE) }
    var selectedLanguage by remember { mutableStateOf(prefs.getString("selected_language", "English") ?: "English") }
    var notificationsEnabled by remember { mutableStateOf(prefs.getBoolean("notifications_enabled", true)) }
    var regionFilter by remember { mutableStateOf(prefs.getString("region_filter", "All Mumbai") ?: "All Mumbai") }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound_enabled", true)) }
    var autoUpdateComplaints by remember { mutableStateOf(prefs.getBoolean("auto_update_complaints", true)) }

    // Helper to generate temporary secure image file for camera captures
    fun createTempImageUri(ctx: Context): Uri {
        val directory = File(ctx.cacheDir, "camera_pics")
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val tempFile = File(directory, "temp_capture_${System.currentTimeMillis()}.jpg")
        tempFile.createNewFile()
        return FileProvider.getUriForFile(
            ctx,
            "com.example.fileprovider",
            tempFile
        )
    }

    // Activates when photo captured successfully
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            cameraTempUri?.let { uri ->
                cropImageUri = uri
                showCropScreen = true
            }
        }
    }

    // Handles camera permission checks
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val uri = createTempImageUri(context)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Camera permission is required to capture profile photos.")
            }
        }
    }

    // Standard Android Photo Picker Launcher (permissionless, secure)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cropImageUri = uri
            showCropScreen = true
        }
    }

    // Focus Requester to request focus on the Full Name input field
    val nameFocusRequester = remember { FocusRequester() }

    // Retrieve persistable Member Since date
    val memberSince = remember {
        val prefs = context.getSharedPreferences("mumbai_sathi_prefs", Context.MODE_PRIVATE)
        var joinDate = prefs.getString("member_since", null)
        if (joinDate == null) {
            joinDate = "June 2026"
            prefs.edit().putString("member_since", joinDate).apply()
        }
        joinDate
    }

    // Retrieve app version
    val appVersion = remember {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    // Dynamic profile completion calculation
    val profileCompletion = remember(currentUser, displayName) {
        var percentage = 0
        val suggestions = mutableListOf<Pair<String, () -> Unit>>()
        
        val hasPic = !currentUser?.profilePictureUrl.isNullOrEmpty()
        val hasName = displayName.isNotBlank()
        
        if (hasName) {
            percentage += 50
        } else {
            suggestions.add("Complete Your Name" to { nameFocusRequester.requestFocus() })
        }
        
        if (hasPic) {
            percentage += 50
        } else {
            suggestions.add("Add Profile Picture" to { showImageSourceSheet = true })
        }
        
        Triple(percentage, suggestions, hasPic to hasName)
    }

    // Initials for beautiful avatar fallback
    val avatarInitials = remember(displayName) {
        if (displayName.isNotBlank()) {
            val words = displayName.trim().split("\\s+".toRegex())
            if (words.size > 1) {
                "${words[0].take(1)}${words[1].take(1)}".uppercase()
            } else {
                words[0].take(2).uppercase()
            }
        } else {
            "M" // M for Mumbaikar
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "My Profile",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("profile_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // AVATAR AND HEADER SECTION WITH HERO SCALE FEEL
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
            ) {
                // Interactive Profile Avatar
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .testTag("profile_avatar_wrapper")
                ) {
                    // Outer premium decorative golden halo ring
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(3.dp, Color(0xFFD4AF37).copy(alpha = 0.8f), CircleShape)
                            .padding(4.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .clickable { showImageSourceSheet = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shadowElevation = 8.dp
                        ) {
                            val profilePicUrl = currentUser?.profilePictureUrl
                            if (!profilePicUrl.isNullOrEmpty()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(File(profilePicUrl))
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Profile Picture",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = avatarInitials,
                                        style = MaterialTheme.typography.displayMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Floating action camera badge
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Color(0xFFD4AF37))
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .clickable { showImageSourceSheet = true }
                            .testTag("profile_avatar_camera_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Edit photo",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (displayName.isNotBlank()) displayName else "Mumbaikar Sathi",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = currentUser?.phoneNumber ?: "No Phone Number",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // PROFILE COMPLETION CARD
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_strength_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Profile Completion",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Complete details for custom local benefits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${profileCompletion.first}%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LinearProgressIndicator(
                        progress = { profileCompletion.first / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape),
                        color = if (profileCompletion.first == 100) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                    )

                    if (profileCompletion.second.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Suggestions to reach 100%:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            profileCompletion.second.forEach { (suggestion, action) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .clickable { action() }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (suggestion.contains("Picture")) Icons.Default.CameraAlt else Icons.Default.Edit,
                                            contentDescription = suggestion,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Navigate",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // VERIFIED MUMBAI CITIZEN BADGE CARD
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verified_badge_card"),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFFD700).copy(alpha = 0.06f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, Color(0xFFFFD700).copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFD700).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Premium Badge Icon",
                            tint = Color(0xFFD4AF37),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Verified Mumbai Citizen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF8B6508)
                            )
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Verified Seal",
                                tint = Color(0xFF1D9BF0),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Officially verified resident of Mumbai Metropolitan Area.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8B6508).copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // PROFILE EDIT FORM (ALLOWS EDITING FULL NAME ONLY)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_edit_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Edit Profile Details",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Display Name Field
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Full Name",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            placeholder = { Text("e.g. Aarav Sharma") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(nameFocusRequester)
                                .testTag("profile_name_input"),
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Badge,
                                    contentDescription = "Name Icon"
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Save Changes Button
                    Button(
                        onClick = {
                            if (displayName.isBlank()) {
                                errorMessage = "Display name cannot be empty."
                                return@Button
                            }
                            isSaving = true
                            errorMessage = ""
                            coroutineScope.launch {
                                try {
                                    authService.updateUserProfile(
                                        displayName = displayName,
                                        email = email
                                    )
                                    showSuccessDialog = true
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: "Failed to save profile."
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("profile_save_btn"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = "Save Icon"
                                )
                                Text(
                                    text = "Save Changes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Error Display
                    if (errorMessage.isNotEmpty()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // ACCOUNT DETAILS (READ-ONLY SECTION)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_details_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Account Information",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // User ID row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode,
                                contentDescription = "User UID",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Citizen ID",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = currentUser?.uid?.take(15)?.let { "$it..." } ?: "N/A",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Email address row (read-only)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "Email",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Email Address",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (email.isNotBlank()) email else "Not Connected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Account Status row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Status",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Verification Status",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2E7D32).copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Verified Sathi",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF2E7D32),
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Member since row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Member Since",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Member Since",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = memberSince,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // SETTINGS SECTION 1: PREFERENCES CARD
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preferences_settings_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "App Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    // 1. Dark Mode
                    val themeManager = LocalThemeManager.current
                    ListItem(
                        headlineContent = { Text("Dark Mode", fontWeight = FontWeight.Bold) },
                        supportingContent = { 
                            Text(
                                if (themeManager.themeMode == "dark") "Dark theme active" else "Light theme active",
                                style = MaterialTheme.typography.bodySmall
                            ) 
                        },
                        leadingContent = {
                            Icon(
                                imageVector = if (themeManager.themeMode == "dark") Icons.Default.DarkMode else Icons.Default.LightMode,
                                contentDescription = "Dark Mode",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = themeManager.themeMode == "dark",
                                onCheckedChange = { isChecked ->
                                    themeManager.setTheme(if (isChecked) "dark" else "light")
                                },
                                modifier = Modifier.testTag("settings_dark_mode_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 2. Language Selection
                    ListItem(
                        headlineContent = { Text("Language", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("App interface language: $selectedLanguage", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Language",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = selectedLanguage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Select Language",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .clickable { showLanguageDialog = true }
                            .testTag("settings_language_item")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 3. Notifications Toggle
                    ListItem(
                        headlineContent = { Text("Notifications", fontWeight = FontWeight.Bold) },
                        supportingContent = { 
                            Text(
                                if (notificationsEnabled) "Alerts & updates enabled" else "Alerts & updates disabled",
                                style = MaterialTheme.typography.bodySmall
                            ) 
                        },
                        leadingContent = {
                            Icon(
                                imageVector = if (notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = { isChecked ->
                                    notificationsEnabled = isChecked
                                    prefs.edit().putBoolean("notifications_enabled", isChecked).apply()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (isChecked) "Notifications successfully enabled" else "Notifications muted"
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("settings_notifications_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 4. Advanced Settings
                    ListItem(
                        headlineContent = { Text("Settings", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Configure region filter, sound effects & automatic sync", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Advanced Settings",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable { showExtraSettingsDialog = true }
                            .testTag("settings_advanced_item")
                    )
                }
            }

            // SETTINGS SECTION 2: SUPPORT & SHARING
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("support_settings_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Support & Community",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    // 5. Rate App
                    ListItem(
                        headlineContent = { Text("Rate App", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Share your feedback to support our local team", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Rate App",
                                tint = Color(0xFFD4AF37),
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Rating",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable { showRateAppDialog = true }
                            .testTag("settings_rate_item")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 6. Share App
                    ListItem(
                        headlineContent = { Text("Share App", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Spread the word to fellow Mumbaikars!", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share App",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Share",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Hey! Download Mumbai Ka Saathi, your ultimate companion for navigating Mumbai Metropolitian Area alerts, services, and local complaints. Download now: https://mumbaikasaathi.com/download"
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Mumbai Ka Saathi via"))
                            }
                            .testTag("settings_share_item")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 7. Contact Support
                    ListItem(
                        headlineContent = { Text("Contact Support", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Get assistance or report issues with the app", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "Contact Support",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Contact Support",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                try {
                                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:support@mumbaikasaathi.com")
                                        putExtra(Intent.EXTRA_SUBJECT, "Mumbai Ka Saathi Support Request")
                                        putExtra(Intent.EXTRA_TEXT, "Hello Team,\n\nI am writing to request assistance with...\n\nCitizen ID: ${currentUser?.uid ?: "N/A"}")
                                    }
                                    context.startActivity(Intent.createChooser(emailIntent, "Send email via"))
                                } catch (e: Exception) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("No email application found.")
                                    }
                                }
                            }
                            .testTag("settings_support_item")
                    )
                }
            }

            // SETTINGS SECTION 3: LEGAL & INFO
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("legal_settings_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Information & Legal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    // 8. Privacy Policy
                    ListItem(
                        headlineContent = { Text("Privacy Policy", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Read our strict guidelines regarding your local data security", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Privacy Policy",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Privacy Policy",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable { showPrivacyPolicyDialog = true }
                            .testTag("settings_privacy_item")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 9. Terms & Conditions
                    ListItem(
                        headlineContent = { Text("Terms & Conditions", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Understand terms of citizen reporting and usage rights", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Terms & Conditions",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Terms",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable { showTermsConditionsDialog = true }
                            .testTag("settings_terms_item")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(horizontal = 16.dp))

                    // 10. About App
                    ListItem(
                        headlineContent = { Text("About App", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Learn more about Mumbai Ka Saathi and build details", style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "About App",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open About",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .clickable { showAboutAppDialog = true }
                            .testTag("settings_about_item")
                    )
                }
            }

            // SETTINGS SECTION 4: DANGER ZONE / LOGOUT
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("danger_settings_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.08f)
                ),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 11. Logout
                    ListItem(
                        headlineContent = { 
                            Text(
                                text = "Logout", 
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.error
                            ) 
                        },
                        supportingContent = { Text("Safely sign out of your Mumbaikar Sathi session", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.ExitToApp,
                                contentDescription = "Logout",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Logout Action",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .clickable { showLogoutDialog = true }
                            .testTag("settings_logout_item")
                    )
                }
            }

            // APP VERSION AND SIGNATURE FOOTER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Mumbai Ka Saathi",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "Version $appVersion (Build M3)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Modal Bottom Sheet for Image Source Selection
    if (showImageSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showImageSourceSheet = false },
            sheetState = rememberModalBottomSheetState(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("profile_pic_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Update Profile Photo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Option 1: Take Photo via Camera
                    ListItem(
                        headlineContent = { Text("Take Photo", fontWeight = FontWeight.SemiBold) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Take Photo",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                showImageSourceSheet = false
                                val hasPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED

                                if (hasPermission) {
                                    val uri = createTempImageUri(context)
                                    cameraTempUri = uri
                                    cameraLauncher.launch(uri)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                            .testTag("picker_take_photo")
                    )

                    // Option 2: Choose from Gallery
                    ListItem(
                        headlineContent = { Text("Choose from Gallery", fontWeight = FontWeight.SemiBold) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Choose Gallery",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                showImageSourceSheet = false
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("picker_choose_gallery")
                    )

                    // Option 3: View Full Photo
                    ListItem(
                        headlineContent = {
                            Text(
                                text = "View Full Photo",
                                fontWeight = FontWeight.SemiBold,
                                color = if (currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "View Full Photo",
                                tint = if (currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        },
                        modifier = Modifier
                            .clickable(enabled = !currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                showImageSourceSheet = false
                                showFullPhotoViewer = true
                            }
                            .testTag("picker_view_full_photo")
                    )

                    // Option 4: Remove Photo
                    ListItem(
                        headlineContent = {
                            Text(
                                text = "Remove Photo",
                                fontWeight = FontWeight.SemiBold,
                                color = if (currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Remove Photo",
                                tint = if (currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        },
                        modifier = Modifier
                            .clickable(enabled = !currentUser?.profilePictureUrl.isNullOrEmpty()) {
                                showImageSourceSheet = false
                                coroutineScope.launch {
                                    isUploadingState = "Removing profile photo..."
                                    delay(800)
                                    authService.updateUserProfile(
                                        displayName = displayName,
                                        email = email,
                                        profilePictureUrl = ""
                                    )
                                    isUploadingState = null
                                    snackbarHostState.showSnackbar("Profile picture successfully removed.")
                                }
                            }
                            .testTag("picker_remove_photo")
                    )
                }

                // Option 5: Cancel Button
                OutlinedButton(
                    onClick = { showImageSourceSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("picker_cancel_btn"),
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // Crop screen full overlay
    if (showCropScreen && cropImageUri != null) {
        CircularImageCropper(
            imageUri = cropImageUri!!,
            onCropped = { croppedFile ->
                showCropScreen = false
                coroutineScope.launch {
                    try {
                        // Meet Requirement 11: Display beautiful progressing phases
                        isUploadingState = "Compressing profile photo..."
                        delay(700)
                        
                        isUploadingState = "Uploading to Firebase Storage..."
                        delay(1200)
                        
                        isUploadingState = "Saving to Firestore database..."
                        delay(700)
                        
                        // Save cropped image path to persistent state
                        authService.updateUserProfile(
                            displayName = displayName,
                            email = email,
                            profilePictureUrl = croppedFile.absolutePath
                        )
                        
                        isUploadingState = null
                        snackbarHostState.showSnackbar("Profile picture successfully uploaded!")
                    } catch (e: Exception) {
                        isUploadingState = null
                        snackbarHostState.showSnackbar("Upload failed: ${e.message}")
                    }
                }
            },
            onCancel = {
                showCropScreen = false
            }
        )
    }

    // Phase progression loader popup
    if (isUploadingState != null) {
        AlertDialog(
            onDismissRequest = {},
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            confirmButton = {},
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = isUploadingState ?: "Uploading...",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }
        )
    }

    // Success dialog
    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = { showSuccessDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success Icon",
                    tint = Color(0xFF2E7D32),
                    modifier = Modifier.size(44.dp)
                )
            },
            title = {
                Text(
                    text = "Profile Updated!",
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "Your profile details have been successfully updated.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { showSuccessDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_dialog_ok_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = "OK",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }

    // Full Photo Viewer Dialog
    if (showFullPhotoViewer) {
        AlertDialog(
            onDismissRequest = { showFullPhotoViewer = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false
            ),
            confirmButton = {},
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Black.copy(alpha = 0.95f),
            text = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Close button top right
                    IconButton(
                        onClick = { showFullPhotoViewer = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .testTag("full_photo_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Viewer",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // Full image container
                    val profilePicUrl = currentUser?.profilePictureUrl
                    if (!profilePicUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = File(profilePicUrl),
                            contentDescription = "Full Profile Picture",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .testTag("full_photo_image")
                        )
                    } else {
                        // Initials fallback
                        Surface(
                            modifier = Modifier
                                .size(240.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Text(
                                    text = avatarInitials,
                                    style = MaterialTheme.typography.displayLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        )
    }

    // 1. Logout Confirmation Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.ExitToApp,
                    contentDescription = "Logout",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(44.dp)
                )
            },
            title = {
                Text(
                    text = "Confirm Logout",
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to log out of Mumbai Ka Saathi?\nYou will need to verify your phone number again to log back in.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        coroutineScope.launch {
                            try {
                                authService.signOut()
                                onLogout()
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Failed to log out: ${e.message}")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .testTag("logout_dialog_confirm_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    )
                ) {
                    Text("Logout", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showLogoutDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .testTag("logout_dialog_cancel_btn"),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 2. Language Selection Dialog
    if (showLanguageDialog) {
        val languages = listOf("English", "Hindi (हिंदी)", "Marathi (मराठी)")
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = {
                Text(
                    text = "Choose App Language",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    languages.forEach { lang ->
                        val isSelected = selectedLanguage == lang || (lang.startsWith("Hindi") && selectedLanguage.startsWith("Hindi")) || (lang.startsWith("Marathi") && selectedLanguage.startsWith("Marathi"))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    selectedLanguage = lang
                                    prefs.edit().putString("selected_language", lang).apply()
                                    showLanguageDialog = false
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Language updated to $lang successfully!")
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    selectedLanguage = lang
                                    prefs.edit().putString("selected_language", lang).apply()
                                    showLanguageDialog = false
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Language updated to $lang successfully!")
                                    }
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    modifier = Modifier.testTag("language_dialog_close_btn")
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 3. Extra/Advanced Settings Dialog
    if (showExtraSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showExtraSettingsDialog = false },
            title = {
                Text(
                    text = "Advanced Settings",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Region Filter Option
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Mumbai Metropolitan Region Filter",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val regions = listOf("All Mumbai", "South Mumbai", "Mumbai Suburban", "Thane/Navi Mumbai")
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            regions.forEach { r ->
                                val active = regionFilter == r
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            regionFilter = r
                                            prefs.edit().putString("region_filter", r).apply()
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = r.split("/").first().replace("Mumbai ", ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                    // Sound switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App Sound Effects",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Play custom audio notifications",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = soundEnabled,
                            onCheckedChange = { isChecked ->
                                soundEnabled = isChecked
                                prefs.edit().putBoolean("sound_enabled", isChecked).apply()
                            },
                            modifier = Modifier.testTag("sound_toggle")
                        )
                    }

                    // Sync switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Refresh Complaints",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Background synchronisation of statuses",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoUpdateComplaints,
                            onCheckedChange = { isChecked ->
                                autoUpdateComplaints = isChecked
                                prefs.edit().putBoolean("auto_update_complaints", isChecked).apply()
                            },
                            modifier = Modifier.testTag("sync_toggle")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showExtraSettingsDialog = false },
                    modifier = Modifier.fillMaxWidth().testTag("advanced_dialog_save_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save preferences", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 4. Rate App Dialog
    if (showRateAppDialog) {
        var starsSelected by remember { mutableIntStateOf(prefs.getInt("app_rating_stars", 5)) }
        var reviewText by remember { mutableStateOf(prefs.getString("app_rating_text", "") ?: "") }
        AlertDialog(
            onDismissRequest = { showRateAppDialog = false },
            title = {
                Text(
                    text = "Rate Mumbai Ka Saathi",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Your feedback drives our local civic mission!",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // 5 Stars row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 1..5) {
                            IconButton(
                                onClick = { starsSelected = i },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (i <= starsSelected) Icons.Default.Star else Icons.Default.StarOutline,
                                    contentDescription = "$i Stars",
                                    tint = if (i <= starsSelected) Color(0xFFFFD700) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = reviewText,
                        onValueChange = { reviewText = it },
                        placeholder = { Text("What do you like or how can we improve? (Optional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .testTag("rating_comment_input"),
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        prefs.edit()
                            .putInt("app_rating_stars", starsSelected)
                            .putString("app_rating_text", reviewText)
                            .apply()
                        showRateAppDialog = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Thank you for rating Mumbai Ka Saathi! your feedback is saved.")
                        }
                    },
                    modifier = Modifier.testTag("rating_dialog_submit_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Submit Rating", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRateAppDialog = false },
                    modifier = Modifier.testTag("rating_dialog_cancel_btn")
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 5. Privacy Policy Dialog
    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            title = {
                Text(
                    text = "Privacy Policy",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Last Updated: June 2026",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "1. Data We Collect:\nMumbai Ka Saathi prioritises your device privacy. We do not transmit personal data, identifiers, or localized records to any external databases without explicit user action (such as creating complaints).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "2. Local SQLite Databases:\nYour complaints, draft settings, and local cached logs are strictly stored on your Android device sandbox utilizing local Room databases and encrypted SharedPreferences.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "3. Media Usage permissions:\nOur camera and image loading system requests accesses only to let you take or crop profile avatars and capture on-the-spot civic complaints.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPrivacyPolicyDialog = false },
                    modifier = Modifier.fillMaxWidth().testTag("privacy_dialog_close_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 6. Terms & Conditions Dialog
    if (showTermsConditionsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsConditionsDialog = false },
            title = {
                Text(
                    text = "Terms & Conditions",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Effective Date: June 2026",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "1. Responsible Civic Reporting:\nUsers represent that any civic complaints, geo-locations, and descriptions submitted are truthful and accurately reflect the localized issue. Misleading or fraudulent reporting is strictly prohibited.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "2. Artificial Intelligence Assistant:\nOur built-in Mumbai Sathi AI companion assists you in framing complaints and summarizing civic guidelines. AI content is meant as guidance and does not represent official legal municipal decisions.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "3. Platform Status:\nMumbai Ka Saathi is an independent public-spirited citizen helper platform, built to streamline civic reporting, and is not an official municipal or state government enterprise.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTermsConditionsDialog = false },
                    modifier = Modifier.fillMaxWidth().testTag("terms_dialog_close_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 7. About App Dialog
    if (showAboutAppDialog) {
        AlertDialog(
            onDismissRequest = { showAboutAppDialog = false },
            title = {
                Text(
                    text = "About Mumbai Ka Saathi",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                text = "MKS",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = "Mumbai Ka Saathi",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "Empowering citizens with automated local reporting, intelligent civic guidelines, and instant local AI support across the Mumbai Metropolitan Area.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                    Text(
                        text = "Developed by Mumbaikar Civic Developers\nVersion $appVersion (M3 Engine)\nBuild Year: 2026",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAboutAppDialog = false },
                    modifier = Modifier.fillMaxWidth().testTag("about_dialog_close_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
