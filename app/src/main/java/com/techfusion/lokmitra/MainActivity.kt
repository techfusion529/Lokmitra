package com.techfusion.lokmitra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.core.common.LocalSarvamTransliterator
import com.techfusion.lokmitra.core.common.ProvideAppLanguage
import com.techfusion.lokmitra.core.design.theme.LokMitraTheme
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.navigation.LokMitraNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences by appViewModel.preferences.collectAsStateWithLifecycle()
            val overlayPair by appViewModel.uiStringOverlay.collectAsStateWithLifecycle()
            val activeOverrides = if (overlayPair.first == preferences.preferredLanguage) {
                overlayPair.second
            } else {
                emptyMap()
            }
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (preferences.themePreference) {
                ThemePreference.SYSTEM -> systemDark
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            LaunchedEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            CompositionLocalProvider(
                LocalSarvamTransliterator provides appViewModel::transliterateText
            ) {
                ProvideAppLanguage(
                    language = preferences.preferredLanguage,
                    stringOverrides = activeOverrides
                ) {
                    LokMitraTheme(darkTheme = useDarkTheme) {
                        LokMitraNavHost()
                    }
                }
            }
        }
    }
}
