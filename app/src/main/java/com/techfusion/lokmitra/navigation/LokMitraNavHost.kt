package com.techfusion.lokmitra.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.design.components.glassdropSurface
import com.techfusion.lokmitra.feature.applications.ApplicationsHubRoute
import com.techfusion.lokmitra.feature.discovery.DiscoverRoute
import com.techfusion.lokmitra.feature.documents.DigiLockerRoute
import com.techfusion.lokmitra.feature.home.HomeRoute
import com.techfusion.lokmitra.feature.onboarding.OnboardingRoute
import com.techfusion.lokmitra.feature.profile.ProfileRoute
import com.techfusion.lokmitra.feature.splash.SplashRoute
import com.techfusion.lokmitra.feature.voice.VoiceAssistantRoute
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NavPrefsEntryPoint {
    fun preferencesRepository(): UserPreferencesRepository
}

private data class SaarthiTourStep(
    val title: String,
    val message: String,
    val tabIndex: Int
)

private val SAARTHI_TOUR_STEPS = listOf(
    SaarthiTourStep("Home & Saarthi AI", "Start here anytime — ask me by text or hop on a real-time voice call in 23 Indian languages.", 0),
    SaarthiTourStep("Discover Schemes", "Browse Central and State schemes filtered automatically for your location and needs.", 1),
    SaarthiTourStep("Protected Docs Vault", "Store DigiLocker-verified Aadhaar, PAN, and uploads safely behind your device lock.", 2),
    SaarthiTourStep("Applications & Eligibility", "Check document checklists and instant eligibility readiness before applying on official portals.", 3),
    SaarthiTourStep("Your Profile", "Your Aadhaar photo, personal details, theme, and language stay synced across phone and web.", 4)
)

private data class BottomNavTab(
    val route: LokMitraRoute,
    val labelRes: Int,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(LokMitraRoute.Home, R.string.nav_home, Icons.Outlined.Home),
    BottomNavTab(LokMitraRoute.Discover, R.string.nav_discover, Icons.Outlined.Explore),
    BottomNavTab(LokMitraRoute.Documents, R.string.nav_documents, Icons.Outlined.Description),
    BottomNavTab(LokMitraRoute.Applications, R.string.nav_applications, Icons.Outlined.FolderOpen),
    BottomNavTab(LokMitraRoute.Profile, R.string.nav_profile, Icons.Outlined.Person)
)

