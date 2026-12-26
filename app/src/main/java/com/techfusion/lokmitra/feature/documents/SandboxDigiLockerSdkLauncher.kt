package com.techfusion.lokmitra.feature.documents

import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.techfusion.lokmitra.data.remote.dto.SandboxSdkInitPayloadDto

sealed interface SandboxLaunchResult {
    data object LaunchedHostedFlow : SandboxLaunchResult
    data class SdkIntegrationRequired(val message: String) : SandboxLaunchResult
    data class LaunchFailed(val reason: String) : SandboxLaunchResult
}

/**
 * Adapter around the Sandbox.co.in DigiLocker Android SDK.
 *
 * Security & packaging note:
 * - Never embeds Sandbox API secrets or webhook secrets inside the APK.
 * - Uses the backend-issued [SandboxSdkInitPayloadDto.sessionId] and publishable key only.
 * - When Sandbox's hosted URL is returned, opens it in Chrome Custom Tabs.
 * - Once you add the official Sandbox DigiLocker Android AAR/Maven dependency from your
 *   Sandbox Console, wire `DigilockerSDK.instance.open(context, options)` inside this launcher.
 */
object SandboxDigiLockerSdkLauncher {
    fun launch(context: Context, initPayload: SandboxSdkInitPayloadDto): SandboxLaunchResult {
        val hostedUrl = initPayload.hostedUrl?.takeIf { it.isNotBlank() }
        if (hostedUrl != null) {
            return runCatching {
                CustomTabsIntent.Builder().build().launchUrl(context, hostedUrl.toUri())
                SandboxLaunchResult.LaunchedHostedFlow
            }.getOrElse { err ->
                SandboxLaunchResult.LaunchFailed(err.message ?: "Unable to launch DigiLocker consent screen.")
            }
        }
        return SandboxLaunchResult.SdkIntegrationRequired(
            "DigiLocker sign-in could not be opened right now. Please try again in a moment."
        )
    }
}
