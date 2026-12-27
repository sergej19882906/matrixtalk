package com.matrix.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.rememberWindowState
import androidx.navigation.compose.rememberNavController
import com.matrix.messenger.config.FeatureFlags
import com.matrix.messenger.data.deeplink.parseDeepLink
import com.matrix.messenger.data.model.RoomNotificationLevel
import com.matrix.messenger.data.model.currentHourOfDay
import com.matrix.messenger.data.push.shouldNotify
import com.matrix.messenger.data.repository.AccountStorage
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.data.repository.SsoCallbackBus
import com.matrix.messenger.di.sharedModule
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.media.setupImageLoader
import com.matrix.messenger.ui.navigation.AppNavigation
import com.matrix.messenger.ui.navigation.Screen
import com.matrix.messenger.ui.theme.MatrixDarkGray
import com.matrix.messenger.ui.theme.MatrixMessengerTheme
import com.matrix.messenger.ui.theme.ThemeManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.koin.compose.koinInject
import org.koin.core.context.startKoin

private const val BACKGROUND_CHECK_INTERVAL_MS = 120_000L

fun main(args: Array<String>) {
    com.matrix.messenger.platform.installLognityLogging()
    installDesktopErrorLogging()
    startKoin {
        modules(sharedModule)
    }
    setupImageLoader()
    val initialDeepLink = args.firstOrNull()?.takeIf { parseDeepLink(it) != null }
    // The SSO redirect comes back as an argument when the OS launches the app for
    // matrixtalk://sso/callback (scheme registered by the installer / OS).
    args.firstOrNull()?.let { SsoCallbackBus.offer(it) }
    kotlinx.coroutines.runBlocking {
        ThemeManager.load()
        com.matrix.messenger.ui.chat.ChatDisplayManager.load()
        com.matrix.messenger.data.repository.DeviceSettings.load()
        Localization.load()
        FeatureFlags.load()
    }

    application {
    val matrixRepository: MatrixRepository = koinInject()
    var isReady by remember { mutableStateOf(false) }
    var startDestination by remember { mutableStateOf(Screen.Login.createRoute()) }
    var pendingDeepLink by remember { mutableStateOf(initialDeepLink) }
    var pendingRoomId by remember { mutableStateOf<String?>(null) }
    var lastNotifiedRoomId by remember { mutableStateOf<String?>(null) }
    // Same check Compose's Tray does, but through AWT directly: SystemTray
    // reports false in headless environments instead of throwing.
    val traySupported = java.awt.SystemTray.isSupported()
    var windowVisible by remember { mutableStateOf(true) }
    val trayState = rememberTrayState()
    val strings by Localization.strings.collectAsState()

    LaunchedEffect(Unit) {
        try {
            matrixRepository.initialize()
            // Signed in = an account with a usable session, even when its client
            // could not be restored yet (offline): the next start retries.
            if (matrixRepository.accounts.value?.activeAccount != null) {
                startDestination = Screen.Home.route
            }
        } catch (t: Throwable) {
            logDesktopError(t)
        } finally {
            isReady = true
        }
    }

    // Basic background check while the app runs: sync signed-in accounts and show
    // system notifications for new messages respecting per-account levels/mutes.
    LaunchedEffect(isReady, traySupported) {
        if (!isReady) return@LaunchedEffect
        val delivered = mutableSetOf<String>()
        while (isActive) {
            runCatching {
                val enabled = SessionStore.readNotificationsEnabled() ?: true
                if (enabled) {
                    val results = matrixRepository.syncAccountsForNotifications(null, null).getOrNull().orEmpty()
                    for (result in results) {
                        val account = result.account
                        if (account.needsAuth) continue
                        val prefs = AccountStorage.preferences(account.id)
                        val muted = prefs.readMutedRooms().toSet()
                        val levels = prefs.readRoomNotificationLevels()
                        val defaultLevel = prefs.readDefaultNotificationLevel()
                        for (event in result.notifications) {
                            // Every account has its own notification settings.
                            val notificationSettings = prefs.readNotificationSettings()
                            if (!notificationSettings.notificationsOn) continue
                            if (notificationSettings.isQuiet(currentHourOfDay())) continue
                            val level = RoomNotificationLevel.fromStored(levels[event.roomId] ?: defaultLevel)
                            if (!shouldNotify(event, account.userId, true, level, event.roomId in muted)) continue
                            val dedupKey = "${account.userId}|${event.roomId}|${event.eventId}"
                            if (!delivered.add(dedupKey)) continue
                            if (delivered.size > 512) delivered.remove(delivered.first())
                            lastNotifiedRoomId = event.roomId
                            if (traySupported) {
                                val title = event.roomName?.takeIf { it.isNotBlank() } ?: event.roomId
                                trayState.sendNotification(
                                    Notification(title, "${event.title}: ${event.body}", Notification.Type.Info)
                                )
                            }
                        }
                    }
                }
            }.onFailure { logDesktopError(it) }
            delay(BACKGROUND_CHECK_INTERVAL_MS)
        }
    }

    if (traySupported) {
        Tray(
            icon = painterResource("matrix-icon-512.png"),
            state = trayState,
            tooltip = strings.trayTooltip,
            onAction = {
                windowVisible = true
                lastNotifiedRoomId?.let { pendingRoomId = it }
            }
        ) {
            Item(strings.trayOpen, onClick = { windowVisible = true })
            Separator()
            Item(strings.trayExit, onClick = ::exitApplication)
        }
    }

    // The window must exist from the first composition: Compose Desktop's
    // `application` exits when no window is present, so gating Window creation
    // on async state silently terminated the app on launch.
    Window(
        onCloseRequest = {
            if (traySupported) windowVisible = false else exitApplication()
        },
        visible = windowVisible,
        title = "MatrixTalk",
        icon = painterResource("matrix-icon-512.png"),
        state = rememberWindowState(width = 1080.dp, height = 720.dp)
    ) {
        if (isReady) {
            MatrixMessengerTheme {
                Box(modifier = Modifier.fillMaxSize().background(MatrixDarkGray)) {
                    val navController = rememberNavController()
                    AppNavigation(
                        navController = navController,
                        startDestination = startDestination,
                        pendingRoomId = pendingRoomId,
                        onPendingRoomConsumed = { pendingRoomId = null },
                        pendingDeepLink = pendingDeepLink,
                        onPendingDeepLinkConsumed = { pendingDeepLink = null }
                    )
                }
            }
        }
    }
    }
}

private fun installDesktopErrorLogging() {
    val dir = java.io.File(
        System.getProperty("user.home") ?: return,
        ".matrixtalk/logs"
    ).apply { mkdirs() }
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            dir.resolve("error.log").appendText(
                "${java.time.LocalDateTime.now()} [${thread.name}] ${throwable.stackTraceToString()}\n\n"
            )
        }
        throwable.printStackTrace()
    }
}

private fun logDesktopError(t: Throwable) {
    runCatching {
        val dir = java.io.File(System.getProperty("user.home"), ".matrixtalk/logs").apply { mkdirs() }
        dir.resolve("error.log").appendText(
            "${java.time.LocalDateTime.now()} [init] ${t.stackTraceToString()}\n\n"
        )
    }
    t.printStackTrace()
}
