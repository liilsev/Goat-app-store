package com.example.installer

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import com.example.model.PermissionHealth
import com.example.notifications.UpdateNotifier

class GoatDeviceAdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun isDeviceOwner(context: Context): Boolean {
            return try {
                val dpm = context.getSystemService(DevicePolicyManager::class.java)
                dpm?.isDeviceOwnerApp(context.packageName) == true
            } catch (_: Exception) {
                false
            }
        }

        fun provisionCommand(context: Context): String {
            return "adb shell dpm set-device-owner ${context.packageName}/${GoatDeviceAdminReceiver::class.java.name}"
        }

        fun inspectPermissions(context: Context): PermissionHealth {
            val canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
            return PermissionHealth(
                notificationsGranted = UpdateNotifier.hasNotificationPermission(context),
                canRequestInstalls = canInstall,
                deviceOwnerEnabled = isDeviceOwner(context),
                supportsSilentUpdateApi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            )
        }
    }
}
