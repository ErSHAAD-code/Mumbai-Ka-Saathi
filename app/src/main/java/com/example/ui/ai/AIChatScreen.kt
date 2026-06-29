package com.example.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import com.example.navigation.AppSharedState
import com.example.navigation.ChatMessage
import com.example.services.GeminiService
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AIChatScreen(
    onNavigateBack: () -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val geminiService = remember { GeminiService.getInstance() }

    val context = LocalContext.current
    val voiceManager = remember { VoiceAssistantManager.getInstance(context) }
    var showVoiceSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun handleSend(messageText: String) {
        if (messageText.isBlank() || isGenerating) return
        
        val currentTime = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        
        // Add User Message
        AppSharedState.chatMessages.add(
            ChatMessage(
                id = System.currentTimeMillis().toString(),
                text = messageText,
                isUser = true,
                timestamp = currentTime
            )
        )
        
        textInput = ""
        isGenerating = true

        coroutineScope.launch {
            try {
                // Call upgraded Mumbai Expert Gemini API with full conversation memory context
                val response = geminiService.sendMumbaiExpertMessage(messageText, AppSharedState.chatMessages.toList())
                
                val responseTime = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                
                // Add AI response message
                val responseId = (System.currentTimeMillis() + 1).toString()
                AppSharedState.chatMessages.add(
                    ChatMessage(
                        id = responseId,
                        text = response,
                        isUser = false,
                        timestamp = responseTime
                    )
                )

                // Speak out-loud automatically if Auto Speak is enabled
                if (voiceManager.isAutoSpeakEnabled) {
                    voiceManager.speakText(responseId, response)
                }
            } catch (e: Exception) {
                AppSharedState.chatMessages.add(
                    ChatMessage(
                        id = (System.currentTimeMillis() + 1).toString(),
                        text = "Sorry, I couldn't connect. Error: ${e.localizedMessage ?: "Unknown API issue"}",
                        isUser = false,
                        timestamp = "Error"
                    )
                )
            } finally {
                isGenerating = false
            }
        }
    }

    // Request permissions dynamically
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            voiceManager.startListening(
                onPartialResult = { partial ->
                    textInput = partial
                },
                onFinalResult = { finalResult ->
                    textInput = finalResult
                    coroutineScope.launch {
                        delay(400) // brief delay for visual satisfaction before auto-send
                        handleSend(finalResult)
                    }
                },
                onErrorOccurred = { error ->
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(error)
                    }
                }
            )
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for voice assistant")
            }
        }
    }

    // Stop speaking when user exits screen
    DisposableEffect(Unit) {
        onDispose {
            voiceManager.stopSpeaking()
        }
    }

    // Initialize Saathi AI Expert Welcome Message if first time opening or has default old greeting
    LaunchedEffect(Unit) {
        val hasDefaultOrEmpty = AppSharedState.chatMessages.isEmpty() || 
            (AppSharedState.chatMessages.size == 1 && 
             (AppSharedState.chatMessages[0].text.contains("Namaskar") || 
              AppSharedState.chatMessages[0].text.contains("Namaste") ||
              AppSharedState.chatMessages[0].text.contains("Sathi")))
              
        if (hasDefaultOrEmpty) {
            AppSharedState.chatMessages.clear()
            AppSharedState.chatMessages.add(
                ChatMessage(
                    id = System.currentTimeMillis().toString(),
                    text = "👋 Namaste!\n\nMain Saathi AI hoon.\n\nMain Mumbai se judi News, Weather, Metro, Local Train, BEST Bus, Traffic, BMC Services, Tourist Places aur Civic Information me aapki madad kar sakta hoon.\n\nAaj main aapki kis baat me madad kar sakta hoon?",
                    isUser = false,
                    timestamp = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                )
            )
        }
    }

    // Scroll to bottom when a new message is added or typing state changes
    LaunchedEffect(AppSharedState.chatMessages.size, isGenerating) {
        if (AppSharedState.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(AppSharedState.chatMessages.size - 1)
        }
    }

    val suggestions = listOf(
        "📰 Mumbai News",
        "🌧 Weather",
        "🚇 Metro",
        "🚆 Local Train",
        "🚌 BEST Bus",
        "🚦 Traffic",
        "🏥 Hospitals",
        "🚔 Police",
        "🏛 BMC Services",
        "📍 Tourist Places"
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SmartToy,
                                    contentDescription = "AI Saathi",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Saathi AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Powered by Google Gemini",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("ai_chat_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showVoiceSettings = true },
                        modifier = Modifier.testTag("ai_chat_voice_settings")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Voice Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            AppSharedState.chatMessages.clear()
                            AppSharedState.chatMessages.add(
                                ChatMessage(
                                    id = System.currentTimeMillis().toString(),
                                    text = "👋 Namaste!\n\nMain Saathi AI hoon.\n\nMain Mumbai se judi News, Weather, Metro, Local Train, BEST Bus, Traffic, BMC Services, Tourist Places aur Civic Information me aapki madad kar sakta hoon.\n\nAaj main aapki kis baat me madad kar sakta hoon?",
                                    isUser = false,
                                    timestamp = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                                )
                            )
                        },
                        modifier = Modifier.testTag("ai_chat_new")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear Chat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Chat message list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
            ) {
                items(AppSharedState.chatMessages, key = { it.id }) { message ->
                    val isUser = message.isUser
                    val alignment = if (isUser) Alignment.End else Alignment.Start
                    val bubbleColor = if (isUser) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }
                    val textColor = if (isUser) {
                        Color.White
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val shape = if (isUser) {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 4.dp)
                    } else {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 20.dp)
                    }

                    // Check for JSON block in AI responses
                    val text = message.text
                    val hasJson = !isUser && text.contains("```json") && (text.indexOf("```", text.indexOf("```json") + 7) != -1)
                    
                    var conversationText = text
                    var jsonBlock: String? = null
                    
                    if (hasJson) {
                        try {
                            val startIdx = text.indexOf("```json")
                            val endIdx = text.indexOf("```", startIdx + 7)
                            if (endIdx > startIdx) {
                                jsonBlock = text.substring(startIdx + 7, endIdx).trim()
                                val textBefore = text.substring(0, startIdx).trim()
                                val textAfter = text.substring(endIdx + 3).trim()
                                conversationText = when {
                                    textBefore.isNotEmpty() && textAfter.isNotEmpty() -> "$textBefore\n\n$textAfter"
                                    textBefore.isNotEmpty() -> textBefore
                                    textAfter.isNotEmpty() -> textAfter
                                    else -> ""
                                }
                            }
                        } catch (e: Exception) {
                            // Keep conversationText as is
                        }
                    }

                    // Parse JSON outside composables to avoid try-catch compile errors
                    var jsonBlockObject: JSONObject? = null
                    if (jsonBlock != null) {
                        try {
                            jsonBlockObject = JSONObject(jsonBlock)
                        } catch (e: Exception) {
                            // Parsing error, fallback
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = alignment
                    ) {
                        if (conversationText.isNotEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = bubbleColor),
                                shape = shape,
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Column {
                                    Text(
                                        text = conversationText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textColor,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        lineHeight = 20.sp
                                    )

                                    // Voice Speaker playback controls on AI messages
                                    if (!isUser && voiceManager.isVoiceAssistantEnabled) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val isThisPlaying = voiceManager.currentlyPlayingMessageId == message.id && voiceManager.ttsStatus == TtsStatus.PLAYING
                                            val isThisPaused = voiceManager.currentlyPlayingMessageId == message.id && voiceManager.ttsStatus == TtsStatus.PAUSED
                                            
                                            IconButton(
                                                onClick = {
                                                    if (isThisPlaying) {
                                                        voiceManager.stopSpeaking()
                                                    } else {
                                                        voiceManager.speakText(message.id, conversationText, force = true)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .testTag("speak_play_pause_${message.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "Play or Pause",
                                                    tint = textColor.copy(alpha = 0.8f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            if (voiceManager.currentlyPlayingMessageId == message.id) {
                                                IconButton(
                                                    onClick = { voiceManager.stopSpeaking() },
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .testTag("speak_stop_${message.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Stop,
                                                        contentDescription = "Stop Speech",
                                                        tint = textColor.copy(alpha = 0.8f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Render rich Material 3 visual cards if JSON block is parsed successfully
                        if (jsonBlockObject != null) {
                            val cardType = jsonBlockObject.optString("cardType", "")
                            
                            Box(modifier = Modifier.widthIn(max = 300.dp)) {
                                when (cardType) {
                                    "transport" -> TransportCard(jsonBlockObject)
                                    "weather" -> WeatherCard(jsonBlockObject)
                                    "news" -> NewsResponseCard(jsonBlockObject)
                                    "hospital" -> PlaceResponseCard(jsonBlockObject, isHospital = true)
                                    "police" -> PlaceResponseCard(jsonBlockObject, isHospital = false)
                                    "bmc" -> BmcServiceCard(jsonBlockObject)
                                    "helpline" -> HelplineCard(jsonBlockObject)
                                }
                            }
                        } else if (jsonBlock != null && conversationText.isEmpty()) {
                            // Fallback if parsing fails and there is no conversation text
                            Card(
                                colors = CardDefaults.cardColors(containerColor = bubbleColor),
                                shape = shape,
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                        
                        Text(
                            text = message.timestamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp)
                        )
                    }
                }

                // Beautiful Typing / Loading Indicator Bubble
                if (isGenerating) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                ),
                                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 20.dp),
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Saathi AI is typing...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Suggestion Chips
            AnimatedVisibility(
                visible = !isGenerating && textInput.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions) { suggestion ->
                        SuggestionChip(
                            onClick = { handleSend(suggestion) },
                            label = { 
                                Text(
                                    text = suggestion, 
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                ) 
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.testTag("chat_suggest_${suggestion.replace(" ", "_").replace("📰_", "").replace("🌦_", "").replace("🚇_", "").replace("🚆_", "").replace("🚌_", "").replace("🚦_", "").replace("🏥_", "").replace("🚔_", "").replace("🏛_", "").replace("📍_", "")}")
                        )
                    }
                }
            }

            // Input Box
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                if (voiceManager.isListening) {
                    // Beautiful real-time speech visualizer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Recording",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (voiceManager.recognizedText.isEmpty()) "Listening..." else voiceManager.recognizedText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("listening_text")
                            )
                        }

                        VoicePulseWaveform(rmsPower = voiceManager.rmsPower)

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = { voiceManager.stopListening() },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .testTag("stop_listening_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = { 
                                Text(
                                    text = "Ask anything about Mumbai...", 
                                    style = MaterialTheme.typography.bodyMedium
                                ) 
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_msg_input"),
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            )
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        // Mic Button inside chat box
                        if (voiceManager.isVoiceAssistantEnabled) {
                            IconButton(
                                onClick = {
                                    val hasPermission = ContextCompat.checkSelfPermission(
                                        context,
                                        android.Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    
                                    if (hasPermission) {
                                        voiceManager.startListening(
                                            onPartialResult = { partial ->
                                                textInput = partial
                                            },
                                            onFinalResult = { finalResult ->
                                                textInput = finalResult
                                                coroutineScope.launch {
                                                    delay(400)
                                                    handleSend(finalResult)
                                                }
                                            },
                                            onErrorOccurred = { error ->
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(error)
                                                }
                                            }
                                        )
                                    } else {
                                        permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                    .testTag("chat_mic_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MicNone,
                                    contentDescription = "Voice Input",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        IconButton(
                            onClick = { handleSend(textInput) },
                            enabled = textInput.isNotBlank() && !isGenerating,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (textInput.isNotBlank() && !isGenerating) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                    }
                                )
                                .testTag("chat_send_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Message",
                                tint = if (textInput.isNotBlank() && !isGenerating) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Settings overlay dialog
    VoiceSettingsDialog(
        visible = showVoiceSettings,
        voiceManager = voiceManager,
        onDismiss = { showVoiceSettings = false }
    )
}

@Composable
fun VoicePulseWaveform(rmsPower: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_waveform")
    val barScales = (0..4).map { idx ->
        infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 350 + idx * 80, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_wave_bar_$idx"
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 6.dp)
    ) {
        barScales.forEach { scale ->
            // Scale dynamically using rmsPower
            val normalizedPower = (rmsPower + 2f).coerceIn(1f, 12f) / 12f
            val calculatedHeight = 8.dp + (20.dp * scale.value * normalizedPower)
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = calculatedHeight)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(MaterialTheme.colorScheme.error)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSettingsDialog(
    visible: Boolean,
    voiceManager: VoiceAssistantManager,
    onDismiss: () -> Unit
) {
    if (!visible) return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "Voice Assistant Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 1. Enable Voice Assistant
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Voice Mode",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Enable microphone recording & audio button",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = voiceManager.isVoiceAssistantEnabled,
                        onCheckedChange = { voiceManager.isVoiceAssistantEnabled = it },
                        modifier = Modifier.testTag("voice_assistant_toggle")
                    )
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant)

                // 2. Enable Auto Speak
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Speak Responses",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Automatically read Saathi AI replies aloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = voiceManager.isAutoSpeakEnabled,
                        onCheckedChange = { voiceManager.isAutoSpeakEnabled = it },
                        modifier = Modifier.testTag("auto_speak_toggle")
                    )
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant)

                // 3. Language Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Preferred Language",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val languages = listOf("Auto", "English", "Hindi")
                        languages.forEach { lang ->
                            val isSelected = voiceManager.speechLanguage == lang
                            FilterChip(
                                selected = isSelected,
                                onClick = { voiceManager.speechLanguage = lang },
                                label = { Text(lang) },
                                modifier = Modifier.testTag("lang_chip_$lang")
                            )
                        }
                    }
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant)

                // 4. Speech Speed
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Speech Rate",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.2fx", voiceManager.speechSpeed)}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Slider(
                        value = voiceManager.speechSpeed,
                        onValueChange = { voiceManager.speechSpeed = it },
                        valueRange = 0.5f..2.0f,
                        steps = 5,
                        modifier = Modifier.testTag("speech_speed_slider")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("voice_settings_done")
            ) {
                Text("Close")
            }
        }
    )
}
