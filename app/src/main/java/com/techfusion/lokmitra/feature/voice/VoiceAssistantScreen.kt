package com.techfusion.lokmitra.feature.voice

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.core.design.components.AmbientNavyBackground
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LanguageSelectorPill
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.core.design.theme.ElectricBlue400
import com.techfusion.lokmitra.core.design.theme.Navy800
import com.techfusion.lokmitra.core.design.theme.UmangSaffron400
import kotlin.math.roundToInt

private val STARTER_PROMPTS = listOf(
    "Check my PM-KISAN eligibility",
    "Compare schemes available for me",
    "Ayushman Bharat (PM-JAY) details",
    "What documents should I upload?"
)

@Composable
fun VoiceAssistantRoute(
    onBack: () -> Unit,
    viewModel: VoiceAssistantViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var textInput by rememberSaveable { mutableStateOf("") }
    var copiedId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (uiState.saarthiMode == SaarthiMode.CALL) viewModel.startLiveCall()
            else viewModel.toggleChatMic()
        }
    }

    fun requestMicAndRun(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) action() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(uiState.messages.size, uiState.streamingReply) {
        if (uiState.saarthiMode == SaarthiMode.CHAT) {
            val total = uiState.messages.size + if (uiState.streamingReply.isNotEmpty() || uiState.streamingA2ui != null) 1 else 0
            if (total > 0) listState.animateScrollToItem(total - 1)
        }
    }

    AmbientNavyBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = {
                        viewModel.endLiveCall()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Saarthi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.12f)) {
                                Text("A2UI", style = MaterialTheme.typography.labelSmall, color = ElectricBlue400, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                            }
                        }
                        Text(
                            "saaras:v4 · sarvam-prism · 105B · bulbul:v3",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                LanguageSelectorPill(
                    selectedLanguage = uiState.selectedLanguage,
                    onLanguageSelected = viewModel::selectLanguage,
                    darkSurface = true
                )
            }

            Spacer(Modifier.height(8.dp))

            // Mode Segmented Switcher: Chat | Live Call
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    val isChat = uiState.saarthiMode == SaarthiMode.CHAT
                    Surface(
                        onClick = { viewModel.setSaarthiMode(SaarthiMode.CHAT) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isChat) ElectricBlue400 else Color.Transparent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (isChat) Color(0xFF060C1A) else Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Chat (A2UI)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (isChat) Color(0xFF060C1A) else Color.White)
                        }
                    }
                    Surface(
                        onClick = { viewModel.setSaarthiMode(SaarthiMode.CALL) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (!isChat) UmangSaffron400 else Color.Transparent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (!isChat) Color(0xFF060C1A) else Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Live Call", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (!isChat) Color(0xFF060C1A) else Color.White)
                        }
                    }
                }
            }

            uiState.lastPrism?.let { prism ->
                Spacer(Modifier.height(6.dp))
                StatusBadge(
                    text = "Prism: ${prism.intent.replace('_', ' ')} · ${(prism.confidence * 100).roundToInt()}%",
                    tone = BadgeTone.PRIMARY
                )
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF42181E), modifier = Modifier.fillMaxWidth()) {
                    Text(uiState.errorMessage.orEmpty(), color = Color(0xFFF87171), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(10.dp))
                }
            }

            if (uiState.saarthiMode == SaarthiMode.CHAT) {
                // ==================== CHAT MODE (A2UI) ====================
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    if (uiState.messages.isEmpty() && uiState.streamingReply.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Namaste — I’m Saarthi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(
                                    "Ask about schemes, compare benefits, view KPIs & tables, and open live official portals.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                STARTER_PROMPTS.forEach { prompt ->
                                    Surface(
                                        onClick = { viewModel.sendTextUtterance(prompt) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(prompt, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(uiState.messages, key = { _, m -> m.id }) { idx, msg ->
                        if (msg.role == "user") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(shape = RoundedCornerShape(16.dp), color = ElectricBlue400.copy(alpha = 0.22f)) {
                                    Text(msg.text, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Navy800.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Saarthi", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricBlue400)
                                        msg.modelTag?.let {
                                            Text("Token Factory · $it", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(msg.text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                    msg.a2ui?.let { surface ->
                                        A2UISurfaceRenderer(surface, onSuggestionClick = viewModel::sendTextUtterance)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Saarthi", msg.text))
                                            copiedId = msg.id
                                        }) {
                                            Icon(if (copiedId == msg.id) Icons.Outlined.Check else Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = if (copiedId == msg.id) Color(0xFF34D399) else Color.White.copy(alpha = 0.8f))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (copiedId == msg.id) "Copied" else "Copy", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(onClick = { viewModel.toggleSpeakMessage(msg) }) {
                                            val speakingThis = uiState.playingMessageId == msg.id
                                            Icon(if (speakingThis) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp), tint = if (speakingThis) UmangSaffron400 else Color.White.copy(alpha = 0.8f))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (speakingThis) "Stop" else "Listen", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                                        }
                                        if (idx == uiState.messages.lastIndex && msg.sourceUtterance != null) {
                                            TextButton(onClick = viewModel::retryLastTurn) {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White.copy(alpha = 0.8f))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Retry", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.streamingReply.isNotEmpty() || uiState.streamingA2ui != null) {
                        item(key = "streaming") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Navy800.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Saarthi", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricBlue400)
                                        Text("Streaming · 105B", style = MaterialTheme.typography.labelSmall, color = UmangSaffron400)
                                    }
                                    if (uiState.streamingReply.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(uiState.streamingReply, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    uiState.streamingA2ui?.let { surface ->
                                        A2UISurfaceRenderer(surface, onSuggestionClick = viewModel::sendTextUtterance)
                                    }
                                }
                            }
                        }
                    }
                }

                // Chat Composer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = { requestMicAndRun(viewModel::toggleChatMic) },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (uiState.mode == VoiceSessionMode.LISTENING) UmangSaffron400 else Color.White.copy(alpha = 0.12f),
                            contentColor = if (uiState.mode == VoiceSessionMode.LISTENING) Color(0xFF060C1A) else Color.White
                        ),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Speak", modifier = Modifier.size(22.dp))
                    }
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Ask Saarthi anything…", color = Color.White.copy(alpha = 0.5f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = ElectricBlue400,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = {
                            val q = textInput
                            textInput = ""
                            viewModel.sendTextUtterance(q)
                        },
                        enabled = textInput.isNotBlank() && !uiState.isSending,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = ElectricBlue400, contentColor = Color(0xFF060C1A)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", modifier = Modifier.size(20.dp))
                    }
                }
            } else {
                // ==================== LIVE CALL MODE (Phone Call + VAD + Barge-In) ====================
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 24.dp)) {
                        Text("Saarthi Live Call", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        val mins = uiState.callSeconds / 60
                        val secs = uiState.callSeconds % 60
                        val subtitle = if (!uiState.isCallActive) {
                            "Hands-free conversation with automatic barge-in interruptions"
                        } else {
                            "%02d:%02d · %s".format(mins, secs, uiState.mode.name)
                        }
                        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = ElectricBlue400)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        VoiceWaveVisualizer(mode = uiState.mode, amplitude = uiState.liveAmplitude)
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.statusHint,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!uiState.isCallActive) {
                            Button(
                                onClick = { requestMicAndRun(viewModel::startLiveCall) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34D399), contentColor = Color(0xFF060C1A)),
                                modifier = Modifier.height(56.dp)
                            ) {
                                Icon(Icons.Outlined.Call, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Start Live Call", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            FilledIconButton(
                                onClick = viewModel::toggleMute,
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Icon(if (uiState.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic, contentDescription = "Mute", tint = if (uiState.isMuted) Color(0xFFF87171) else Color.White)
                            }
                            if (uiState.mode == VoiceSessionMode.SPEAKING) {
                                Button(
                                    onClick = viewModel::interrupt,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = UmangSaffron400, contentColor = Color(0xFF060C1A))
                                ) {
                                    Text("Interrupt", fontWeight = FontWeight.Bold)
                                }
                            }
                            FilledIconButton(
                                onClick = viewModel::endLiveCall,
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                                modifier = Modifier.size(58.dp)
                            ) {
                                Icon(Icons.Outlined.CallEnd, contentDescription = "End Call", modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
