package com.matrix.messenger.ui.navigation

import androidx.savedstate.read
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matrix.messenger.data.deeplink.DeepLink
import com.matrix.messenger.data.deeplink.parseDeepLink
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.settings.AppLockManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.matrix.messenger.data.model.CallState
import com.matrix.messenger.data.model.RtcNotificationInfo
import com.matrix.messenger.ui.settings.PinLockScreen
import com.matrix.messenger.data.repository.CallRepository
import com.matrix.messenger.data.repository.DeviceSettings
import com.matrix.messenger.data.repository.GroupCallRepository
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.share.ShareInbox
import com.matrix.messenger.ui.bots.BotsScreen
import com.matrix.messenger.ui.bridges.BridgesScreen
import com.matrix.messenger.ui.call.CallScreen
import com.matrix.messenger.ui.call.GroupCallScreen
import com.matrix.messenger.ui.call.IncomingGroupCallCard
import com.matrix.messenger.ui.chat.ChatScreen
import com.matrix.messenger.ui.home.HomeScreen
import com.matrix.messenger.ui.login.LoginScreen
import com.matrix.messenger.ui.login.ForgotPasswordScreen
import com.matrix.messenger.ui.login.RegisterScreen
import org.koin.compose.koinInject

@Composable
fun AppNavigation(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
    /** Room a notification asked to open; opened as soon as the home screen exists (after the PIN gate). */
    pendingRoomId: String? = null,
    onPendingRoomConsumed: () -> Unit = {},
    /** matrix.to / matrix: link to confirm and open; consumed once parsed. */
    pendingDeepLink: String? = null,
    onPendingDeepLinkConsumed: () -> Unit = {},
) {
    val strings = rememberAppStrings()
    val callRepository: CallRepository = koinInject()
    val callState by callRepository.callState.collectAsState()
    val matrixRepository: MatrixRepository = koinInject()
    val accounts by matrixRepository.accounts.collectAsState()
    val callNotificationsEnabled by DeviceSettings.callNotifications.collectAsState()
    // The Android share sheet handed content to the app: it waits for a chat.
    val sharedPayload by ShareInbox.payload.collectAsState()

    // After a sign-out another account takes over; only the last one leads to the login screen.
    val openAfterSignOut: () -> Unit = {
        val next = accounts?.activeAccount
        navController.navigate(if (next != null) Screen.Home.route else Screen.Login.createRoute()) {
            popUpTo(0) { inclusive = true }
        }
    }
    // Nothing of the previous account's screen stack may survive a switch.
    val rebuildAfterSwitch: () -> Unit = {
        navController.navigate(Screen.Home.route) { popUpTo(0) { inclusive = true } }
    }
    val addAccount: () -> Unit = { navController.navigate(Screen.Login.createRoute(addAccount = true)) }

    val appLock = AppLockManager
    val lockState by appLock.state.collectAsState()
    val scope = rememberCoroutineScope()
    var pendingLink by remember { mutableStateOf<DeepLink?>(null) }
    var deepLinkBusy by remember { mutableStateOf(false) }
    var deepLinkError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingDeepLink) {
        val raw = pendingDeepLink ?: return@LaunchedEffect
        pendingLink = parseDeepLink(raw)
        onPendingDeepLinkConsumed()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(appLock) { appLock.start(this) }
    DisposableEffect(lifecycleOwner, appLock) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) appLock.onBackground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!lockState.initialized) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (lockState.error == null) CircularProgressIndicator()
            else Column {
                Text(lockState.error!!)
                TextButton(onClick = { scope.launch { appLock.initialize() } }, enabled = !lockState.busy) {
                    Text(strings.retry)
                }
            }
        }
        return
    }
    if (lockState.enabled && lockState.locked) {
        PinLockScreen(onUnlock = {}, appLock = appLock)
        return
    }

    // Keep signaling alive while locked, but never navigate until the PIN gate opens.
    LaunchedEffect(callState, lockState.initialized, lockState.locked, callNotificationsEnabled) {
        if (lockState.initialized && !lockState.locked && callNotificationsEnabled &&
            callState is CallState.Incoming &&
            navController.currentDestination?.route != Screen.Call.route
        ) navController.navigate(Screen.Call.route)
    }
    // A group call somebody started asks us to join; the card asks the user.
    val groupCallRepository: GroupCallRepository = koinInject()
    var incomingCall by remember { mutableStateOf<RtcNotificationInfo?>(null) }
    var incomingRoomName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        matrixRepository.rtcNotifications.collect { notification ->
            // A call we are already in needs no invitation; calls are silent when turned off.
            if (!DeviceSettings.callNotifications.value) return@collect
            if (groupCallRepository.roomId == notification.roomId) return@collect
            incomingRoomName = matrixRepository.getRoomInfo(notification.roomId)?.name
            incomingCall = notification
        }
    }
    LaunchedEffect(callNotificationsEnabled) {
        if (!callNotificationsEnabled) incomingCall = null
    }

    Box(modifier = modifier) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(
            route = Screen.Login.route,
            arguments = listOf(navArgument("add") { type = NavType.BoolType; defaultValue = false })
        ) { backStackEntry ->
            LoginScreen(
                addAccount = backStackEntry.arguments?.read { getBooleanOrNull("add") } == true,
                onCancel = { navController.popBackStack() },
                onLoginSuccess = rebuildAfterSwitch,
                onForgotPassword = { navController.navigate(Screen.ForgotPassword.route) },
                onRegister = { navController.navigate(Screen.Register.route) },
            )
        }

        composable(Screen.Register.route) {
            RegisterScreen(
                onNavigateBack = { navController.popBackStack() },
                onRegistered = rebuildAfterSwitch,
            )
        }

        composable(Screen.ForgotPassword.route) {
            ForgotPasswordScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Screen.Home.route) {
            TwoPaneHome(
                navController,
                onLogout = openAfterSignOut,
                pendingRoomId = pendingRoomId,
                onPendingRoomConsumed = onPendingRoomConsumed
            )
        }

        composable(Screen.Bridges.route) {
            BridgesScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenWizard = { bridgeId ->
                    navController.navigate(Screen.BridgeWizard.createRoute(bridgeId))
                }
            )
        }

        composable(Screen.Bots.route) {
            BotsScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenTemplates = { navController.navigate(Screen.BotTemplates.route) }
            )
        }

        composable(Screen.BotTemplates.route) {
            com.matrix.messenger.ui.bots.BotTemplatesScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.BridgeWizard.route,
            arguments = listOf(
                navArgument("bridgeId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val bridgeId = backStackEntry.arguments?.read { getStringOrNull("bridgeId") } ?: return@composable
            com.matrix.messenger.ui.bridges.BridgeWizardScreen(
                bridgeId = bridgeId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Chat.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            ChatScreen(
                roomId = roomId,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onStartCall = {
                    if (navController.currentDestination?.route != Screen.Call.route) {
                        navController.navigate(Screen.Call.route)
                    }
                },
                onOpenRoomSettings = { navController.navigate(Screen.RoomSettings.createRoute(roomId)) },
                onOpenThread = { rootId -> navController.navigate(Screen.Thread.createRoute(roomId, rootId)) },
                onStartGroupCall = { navController.navigate(Screen.CallWidget.createRoute(roomId)) },
                onStartNativeGroupCall = { navController.navigate(Screen.GroupCall.createRoute(roomId)) },
                onOpenWidgets = { navController.navigate(Screen.Widgets.createRoute(roomId)) }
            )
        }

        composable(
            route = Screen.Thread.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType },
                navArgument("rootId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            val rootId = backStackEntry.arguments?.read { getStringOrNull("rootId") } ?: return@composable
            com.matrix.messenger.ui.chat.ThreadScreen(
                roomId = roomId,
                rootId = rootId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Spaces.route) {
            com.matrix.messenger.ui.spaces.SpacesScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenSpace = { spaceId, _ ->
                    navController.navigate(Screen.SpaceDetail.createRoute(spaceId))
                }
            )
        }

        composable(
            route = Screen.SpaceDetail.route,
            arguments = listOf(
                navArgument("spaceId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val spaceId = backStackEntry.arguments?.read { getStringOrNull("spaceId") } ?: return@composable
            com.matrix.messenger.ui.spaces.SpaceDetailScreen(
                spaceId = spaceId,
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId -> navController.navigate(Screen.Chat.createRoute(roomId)) },
                onOpenNestedSpace = { nestedId, _ ->
                    navController.navigate(Screen.SpaceDetail.createRoute(nestedId))
                }
            )
        }

        composable(
            route = Screen.RoomSettings.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            com.matrix.messenger.ui.room.RoomSettingsScreen(
                roomId = roomId,
                onNavigateBack = { navController.popBackStack() },
                onLeftRoom = {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                },
                onOpenMedia = { navController.navigate(Screen.RoomMedia.createRoute(roomId)) }
            )
        }

        composable(
            route = Screen.RoomMedia.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            com.matrix.messenger.ui.room.RoomMediaScreen(
                roomId = roomId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Widgets.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            com.matrix.messenger.ui.widgets.WidgetScreen(
                roomId = roomId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.CallWidget.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            var homeServer by remember(roomId) { mutableStateOf<String?>(null) }
            var sessionLoaded by remember(roomId) { mutableStateOf(false) }
            var sessionError by remember(roomId) { mutableStateOf<String?>(null) }
            LaunchedEffect(roomId) {
                try { homeServer = matrixRepository.activeHomeServer() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { sessionError = strings.callWidgetSessionError }
                finally { sessionLoaded = true }
            }
            if (!sessionLoaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@composable
            }
            if (homeServer == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column {
                        Text(sessionError ?: strings.callWidgetLoginRequired)
                        TextButton(onClick = { navController.popBackStack() }) { Text(strings.back) }
                    }
                }
                return@composable
            }
            val url = com.matrix.messenger.ui.call.elementCallUrl(roomId, homeServer.orEmpty())
            com.matrix.messenger.ui.call.ElementCallScreen(
                url = url,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Call.route) {
            CallScreen(
                onCallEnded = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.GroupCall.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.read { getStringOrNull("roomId") } ?: return@composable
            GroupCallScreen(
                roomId = roomId,
                onCallEnded = { navController.popBackStack() },
            )
        }

        composable(Screen.Settings.route) {
            com.matrix.messenger.ui.settings.SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenSecurityPrivacy = { navController.navigate(Screen.SecurityPrivacy.route) },
                onOpenAccountNotifications = { accountId ->
                    navController.navigate(Screen.AccountNotifications.createRoute(accountId))
                },
                onLogout = openAfterSignOut
            )
        }

        composable(Screen.SecurityPrivacy.route) {
            com.matrix.messenger.ui.settings.SecurityPrivacyScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenBlockedUsers = { navController.navigate(Screen.BlockedUsers.route) }
            )
        }

        composable(Screen.BlockedUsers.route) {
            com.matrix.messenger.ui.settings.BlockedUsersScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.AccountNotifications.route,
            arguments = listOf(
                navArgument("accountId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.read { getStringOrNull("accountId") } ?: return@composable
            com.matrix.messenger.ui.settings.AccountNotificationsScreen(
                accountId = accountId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Search.route) {
            com.matrix.messenger.ui.search.SearchScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId))
                }
            )
        }

        composable(Screen.RoomsCatalog.route) {
            com.matrix.messenger.ui.rooms.RoomsCatalogScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId))
                }
            )
        }

        composable(Screen.Threads.route) {
            com.matrix.messenger.ui.chat.ThreadsScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenThread = { roomId, rootId ->
                    navController.navigate(Screen.Thread.createRoute(roomId, rootId))
                }
            )
        }

        composable(Screen.CallHistory.route) {
            com.matrix.messenger.ui.call.CallHistoryScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId))
                }
            )
        }

        composable(Screen.Share.route) {
            com.matrix.messenger.ui.share.ShareTargetScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId)) {
                        popUpTo(Screen.Share.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.SpaceChildren.route,
            arguments = listOf(
                navArgument("spaceId") { type = NavType.StringType },
                navArgument("spaceName") { type = NavType.StringType }
            )
        ) { entry ->
            val spaceId = entry.arguments?.read { getStringOrNull("spaceId") } ?: return@composable
            val spaceName = entry.arguments?.read { getStringOrNull("spaceName") } ?: ""
            com.matrix.messenger.ui.rooms.SpaceChildrenScreen(
                spaceId = spaceId,
                spaceName = spaceName,
                onNavigateBack = { navController.popBackStack() },
                onOpenRoom = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId))
                }
            )
        }
    }

    if (callNotificationsEnabled) {
        incomingCall?.let { notification ->
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                IncomingGroupCallCard(
                    notification = notification,
                    roomName = incomingRoomName,
                    onAccept = {
                        incomingCall = null
                        navController.navigate(Screen.GroupCall.createRoute(notification.roomId))
                    },
                    onDecline = {
                        incomingCall = null
                        scope.launch {
                            runCatching {
                                matrixRepository.declineRtcCall(notification.roomId, notification.eventId)
                            }
                        }
                    },
                )
            }
        }
    }
    }

    // The share sheet of another app: the content waits for the chat it belongs to.
    LaunchedEffect(sharedPayload, lockState.initialized, lockState.locked) {
        if (sharedPayload == null) return@LaunchedEffect
        if (!lockState.initialized || lockState.locked) return@LaunchedEffect
        if (navController.currentDestination?.route == Screen.Share.route) return@LaunchedEffect
        navController.navigate(Screen.Share.route)
    }

    // A notification tapped while another screen is open (the home screen handles its own
    // case above) pushes the chat; the PIN gate and the nav graph are ready by now.
    LaunchedEffect(pendingRoomId, lockState.initialized, lockState.locked) {        val roomId = pendingRoomId ?: return@LaunchedEffect
        if (!lockState.initialized || lockState.locked) return@LaunchedEffect
        if (navController.currentDestination?.route == Screen.Home.route) return@LaunchedEffect
        onPendingRoomConsumed()
        navController.navigate(Screen.Chat.createRoute(roomId))
    }

    // A matrix.to / matrix: link always asks for confirmation before joining a room.
    val link = pendingLink
    if (link != null && accounts?.activeAccount != null && lockState.initialized && !lockState.locked) {
        val isUser = link is DeepLink.User
        AlertDialog(
            onDismissRequest = { if (!deepLinkBusy) pendingLink = null },
            title = { Text(if (isUser) strings.deepLinkOpenTitle else strings.deepLinkJoinTitle) },
            text = {
                Text(
                    when (link) {
                        is DeepLink.Room -> strings.deepLinkJoinMessage(link.target)
                        is DeepLink.User -> strings.deepLinkUserMessage(link.userId)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deepLinkBusy,
                    onClick = {
                        deepLinkBusy = true
                        scope.launch {
                            try {
                                val roomId = when (link) {
                                    is DeepLink.Room -> matrixRepository.joinRoom(link.target)
                                    is DeepLink.User -> {
                                        val existing = matrixRepository.getRoomsFlow().first()
                                            .firstOrNull { room ->
                                                room.isDirect &&
                                                    matrixRepository.resolveDirectChatPeerId(room.roomId) == link.userId
                                            }
                                        existing?.roomId ?: matrixRepository.createRoom(
                                            name = null,
                                            topic = null,
                                            isDirect = true,
                                            userIds = listOf(link.userId),
                                            isEncrypted = true
                                        )
                                    }
                                }
                                pendingLink = null
                                navController.navigate(Screen.Chat.createRoute(roomId))
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                pendingLink = null
                                deepLinkError = strings.deepLinkError
                            } finally {
                                deepLinkBusy = false
                            }
                        }
                    }
                ) { Text(if (isUser) strings.deepLinkOpen else strings.deepLinkJoin) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLink = null }, enabled = !deepLinkBusy) {
                    Text(strings.cancel)
                }
            }
        )
    }
    deepLinkError?.let { error ->
        AlertDialog(
            onDismissRequest = { deepLinkError = null },
            title = { Text(strings.deepLinkOpenTitle) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { deepLinkError = null }) { Text(strings.close) }
            }
        )
    }
}

