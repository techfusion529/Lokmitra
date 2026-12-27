package com.techfusion.lokmitra.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.feature.discovery.DiscoverRoute
import com.techfusion.lokmitra.feature.documents.DigiLockerRoute
import com.techfusion.lokmitra.feature.home.HomeRoute
import com.techfusion.lokmitra.feature.onboarding.OnboardingRoute
import com.techfusion.lokmitra.feature.profile.ProfileRoute
import com.techfusion.lokmitra.feature.splash.SplashRoute

private data class BottomNavTab(
    val route: LokMitraRoute,
    val labelRes: Int,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(LokMitraRoute.Home, R.string.nav_home, Icons.Outlined.Home),
    BottomNavTab(LokMitraRoute.Discover, R.string.nav_discover, Icons.Outlined.Explore),
    BottomNavTab(LokMitraRoute.Applications, R.string.nav_applications, Icons.Outlined.FolderOpen),
    BottomNavTab(LokMitraRoute.Profile, R.string.nav_profile, Icons.Outlined.Person)
)

@Composable
fun LokMitraNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val showBottomBar = bottomTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentDest?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                            label = { Text(stringResource(tab.labelRes), maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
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
                composable<LokMitraRoute.Applications> {
                    MilestonePendingScreen(
                        title = "My Applications & Documents",
                        note = "Application tracking arrives in feat/applications-vault. You can connect DigiLocker or upload certificates now.",
                        actionLabel = "DigiLocker & Upload Documents",
                        onAction = { navController.navigate(LokMitraRoute.DigiLockerFlow()) }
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
            }
        }
    }
}

@Composable
private fun MilestonePendingScreen(
    title: String,
    note: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (actionLabel != null && onAction != null) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onAction,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(actionLabel)
                        }
                    }
                }
            }
        }
    }
}
