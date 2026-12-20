package com.example.ui.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

object LocalNetworkPermissionHelper {
    const val ANDROID_17_API_LEVEL = 37

    @SuppressLint("InlinedApi")
    val permissionName: String = Manifest.permission.ACCESS_LOCAL_NETWORK

    fun isPermissionRequired(): Boolean = Build.VERSION.SDK_INT >= ANDROID_17_API_LEVEL

    fun hasPermission(context: Context): Boolean {
        if (!isPermissionRequired()) return true
        return ContextCompat.checkSelfPermission(
            context,
            permissionName
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
