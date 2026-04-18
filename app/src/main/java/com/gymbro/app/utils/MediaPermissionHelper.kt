package com.gymbro.app.utils

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts

object MediaPermissionHelper {
    /**
     * Registers the permission launcher. This MUST be called during activity initialization.
     */
    fun registerLauncher(activity: ComponentActivity): ActivityResultLauncher<Array<String>> {
        return activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val denied = permissions.entries.any { !it.value }
            if (denied) {
                Toast.makeText(
                    activity,
                    "Gallery access needed for body photo analysis.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun requestMediaPermissions(launcher: ActivityResultLauncher<Array<String>>) {
        val permissions = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        launcher.launch(permissions.toTypedArray())
    }
}