@Composable
fun LokMitraNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember {
        EntryPointAccessors.fromApplication(context.applicationContext, NavPrefsEntryPoint::class.java)
            .preferencesRepository()
    }
    val prefs by prefsRepo.preferences.collectAsState(initial = null)
    var tourStepIdx by remember { mutableIntStateOf(0) }
    var dismissTourSession by remember { mutableStateOf(false) }

    val showBottomBar = bottomTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }
    val showTour = showBottomBar && !dismissTourSession && prefs != null && prefs?.hasCompletedAppTour == false

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                navController = navController,
                startDestination = LokMitraRoute.Splash
            ) {
                composable<LokMitraRoute.Splash> {
                    SplashRoute(
                        onNavigateToOnboarding = {
                            navController.navigate(LokMitraRoute.Onboarding) {
                                popUpTo(LokMitraRoute.Splash) { inclusive = true }
                            }
                        },
                        onNavigateToHome = {
                            navController.navigate(LokMitraRoute.Home) {
                                popUpTo(LokMitraRoute.Splash) { inclusive = true }
                            }
                        }
                    )
                }
                composable<LokMitraRoute.Onboarding> {
                    OnboardingRoute(
                        onOnboardingComplete = { openDigiLocker ->
                            navController.navigate(LokMitraRoute.Home) {
                                popUpTo(LokMitraRoute.Onboarding) { inclusive = true }
                            }
                            if (openDigiLocker) {
                                navController.navigate(LokMitraRoute.DigiLockerFlow())
                            }
                        }
                    )
                }
                composable<LokMitraRoute.Home> {
                    HomeRoute(
                        onOpenDiscover = {
                            navController.navigate(LokMitraRoute.Discover) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenDocs = {
                            navController.navigate(LokMitraRoute.Documents) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenApps = {
                            navController.navigate(LokMitraRoute.Applications) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenVoice = { mode, prompt ->
                            navController.navigate(LokMitraRoute.Voice(initialMode = mode, initialPrompt = prompt))
                        }
                    )
                }
                composable<LokMitraRoute.Discover> {
                    DiscoverRoute(
                        onVerifyWithDigiLocker = { schemeId, schemeName ->
                            navController.navigate(LokMitraRoute.DigiLockerFlow(schemeId, schemeName))
                        }
                    )
                }
                composable<LokMitraRoute.Documents> {
                    DigiLockerRoute(
                        schemeId = null,
                        schemeName = null,
                        onBack = null
                    )
                }
                composable<LokMitraRoute.Applications> {
                    ApplicationsHubRoute(
                        onOpenDiscover = {
                            navController.navigate(LokMitraRoute.Discover) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenDocuments = {
                            navController.navigate(LokMitraRoute.Documents) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
                composable<LokMitraRoute.Profile> {
                    ProfileRoute(
                        onSignedOut = {
                            navController.navigate(LokMitraRoute.Onboarding) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onConnectDigiLocker = {
                            navController.navigate(LokMitraRoute.DigiLockerFlow())
                        }
                    )
                }
                composable<LokMitraRoute.DigiLockerFlow> { entry ->
                    val args = entry.toRoute<LokMitraRoute.DigiLockerFlow>()
                    DigiLockerRoute(
                        schemeId = args.schemeId,
                        schemeName = args.schemeName,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable<LokMitraRoute.Voice> { entry ->
                    val args = entry.toRoute<LokMitraRoute.Voice>()
                    VoiceAssistantRoute(
                        initialMode = args.initialMode,
                        initialPrompt = args.initialPrompt,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        // First-Time Saarthi Guided Walkthrough Overlay
        if (showTour) {
            val step = SAARTHI_TOUR_STEPS[tourStepIdx.coerceIn(0, SAARTHI_TOUR_STEPS.lastIndex)]
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 94.dp)
                    .fillMaxWidth()
                    .glassdropSurface(
                        shape = RoundedCornerShape(24.dp),
                        isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
                        cornerRadiusDp = 24.dp,
                        borderWidth = 1.3.dp
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.saarthi_avatar),
                            contentDescription = "Saarthi",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp).clip(CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${tourStepIdx + 1}/${SAARTHI_TOUR_STEPS.size} · ${step.title}",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = step.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            dismissTourSession = true
                            scope.launch { prefsRepo.setAppTourCompleted(true) }
                        }) {
                            Text("Skip tour", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(listOf(Color(0xFFEA580C), Color(0xFFFF9933)))
                                )
                                .clickable {
                                    if (tourStepIdx < SAARTHI_TOUR_STEPS.lastIndex) {
                                        tourStepIdx++
                                        val nextTab = bottomTabs.getOrNull(SAARTHI_TOUR_STEPS[tourStepIdx].tabIndex)
                                        if (nextTab != null) {
                                            navController.navigate(nextTab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    } else {
                                        dismissTourSession = true
                                        scope.launch { prefsRepo.setAppTourCompleted(true) }
                                        navController.navigate(LokMitraRoute.Home) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = if (tourStepIdx < SAARTHI_TOUR_STEPS.lastIndex) "Next" else "Let’s Go",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // Floating Glassmorphic Capsule Bottom Navigation Bar (with soft bottom scrim to prevent overlap bleed-through)
        if (showBottomBar) {
            val isDarkNav = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val scrimBase = if (isDarkNav) Color(0xFF060C1A) else Color(0xFFF6F9FF)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                scrimBase.copy(alpha = 0.72f),
                                scrimBase.copy(alpha = 0.94f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 12.dp)
            ) {
                FloatingGlassBottomBar(
                    tabs = bottomTabs,
                    isSelected = { tab -> currentDest?.hasRoute(tab.route::class) == true },
                    onSelect = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    }
}

@Composable
private fun FloatingGlassBottomBar(
    tabs: List<BottomNavTab>,
    isSelected: (BottomNavTab) -> Boolean,
    onSelect: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pillShape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 22.dp else 14.dp,
                shape = pillShape,
                ambientColor = Color(0xFFFF9933).copy(alpha = 0.20f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(pillShape)
            .background(
                if (isDark) Color(0xFF0A1326).copy(alpha = 0.92f)
                else Color(0xFFFFFFFF).copy(alpha = 0.94f)
            )
            .glassdropSurface(
                shape = pillShape,
                isDark = isDark,
                cornerRadiusDp = 30.dp
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = isSelected(tab)
                val pillColor by animateColorAsState(
                    targetValue = when {
                        selected && isDark -> Color(0xFFFB923C).copy(alpha = 0.20f)
                        selected -> Color(0xFFFFEDD5)
                        else -> Color.Transparent
                    },
                    label = "nav_pill_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = when {
                        selected && isDark -> Color(0xFFFB923C)
                        selected -> Color(0xFFEA580C)
                        isDark -> Color(0xFFCBD5E1).copy(alpha = 0.78f)
                        else -> Color(0xFF475569)
                    },
                    label = "nav_content"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(tab) }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 30.dp)
                            .clip(CircleShape)
                            .background(pillColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Text(
                        text = stringResource(tab.labelRes),
                        color = contentColor,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
