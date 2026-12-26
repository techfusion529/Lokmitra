package com.techfusion.lokmitra.feature.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.auth.GoogleSignInHelper
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LokMitraBannerLogoImage
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.StateDistrictDropdownPair
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.core.permissions.MicrophonePermissionStatus
import kotlinx.coroutines.launch

@Composable
fun OnboardingRoute(
    onOnboardingComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicrophonePermissionResult(granted)
    }

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) onOnboardingComplete()
    }

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LokMitraBannerLogoImage(modifier = Modifier.height(48.dp))

            Text(
                text = "Welcome to LokMitra",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. Language Selection
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Preferred Language", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(AppLanguage.ENGLISH, AppLanguage.HINDI).forEach { lang ->
                        val selected = uiState.selectedLanguage == lang
                        OutlinedButton(
                            onClick = { viewModel.selectLanguage(lang) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(lang.nativeName)
                        }
                    }
                }
            }

            // 2. Google Sign-In
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Citizen Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                val profile = uiState.signedInProfile
                if (profile != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, fontWeight = FontWeight.SemiBold)
                            profile.email?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        StatusBadge(text = "Signed In", tone = BadgeTone.VERIFIED)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                GoogleSignInHelper.requestGoogleIdToken(context).fold(
                                    onSuccess = viewModel::signInWithGoogleIdToken,
                                    onFailure = { viewModel.reportError(it.message ?: "Google Sign-In failed.") }
                                )
                            }
                        },
                        enabled = !uiState.isSigningIn,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        if (uiState.isSigningIn) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Image(
                                painter = painterResource(R.drawable.ic_google_logo),
                                contentDescription = "Google",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 3. Location
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Your State & District", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                StateDistrictDropdownPair(
                    selectedState = uiState.state,
                    selectedDistrict = uiState.district,
                    onStateSelected = viewModel::selectState,
                    onDistrictSelected = viewModel::selectDistrict
                )
            }

            // 4. Permissions & Privacy Consent
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Permissions & Consent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (uiState.micPermissionStatus) {
                            MicrophonePermissionStatus.GRANTED -> "Microphone Enabled"
                            MicrophonePermissionStatus.DENIED -> "Microphone Denied — Tap to Retry"
                            else -> "Allow Microphone for Voice Guidance"
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = uiState.voiceConsentAccepted,
                        onCheckedChange = viewModel::setVoiceConsent
                    )
                    Text(
                        "I consent to voice audio processing for benefit guidance.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = uiState.documentConsentAccepted,
                        onCheckedChange = viewModel::setDocumentConsent
                    )
                    Text(
                        "I understand LokMitra never stores OTPs, passwords, or raw Aadhaar numbers.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = viewModel::finishOnboarding,
                enabled = !uiState.isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("Continue to LokMitra", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