/**
 * Element-style adaptive layout: on wide windows the chat list stays on the left
 * and the selected room opens on the right; narrow windows keep single-pane
 * push navigation. The same ChatScreen instance is reused in the right pane —
 * ChatScreen switches rooms itself via setRoomId.
 */
@Composable
private fun TwoPaneHome(
    navController: NavHostController,
    onLogout: () -> Unit,
    pendingRoomId: String? = null,
    onPendingRoomConsumed: () -> Unit = {},
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= TwoPaneMinWidth
        var selectedRoomId by androidx.compose.runtime.saveable.rememberSaveable {
            mutableStateOf<String?>(null)
        }

        // A notification tap is kept until this screen exists: the PIN gate and the
        // account switch may have delayed it. Wide layout selects the right pane,
        // narrow layout pushes the chat.
        LaunchedEffect(pendingRoomId, wide) {
            val roomId = pendingRoomId ?: return@LaunchedEffect
            onPendingRoomConsumed()
            if (wide) selectedRoomId = roomId else navController.navigate(Screen.Chat.createRoute(roomId))
        }

        if (!wide) {
            HomeScreen(
                onRoomClick = { roomId ->
                    navController.navigate(Screen.Chat.createRoute(roomId))
                },
                onLogout = onLogout,
                onAddAccount = { navController.navigate(Screen.Login.createRoute(addAccount = true)) },
                onAccountSwitched = {
                    navController.navigate(Screen.Home.route) { popUpTo(0) { inclusive = true } }
                },
                onOpenSpaces = { navController.navigate(Screen.Spaces.route) },
                onBridges = { navController.navigate(Screen.Bridges.route) },
                onBots = { navController.navigate(Screen.Bots.route) },
                onSettings = { navController.navigate(Screen.Settings.route) },
                onSearch = { navController.navigate(Screen.Search.route) },
                onRoomsCatalog = { navController.navigate(Screen.RoomsCatalog.route) },
                onOpenThreads = { navController.navigate(Screen.Threads.route) },
                onOpenCallHistory = { navController.navigate(Screen.CallHistory.route) },
                onOpenAccountNotifications = { accountId ->
                    navController.navigate(Screen.AccountNotifications.createRoute(accountId))
                },
                onOpenSpace = { spaceId ->
                    navController.navigate(Screen.SpaceChildren.createRoute(spaceId, ""))
                },
                selectedRoomId = null
            )
            return@BoxWithConstraints
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // Draggable split: the saved width is clamped on every relayout so
            // resizing the window can never squeeze either pane away.
            var savedListWidth by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(TwoPaneListWidth.value)
            }
            val minListWidth = 280.dp
            val minChatWidth = 360.dp
            val maxListWidth = (this@BoxWithConstraints.maxWidth - minChatWidth).coerceAtLeast(minListWidth)
            val listWidth = savedListWidth.dp.coerceIn(minListWidth, maxListWidth)
            Box(modifier = Modifier.width(listWidth)) {
                HomeScreen(
                    onRoomClick = { roomId -> selectedRoomId = roomId },
                    onLogout = onLogout,
                    onAddAccount = { navController.navigate(Screen.Login.createRoute(addAccount = true)) },
                    onAccountSwitched = {
                        navController.navigate(Screen.Home.route) { popUpTo(0) { inclusive = true } }
                    },
                    onOpenSpaces = { navController.navigate(Screen.Spaces.route) },
                    onBridges = { navController.navigate(Screen.Bridges.route) },
                onBots = { navController.navigate(Screen.Bots.route) },
                    onSettings = { navController.navigate(Screen.Settings.route) },
                    onSearch = { navController.navigate(Screen.Search.route) },
                    onRoomsCatalog = { navController.navigate(Screen.RoomsCatalog.route) },
                    onOpenThreads = { navController.navigate(Screen.Threads.route) },
                    onOpenCallHistory = { navController.navigate(Screen.CallHistory.route) },
                    onOpenAccountNotifications = { accountId ->
                        navController.navigate(Screen.AccountNotifications.createRoute(accountId))
                    },
                    onOpenSpace = { spaceId ->
                        navController.navigate(Screen.SpaceChildren.createRoute(spaceId, ""))
                    },
                    selectedRoomId = selectedRoomId
                )
            }
            TwoPaneDragHandle(
                onDrag = { delta ->
                    savedListWidth = (savedListWidth + delta).coerceIn(minListWidth.value, maxListWidth.value)
                }
            )
            Box(modifier = Modifier.weight(1f)) {
                val roomId = selectedRoomId
                if (roomId == null) {
                    TwoPanePlaceholder()
                } else {
                    key(roomId) {
                        ChatScreen(
                            roomId = roomId,
                            onNavigateBack = { selectedRoomId = null },
                            onStartCall = {
                                if (navController.currentDestination?.route != Screen.Call.route) {
                                    navController.navigate(Screen.Call.route)
                                }
                            },
                            onOpenRoomSettings = { navController.navigate(Screen.RoomSettings.createRoute(roomId)) },
                            onOpenThread = { rootId -> navController.navigate(Screen.Thread.createRoute(roomId, rootId)) },
                            onStartGroupCall = { navController.navigate(Screen.CallWidget.createRoute(roomId)) },
                            onStartNativeGroupCall = { navController.navigate(Screen.GroupCall.createRoute(roomId)) },
                            onOpenWidgets = { navController.navigate(Screen.Widgets.createRoute(roomId)) }
                        )
                    }
                }
            }
        }
    }
}

/** Draggable split divider: drag left/right to resize the chat-list pane. */
@Composable
private fun TwoPaneDragHandle(onDrag: (Float) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(8.dp)
            .fillMaxHeight()
            .background(if (dragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
}

@Composable
private fun TwoPanePlaceholder() {
    val strings = rememberAppStrings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                strings.selectChatPlaceholder,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val TwoPaneMinWidth = 900.dp
private val TwoPaneListWidth = 360.dp
