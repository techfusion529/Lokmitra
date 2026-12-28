package com.techfusion.lokmitra.navigation

import kotlinx.serialization.Serializable

sealed interface LokMitraRoute {
    @Serializable
    data object Splash : LokMitraRoute

    @Serializable
    data object Onboarding : LokMitraRoute

    @Serializable
    data object Home : LokMitraRoute

    @Serializable
    data object Discover : LokMitraRoute

    @Serializable
    data object Documents : LokMitraRoute

    @Serializable
    data object Applications : LokMitraRoute

    @Serializable
    data object Profile : LokMitraRoute

    @Serializable
    data class DigiLockerFlow(
        val schemeId: String? = null,
        val schemeName: String? = null
    ) : LokMitraRoute

    @Serializable
    data class Voice(
        val initialMode: String = "chat",
        val initialPrompt: String? = null
    ) : LokMitraRoute
}
