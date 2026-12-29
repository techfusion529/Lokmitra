package com.techfusion.lokmitra.feature.voice

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.techfusion.lokmitra.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.core.design.components.AmbientNavyBackground
import com.techfusion.lokmitra.core.design.components.LanguageSelectorPill
import com.techfusion.lokmitra.core.design.theme.ElectricBlue400
import com.techfusion.lokmitra.core.design.theme.UmangSaffron400
import kotlin.math.roundToInt

private val GEMINI_STARTERS = listOf(
    R.string.saarthi_starter_1,
    R.string.saarthi_starter_2,
    R.string.saarthi_starter_3,
    R.string.saarthi_starter_4
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantRoute(
    onBack: () -> Unit,
    initialMode: String = "chat",
    initialPrompt: String? = null,
    viewModel: VoiceAssistantViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var textInput by rememberSaveable { mutableStateOf("") }
    var copiedId by remember { mutableStateOf<String?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var didApplyInit by rememberSaveable { mutableStateOf(false) }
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

    LaunchedEffect(Unit) {
        if (!didApplyInit) {
            didApplyInit = true
            if (initialMode == "call") {
                viewModel.setSaarthiMode(SaarthiMode.CALL)
                requestMicAndRun(viewModel::startLiveCall)
            } else if (!initialPrompt.isNullOrBlank()) {
                viewModel.sendTextUtterance(initialPrompt)
            }
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.streamingReply) {
        if (uiState.saarthiMode == SaarthiMode.CHAT) {
            val total = uiState.messages.size + if (uiState.streamingReply.isNotEmpty() || uiState.streamingA2ui != null) 1 else 0
            if (total > 0) listState.animateScrollToItem(total - 1)
        }
    }

    AmbientNavyBackground(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-screen bottom-to-top ambient glow ONLY in Live Call mode (NO wavy ribbons!)
            if (uiState.saarthiMode == SaarthiMode.CALL && uiState.callEndedSummary == null) {
                BottomToTopGlow(
                    mode = uiState.mode,
                    amplitude = uiState.liveAmplitude,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Minimal Top Bar with Speaker / Earpiece Route Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            if (uiState.isCallActive) viewModel.endLiveCall()
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text(
                            stringResource(if (uiState.saarthiMode == SaarthiMode.CALL) R.string.saarthi_live_title else R.string.saarthi_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (uiState.saarthiMode == SaarthiMode.CHAT) {
                            IconButton(onClick = {
                                viewModel.loadSessions()
                                showHistorySheet = true
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = "Chat history",
                                    tint = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            IconButton(onClick = viewModel::startNewSession) {
                                Icon(
                                    imageVector = Icons.Outlined.AddComment,
                                    contentDescription = "New chat",
                                    tint = Color(0xFF22C55E)
                                )
                            }
                        }
                        // Global Speaker / Earpiece toggle (available in BOTH Chat & Live Call)
                        IconButton(onClick = viewModel::toggleAudioOutputRoute) {
                            val isSpeaker = uiState.audioOutputRoute == AudioOutputRoute.SPEAKER
                            Icon(
                                imageVector = if (isSpeaker) Icons.AutoMirrored.Outlined.VolumeUp else Icons.Outlined.Hearing,
                                contentDescription = if (isSpeaker) "Speaker on" else "Earpiece on",
                                tint = if (isSpeaker) Color(0xFFFF9933) else Color(0xFF22C55E)
                            )
                        }
                        LanguageSelectorPill(
                            selectedLanguage = uiState.selectedLanguage,
                            onLanguageSelected = viewModel::selectLanguage,
                            darkSurface = true
                        )
                    }
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        color = Color(0xFFF87171),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                if (uiState.saarthiMode == SaarthiMode.CHAT) {
                    // ==================== GEMINI-STYLE AIRY CHAT MODE ====================
                    uiState.lastPrism?.let { prism ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ElectricBlue400.copy(alpha = 0.14f),
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                        ) {
                            Text(
                                text = "${prism.intent.replace('_', ' ')} · ${(prism.confidence * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue400,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)
                    ) {
                        if (uiState.messages.isEmpty() && uiState.streamingReply.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 36.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.saarthi_avatar),
                                        contentDescription = "Saarthi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(82.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (uiState.firstName.isNotBlank()) "Hi, ${uiState.firstName}" else "Hi there",
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "I’m Saarthi",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            brush = Brush.horizontalGradient(
                                                listOf(Color(0xFFFF9933), Color.White, Color(0xFF22C55E))
                                            )
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.saarthi_hello_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.68f),
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    GEMINI_STARTERS.forEach { promptRes ->
                                        val prompt = stringResource(promptRes)
                                        Surface(
                                            onClick = { viewModel.sendTextUtterance(prompt) },
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color.White.copy(alpha = 0.06f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                prompt,
                                                color = Color.White.copy(alpha = 0.9f),
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(uiState.messages, key = { _, m -> m.id }) { idx, msg ->
                            if (msg.role == "user") {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = Color.White.copy(alpha = 0.11f),
                                        modifier = Modifier.fillMaxWidth(0.8f)
                                    ) {
                                        Text(
                                            msg.text,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.saarthi_avatar),
                                        contentDescription = "Saarthi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            msg.text,
                                            color = Color.White.copy(alpha = 0.95f),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        msg.a2ui?.let { surface ->
                                            A2UISurfaceRenderer(surface, onSuggestionClick = viewModel::sendTextUtterance)
                                        }
                                        Row(
                                            modifier = Modifier.padding(top = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Saarthi", msg.text))
                                                    copiedId = msg.id
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    if (copiedId == msg.id) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                    contentDescription = "Copy",
                                                    tint = if (copiedId == msg.id) Color(0xFF34D399) else Color.White.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.toggleSpeakMessage(msg) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                val speaking = uiState.playingMessageId == msg.id
                                                Icon(
                                                    if (speaking) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                                    contentDescription = "Listen",
                                                    tint = if (speaking) UmangSaffron400 else Color.White.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            if (idx == uiState.messages.lastIndex && msg.sourceUtterance != null) {
                                                IconButton(
                                                    onClick = viewModel::retryLastTurn,
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.Refresh,
                                                        contentDescription = "Retry",
                                                        tint = Color.White.copy(alpha = 0.55f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.streamingReply.isNotEmpty() || uiState.streamingA2ui != null) {
                            item(key = "streaming") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.saarthi_avatar),
                                        contentDescription = "Saarthi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (uiState.streamingReply.isNotEmpty()) {
                                            Text(
                                                uiState.streamingReply,
                                                color = Color.White.copy(alpha = 0.95f),
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                        }
                                        uiState.streamingA2ui?.let { surface ->
                                            A2UISurfaceRenderer(surface, onSuggestionClick = viewModel::sendTextUtterance)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (textInput.isEmpty()) {
                                    Text(
                                        stringResource(R.string.saarthi_ask_cta),
                                        color = Color.White.copy(alpha = 0.48f),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                BasicTextField(
                                    value = textInput,
                                    onValueChange = { textInput = it },
                                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                                    cursorBrush = SolidColor(ElectricBlue400),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(onClick = { requestMicAndRun(viewModel::toggleChatMic) }) {
                                Icon(
                                    Icons.Outlined.Mic,
                                    contentDescription = "Voice input",
                                    tint = if (uiState.mode == VoiceSessionMode.LISTENING) UmangSaffron400 else Color.White.copy(alpha = 0.8f)
                                )
                            }
                            if (textInput.isNotBlank()) {
                                FilledIconButton(
                                    onClick = {
                                        val q = textInput
                                        textInput = ""
                                        viewModel.sendTextUtterance(q)
                                    },
                                    enabled = !uiState.isSending,
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = ElectricBlue400,
                                        contentColor = Color(0xFF060C1A)
                                    ),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = "Send",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                FilledIconButton(
                                    onClick = {
                                        viewModel.setSaarthiMode(SaarthiMode.CALL)
                                        requestMicAndRun(viewModel::startLiveCall)
                                    },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.14f),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.GraphicEq,
                                        contentDescription = "Live Call",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(
                            if (uiState.audioOutputRoute == AudioOutputRoute.SPEAKER) R.string.saarthi_output_speaker
                            else R.string.saarthi_output_earpiece
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.42f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                } else {
                    // ==================== LIVE CALL MODE (Bottom-to-Top Glow + Live Word Captions) ====================
                    val ended = uiState.callEndedSummary
                    if (ended != null) {
                        // Calm, clean post-call screen (does NOT dump into raw chat!)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.saarthi_avatar),
                                contentDescription = "Saarthi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(
                                stringResource(R.string.saarthi_call_ended),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(Modifier.height(6.dp))
                            val m = ended.durationSeconds / 60
                            val s = ended.durationSeconds % 60
                            Text(
                                "%02d:%02d · %d %s".format(m, s, ended.turns, if (ended.turns == 1) "exchange" else "exchanges"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                            Spacer(Modifier.height(32.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.dismissCallEndedSummary()
                                        onBack()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(stringResource(R.string.saarthi_call_done), color = Color.White)
                                }
                                Button(
                                    onClick = { requestMicAndRun(viewModel::startLiveCall) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF34D399),
                                        contentColor = Color(0xFF060C1A)
                                    ),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.saarthi_call_again), fontWeight = FontWeight.Bold)
                                }
                            }
                            if (uiState.messages.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                TextButton(onClick = {
                                    viewModel.dismissCallEndedSummary()
                                    viewModel.setSaarthiMode(SaarthiMode.CHAT)
                                }) {
                                    Text(stringResource(R.string.saarthi_view_transcript), color = Color(0xFFFF9933))
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Top status pill
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 12.dp)
                            ) {
                                val mins = uiState.callSeconds / 60
                                val secs = uiState.callSeconds % 60
                                Text(
                                    if (!uiState.isCallActive) stringResource(R.string.saarthi_ready_to_talk)
                                    else "%02d:%02d · %s".format(
                                        mins,
                                        secs,
                                        stringResource(
                                            when (uiState.mode) {
                                                VoiceSessionMode.LISTENING -> if (uiState.isSttStreamingConnected) R.string.saarthi_status_live else R.string.saarthi_status_connecting
                                                VoiceSessionMode.THINKING -> R.string.saarthi_status_thinking
                                                VoiceSessionMode.SPEAKING -> R.string.saarthi_status_speaking
                                                else -> R.string.saarthi_status_ready
                                            }
                                        )
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uiState.mode == VoiceSessionMode.SPEAKING) UmangSaffron400 else ElectricBlue400
                                )
                            }

                            // Center Live Captions (NO boxy wall of text — only active live spoken words!)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                // User's live token-by-token caption
                                if (uiState.liveUserCaption.isNotBlank()) {
                                    Text(
                                        text = "“${uiState.liveUserCaption}”",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White.copy(alpha = 0.68f),
                                        textAlign = TextAlign.Center,
                                        lineHeight = 26.sp
                                    )
                                }

                                // Saarthi's synchronized word-by-word caption (or subtle listening hint)
                                AnimatedContent(
                                    targetState = uiState.liveAssistantCaption.ifBlank { uiState.statusHint },
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "live_caption"
                                ) { caption ->
                                    Text(
                                        text = caption,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = if (uiState.liveAssistantCaption.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (uiState.liveAssistantCaption.isNotBlank()) Color.White else Color.White.copy(alpha = 0.6f),
                                        textAlign = TextAlign.Center,
                                        lineHeight = 34.sp
                                    )
                                }
                            }

                            // Bottom Call Controls: Mute · Speaker/Earpiece · End Call
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(bottom = 26.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (uiState.isCallActive && uiState.mode == VoiceSessionMode.SPEAKING) {
                                    Surface(
                                        onClick = viewModel::interrupt,
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, UmangSaffron400.copy(alpha = 0.65f))
                                    ) {
                                        Text(
                                            stringResource(R.string.saarthi_tap_to_interrupt),
                                            color = UmangSaffron400,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!uiState.isCallActive) {
                                        Button(
                                            onClick = { requestMicAndRun(viewModel::startLiveCall) },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF34D399),
                                                contentColor = Color(0xFF060C1A)
                                            ),
                                            modifier = Modifier.height(56.dp)
                                        ) {
                                            Icon(Icons.Outlined.Call, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.saarthi_start_live_call), fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        FilledIconButton(
                                            onClick = viewModel::toggleMute,
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = Color.Black.copy(alpha = 0.38f),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Icon(
                                                if (uiState.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                                contentDescription = "Mute",
                                                tint = if (uiState.isMuted) Color(0xFFF87171) else Color.White
                                            )
                                        }

                                        FilledIconButton(
                                            onClick = viewModel::toggleAudioOutputRoute,
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = Color.Black.copy(alpha = 0.38f),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            val isSpeaker = uiState.audioOutputRoute == AudioOutputRoute.SPEAKER
                                            Icon(
                                                if (isSpeaker) Icons.AutoMirrored.Outlined.VolumeUp else Icons.Outlined.Hearing,
                                                contentDescription = if (isSpeaker) "Speaker" else "Earpiece",
                                                tint = if (isSpeaker) ElectricBlue400 else UmangSaffron400
                                            )
                                        }

                                        FilledIconButton(
                                            onClick = viewModel::endLiveCall,
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = Color(0xFFDC2626),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.size(62.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.CallEnd,
                                                contentDescription = "End Call",
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }

                                if (uiState.isCallActive) {
                                    Text(
                                        text = stringResource(
                                            if (uiState.audioOutputRoute == AudioOutputRoute.SPEAKER) R.string.saarthi_speaker
                                            else R.string.saarthi_earpiece
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Persisted Per-User Chat History Sessions Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0E172B)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.saarthi_chat_history),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    TextButton(onClick = {
                        viewModel.startNewSession()
                        showHistorySheet = false
                    }) {
                        Icon(Icons.Outlined.AddComment, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF22C55E))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.saarthi_new_chat), color = Color(0xFF22C55E), fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                if (uiState.sessions.isEmpty()) {
                    Text(
                        stringResource(R.string.saarthi_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    uiState.sessions.forEach { sess ->
                        val active = sess.id == uiState.activeSessionId
                        Surface(
                            onClick = {
                                viewModel.openSession(sess.id)
                                showHistorySheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) Color(0xFFFF9933).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
                            border = if (active) BorderStroke(1.dp, Color(0xFFFF9933).copy(alpha = 0.6f)) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        sess.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        stringResource(R.string.saarthi_history_meta, sess.messageCount, sess.languageCode),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.6f)
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteSession(sess.id) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
