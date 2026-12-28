package com.techfusion.lokmitra.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.auth.GoogleSignInHelper
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.LokMitraBannerLogoImage
import com.techfusion.lokmitra.core.design.components.glassdropSurface
import kotlinx.coroutines.launch

@Composable
fun OnboardingRoute(
    onOnboardingComplete: (openDigiLocker: Boolean) -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) onOnboardingComplete(uiState.openDigiLockerAfterComplete)
    }

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = uiState.step,
            transitionSpec = {
                (fadeIn() + slideInHorizontally { it / 6 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 6 })
            },
            label = "onboarding_step"
        ) { step ->
            when (step) {
                OnboardingStep.LOGIN -> CleanLoginStep(
                    isBusy = uiState.isSigningIn || uiState.isCheckingAccount,
                    errorMessage = uiState.errorMessage,
                    onGoogleSignIn = {
                        scope.launch {
                            GoogleSignInHelper.requestGoogleIdToken(context).fold(
                                onSuccess = viewModel::signInWithGoogleIdToken,
                                onFailure = { viewModel.reportError(it.message ?: "Google Sign-In failed.") }
                            )
                        }
                    }
                )

                OnboardingStep.LANGUAGE -> SaarthiLanguageStep(
                    selected = uiState.selectedLanguage,
                    onSelect = viewModel::selectLanguage,
                    onContinue = viewModel::advanceFromLanguage
                )

                OnboardingStep.DIGILOCKER -> SaarthiDigiLockerStep(
                    isSaving = uiState.isSaving,
                    onBack = viewModel::backToLanguage,
                    onConnect = { viewModel.finishOnboarding(launchDigiLocker = true) },
                    onSkip = { viewModel.finishOnboarding(launchDigiLocker = false) }
                )
            }
        }
    }
}

/** Minimal, modern Login screen: LokMitra branding & value highlights at top + sleek bottom Google Sign-In sheet. */
@Composable
private fun CleanLoginStep(
    isBusy: Boolean,
    errorMessage: String?,
    onGoogleSignIn: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Brand Hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            LokMitraBannerLogoImage(bannerHeight = 56.dp, contentAlignment = Alignment.CenterStart)

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Every Government\nScheme, Simplified.",
                style = MaterialTheme.typography.displaySmall.copy(
                    letterSpacing = (-0.6).sp,
                    lineHeight = 42.sp,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFFF9933), if (isDark) Color.White else Color(0xFF0F172A), Color(0xFF22C55E))
                    )
                ),
                fontWeight = FontWeight.ExtraBold
            )

            Text(
                text = "Speak naturally in 23 Indian languages, verify documents securely with DigiLocker, and discover benefits built for you.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 24.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                TrustFeatureRow(Icons.Outlined.Translate, Color(0xFFFF9933), "Voice guidance in 23 Indian languages")
                TrustFeatureRow(Icons.Outlined.VerifiedUser, Color(0xFF22C55E), "Instant verified fetch via DigiLocker")
                TrustFeatureRow(Icons.Outlined.Shield, Color(0xFF60A5FA), "No OTPs, passwords, or raw Aadhaar stored")
            }
        }

        // Sleek Bottom Glass Login Sheet (Log In / Sign Up — inspired by modern streaming apps)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .glassdropSurface(
                    shape = RoundedCornerShape(30.dp),
                    isDark = isDark,
                    cornerRadiusDp = 30.dp,
                    borderWidth = 1.2.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.saarthi_avatar),
                        contentDescription = "Saarthi",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                    )
                    Column {
                        Text(
                            text = "Log In / Sign Up",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Continue securely with your Google account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFF87171),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .shadow(14.dp, CircleShape, ambientColor = Color(0xFFFF9933).copy(alpha = 0.35f), spotColor = Color(0xFF138808).copy(alpha = 0.35f))
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFEA580C), Color(0xFF1D4ED8), Color(0xFF138808))
                            )
                        )
                        .clickable(enabled = !isBusy, onClick = onGoogleSignIn),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Signing you in…",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_google_logo),
                                    contentDescription = "Google",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Continue with Google",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                Text(
                    text = "By continuing, you agree to LokMitra’s Terms & Privacy Policy.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TrustFeatureRow(icon: ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f))
    }
}

/** Step 1 of 2 (New Users): Saarthi-guided 2-column native-script Language Picker (all 23 Indic languages). */
@Composable
private fun SaarthiLanguageStep(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onContinue: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Progress Bar (Step 1 of 2)
        StepIndicator(step = 1, total = 2)
        Spacer(Modifier.height(18.dp))

        // Saarthi Guide Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.saarthi_avatar),
                contentDescription = "Saarthi",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pick Your Language",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "I’ll guide you in the language you’re most comfortable with.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(AppLanguage.entries, key = { it.code }) { lang ->
                val isSelected = lang == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .glassdropSurface(
                            shape = RoundedCornerShape(18.dp),
                            isDark = isDark,
                            tintColor = if (isSelected) Color(0xFFFF9933) else null,
                            accentRim = if (isSelected) Color(0xFF22C55E) else Color(0xFF3B82F6),
                            cornerRadiusDp = 18.dp,
                            borderWidth = if (isSelected) 1.6.dp else 1.dp
                        )
                        .clickable { onSelect(lang) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lang.nativeName,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = lang.displayName,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFFEA580C), Color(0xFFFF9933), Color(0xFF138808))))
                .clickable(onClick = onContinue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Continue",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
    }
}

/** Step 2 of 2 (New Users): Saarthi-guided DigiLocker Connection step (auto-skipped for returning users). */
@Composable
private fun SaarthiDigiLockerStep(
    isSaving: Boolean,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onSkip: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    StepIndicator(step = 2, total = 2)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.saarthi_avatar),
                    contentDescription = "Saarthi",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp).clip(CircleShape)
                )

                Text(
                    text = "Connect DigiLocker",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Connect once and I’ll securely auto-fill your Aadhaar profile, photo, and eligibility checks — returning users stay automatically connected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassdropSurface(
                        shape = RoundedCornerShape(24.dp),
                        isDark = isDark,
                        cornerRadiusDp = 24.dp
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_digilocker_logo),
                            contentDescription = "DigiLocker",
                            modifier = Modifier.size(40.dp)
                        )
                        Column {
                            Text("Official DigiLocker Sync", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Aadhaar · PAN · Driving Licence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TrustFeatureRow(Icons.Outlined.VerifiedUser, Color(0xFF22C55E), "Instant verified badge across schemes")
                    TrustFeatureRow(Icons.Outlined.Shield, Color(0xFFFF9933), "Only masked IDs are shown in the app")
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF138808), Color(0xFF22C55E))))
                    .clickable(enabled = !isSaving, onClick = onConnect),
                contentAlignment = Alignment.Center
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text(
                        text = "Connect DigiLocker",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            TextButton(onClick = onSkip, enabled = !isSaving) {
                Text(
                    "Skip for now — take me Home",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun StepIndicator(step: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (i in 1..total) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(
                        if (i <= step) {
                            Brush.horizontalGradient(listOf(Color(0xFFFF9933), Color(0xFF22C55E)))
                        } else {
                            Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.16f)))
                        }
                    )
            )
        }
    }
}
