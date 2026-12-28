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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.techfusion.lokmitra.feature.applications.ApplicationsHubRoute
import com.techfusion.lokmitra.feature.discovery.DiscoverRoute
import com.techfusion.lokmitra.feature.documents.DigiLockerRoute
import com.techfusion.lokmitra.feature.home.HomeRoute
import com.techfusion.lokmitra.feature.onboarding.OnboardingRoute
import com.techfusion.lokmitra.feature.profile.ProfileRoute
import com.techfusion.lokmitra.feature.splash.SplashRoute
import com.techfusion.lokmitra.feature.voice.VoiceAssistantRoute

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

    val showBottomBar = bottomTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }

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
                        onOnboardingComplete = {
                            navController.navigate(LokMitraRoute.Home) {
                                popUpTo(LokMitraRoute.Onboarding) { inclusive = true }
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

        // Floating Glassmorphic Capsule Bottom Navigation Bar
        if (showBottomBar) {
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
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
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
    val glassBg = if (isDark) {
        Color(0xFF0E1930).copy(alpha = 0.80f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }
    val borderBrush = if (isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.24f),
                Color(0xFF60A5FA).copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                Color(0xFFCBD8EB),
                Color(0xFF93C5FD).copy(alpha = 0.5f),
                Color(0xFFE2E8F0)
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 18.dp else 10.dp,
                shape = pillShape,
                ambientColor = Color(0xFF3B82F6).copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            ),
        shape = pillShape,
        color = glassBg,
        border = BorderStroke(1.dp, borderBrush)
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
