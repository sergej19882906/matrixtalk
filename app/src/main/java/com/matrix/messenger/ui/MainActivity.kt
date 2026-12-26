package com.matrix.messenger.ui

import android.content.Intent
import android.os.Bundle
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
        val target = notificationTarget(intent) ?: return
        lifecycleScope.launch { openNotification(target) }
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
