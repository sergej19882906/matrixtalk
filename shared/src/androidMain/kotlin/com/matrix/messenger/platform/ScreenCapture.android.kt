package com.matrix.messenger.platform

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * The consent of the last MediaProjection dialog. The capturer consumes it once:
 * Android grants a single capture session per consent, so a stale intent must
 * never be reused.
 */
object ScreenCapturePermission {
    private var data: Intent? = null

    fun store(resultCode: Int, data: Intent) {
        if (resultCode == Activity.RESULT_OK) this.data = data
    }

    /** Takes the pending consent, if any. */
    fun consume(): Intent? = data.also { data = null }

    fun clear() {
        data = null
    }

    fun isPending(): Boolean = data != null
}

actual fun screenSharingSupported(): Boolean = true

@Composable
actual fun rememberScreenSharePermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCapturePermission.store(result.resultCode, data)
            onResult(true)
        } else {
            ScreenCapturePermission.clear()
            onResult(false)
        }
    }
    return {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            onResult(false)
        } else {
            launcher.launch(manager.createScreenCaptureIntent())
        }
    }
}
