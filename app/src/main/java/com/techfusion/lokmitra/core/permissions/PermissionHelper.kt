package com.techfusion.lokmitra.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class MicrophonePermissionStatus {
    NOT_REQUESTED,
    GRANTED,
    DENIED
}

interface PermissionChecker {
    fun isMicrophoneGranted(): Boolean
}

@Singleton
class PermissionHelper @Inject constructor(
    @param:ApplicationContext private val context: Context
) : PermissionChecker {
    override fun isMicrophoneGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }
}
