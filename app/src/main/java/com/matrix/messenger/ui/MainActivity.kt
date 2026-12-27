package com.matrix.messenger.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.matrix.messenger.config.FeatureFlags
import com.matrix.messenger.data.repository.CallRepository
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SsoCallbackBus
import com.matrix.messenger.data.share.ShareInbox
import com.matrix.messenger.data.share.SharedFile
import com.matrix.messenger.data.share.SharedPayload
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.receiver.NotificationChannels
import com.matrix.messenger.receiver.OemBatteryHelper
import com.matrix.messenger.service.EXTRA_ACCOUNT_USER_ID
import com.matrix.messenger.service.MessageNotificationWorker
import com.matrix.messenger.service.cancelRoomNotification
import com.matrix.messenger.ui.navigation.AppNavigation
import com.matrix.messenger.ui.navigation.Screen
import com.matrix.messenger.ui.theme.MatrixMessengerTheme
import com.matrix.messenger.ui.theme.ThemeManager
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    private val matrixRepository: MatrixRepository by inject()
    private val callRepository: CallRepository by inject()

    private var isReady by mutableStateOf(false)
    private var isAuthenticated by mutableStateOf(false)

    /** Room a notification asked to open; handed to navigation once the home screen exists. */
    private var pendingRoom by mutableStateOf<String?>(null)

    /** matrix.to / matrix: link that launched or resumed the activity. */
    private var pendingDeepLink by mutableStateOf<String?>(null)

    /** Extras written by MessageNotificationWorker; the room may belong to a non-active account. */
    private class NotificationTarget(
        val accountId: String?,
        val accountUserId: String?,
        val roomId: String,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.dataString?.let { uri ->
            if (uri.startsWith("matrixtalk://sso")) SsoCallbackBus.offer(uri) else pendingDeepLink = uri
        }
        // The share sheet of another app: the content waits for a chat.
        handleShareIntent(intent)

        lifecycleScope.launch {
            ThemeManager.load()
            com.matrix.messenger.ui.chat.ChatDisplayManager.load()
            com.matrix.messenger.data.repository.DeviceSettings.load()
            Localization.load()
            FeatureFlags.load()
            launch {
                // Channel names follow the selected language; existing channels are updated.
                Localization.language.collect { NotificationChannels.createAll(this@MainActivity) }
            }
            try {
                matrixRepository.initialize()
                notificationTarget(intent)?.let { openNotification(it) }
                // Signed in = the account registry has a usable account, even when its
                // client could not be restored yet (offline): the next start retries.
                isAuthenticated = matrixRepository.accounts.value?.activeAccount != null
                isReady = true
                if (isAuthenticated) {
                    // System Telecom UI for calls (incoming-call screen, answer/reject)
                    com.matrix.messenger.telecom.CallTelecomIntegration.install(
                        this@MainActivity, callRepository, lifecycleScope
                    )
                    requestBatteryBypassIfNeeded()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize", e)
                isReady = true
            }
        }

        setContent {
            MatrixMessengerTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .windowInsetsPadding(WindowInsets.displayCutout),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    if (isReady) {
                        AppNavigation(
                            navController = navController,
                            startDestination = if (isAuthenticated) {
                                Screen.Home.route
                            } else {
                                Screen.Login.createRoute()
                            },
                            pendingRoomId = pendingRoom,
                            onPendingRoomConsumed = { pendingRoom = null },
                            pendingDeepLink = pendingDeepLink,
                            onPendingDeepLinkConsumed = { pendingDeepLink = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask: a notification tap or deep link while the app runs arrives here.
        setIntent(intent)
        intent.dataString?.let { uri ->
            if (uri.startsWith("matrixtalk://sso")) SsoCallbackBus.offer(uri) else pendingDeepLink = uri
        }
        handleShareIntent(intent)
        val target = notificationTarget(intent) ?: return
        lifecycleScope.launch { openNotification(target) }
    }

    /**
     * The Android share sheet (ACTION_SEND / ACTION_SEND_MULTIPLE): the text and
     * the files of another app are copied into the app and wait for a chat.
     */
    private fun handleShareIntent(intent: Intent?) {
        val source = intent ?: return
        val action = source.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        val text = source.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val uris = mutableListOf<Uri>()
        if (action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val stream = source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            stream?.let { uris.add(it) }
        } else {
            @Suppress("DEPRECATION")
            val streams = source.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            streams?.let { uris.addAll(it) }
        }
        val files = uris.mapNotNull { copySharedFile(it) }
        if (text.isBlank() && files.isEmpty()) return
        ShareInbox.offer(SharedPayload(text = text, files = files))
    }

    /** Copies a shared file into the cache of the app (the share uri is temporary). */
    private fun copySharedFile(uri: Uri): SharedFile? {
        return try {
            val name = sharedFileName(uri) ?: "shared-" + System.currentTimeMillis()
            val mimeType = contentResolver.getType(uri) ?: guessMimeType(name)
            val dir = java.io.File(cacheDir, "shared").apply { mkdirs() }
            val target = java.io.File(dir, System.currentTimeMillis().toString() + "-" + name)
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            SharedFile(path = target.absolutePath, name = name, mimeType = mimeType)
        } catch (e: Exception) {
            Log.w(TAG, "Shared file could not be copied", e)
            null
        }
    }

    /** The name of the shared file (as the sending app knows it). */
    private fun sharedFileName(uri: Uri): String? {
        var name: String? = null
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index)
            }
        }
        return name?.takeIf { it.isNotBlank() }
    }

    /** Mime type by the extension of the file name. */
    private fun guessMimeType(name: String): String =
        when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }

    private fun notificationTarget(intent: Intent?): NotificationTarget? {
        val roomId = intent?.getStringExtra(MessageNotificationWorker.KEY_ROOM) ?: return null
        // Notifications of versions before multi-account carry no account.
        return NotificationTarget(
            accountId = intent.getStringExtra(MessageNotificationWorker.KEY_ACCOUNT),
            accountUserId = intent.getStringExtra(EXTRA_ACCOUNT_USER_ID),
            roomId = roomId
        )
    }

    /** Activates the account the notification belongs to before its room is opened. */
    private suspend fun openNotification(target: NotificationTarget) {
        val snapshot = matrixRepository.accounts.value
        val account = target.accountId?.let { snapshot?.account(it) }
        if (account != null && !account.needsAuth && account.id != snapshot?.activeAccountId) {
            runCatching { matrixRepository.switchAccount(account.id) }
                .onFailure { Log.w(TAG, "Notification account could not be activated", it) }
        }
        cancelRoomNotification(
            this,
            target.accountUserId ?: account?.userId,
            target.roomId
        )
        pendingRoom = target.roomId
    }

    private fun requestBatteryBypassIfNeeded() {
        try {
            window.decorView.post {
                OemBatteryHelper.requestBatteryOptimizationBypass(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Battery bypass request failed", e)
        }
    }
}
