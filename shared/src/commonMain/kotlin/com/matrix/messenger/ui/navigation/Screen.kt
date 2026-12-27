package com.matrix.messenger.ui.navigation

sealed class Screen(val route: String) {
    /** [addAccount] = Element X «Add account»: the signed-in accounts are kept. */
    object Login : Screen("login?add={add}") {
        fun createRoute(addAccount: Boolean = false): String = "login?add=$addAccount"
    }
    object Home : Screen("home")
    object Register : Screen("register")
    object ForgotPassword : Screen("forgot_password")
    object Bridges : Screen("bridges")
    /** The bots of the account and the rules for them. */
    object Bots : Screen("bots")
    /** The examples of bots (the code of a program for the local API). */
    object BotTemplates : Screen("bots/templates")
    /** The wizard of a bridge: the registration and the command to start it. */
    object BridgeWizard : Screen("bridges/wizard/{bridgeId}") {
        fun createRoute(bridgeId: String): String = "bridges/wizard/$bridgeId"
    }
    object Chat : Screen("chat/{roomId}") {
        fun createRoute(roomId: String): String {
            return "chat/$roomId"
        }
    }
    object Call : Screen("call")
    /** The native group call of a room (MatrixRTC over LiveKit). */
    object GroupCall : Screen("group_call/{roomId}") {
        fun createRoute(roomId: String): String = "group_call/$roomId"
    }
    object CallWidget : Screen("call_widget/{roomId}") {
        fun createRoute(roomId: String): String = "call_widget/$roomId"
    }
    object Widgets : Screen("room/{roomId}/widgets") {
        fun createRoute(roomId: String): String = "room/$roomId/widgets"
    }
    object Settings : Screen("settings")
    /** The users the account does not want to hear from. */
    object BlockedUsers : Screen("settings/blocked_users")
    /** The notification settings of one account (quiet hours and the like). */
    object AccountNotifications : Screen("settings/notifications/{accountId}") {
        fun createRoute(accountId: String): String = "settings/notifications/$accountId"
    }
    /** Recovery key, verification, sessions, PIN and blocked users. */
    object SecurityPrivacy : Screen("settings/security")
    object Search : Screen("search")
    object RoomsCatalog : Screen("rooms_catalog")
    /** Every thread of the account in one list. */
    object Threads : Screen("threads")
    /** The calls of this device. */
    object CallHistory : Screen("call_history")
    /** The target of the Android share sheet: the chat the content belongs to. */
    object Share : Screen("share")
    object Thread : Screen("chat/{roomId}/thread/{rootId}") {
        fun createRoute(roomId: String, rootId: String): String {
            return "chat/$roomId/thread/$rootId"
        }
    }
    object Spaces : Screen("spaces")
    object SpaceDetail : Screen("space_detail/{spaceId}") {
        fun createRoute(spaceId: String): String = "space_detail/$spaceId"
    }
    object RoomSettings : Screen("room/{roomId}/settings") {
        fun createRoute(roomId: String): String {
            return "room/$roomId/settings"
        }
    }
    object RoomMedia : Screen("room/{roomId}/media") {
        fun createRoute(roomId: String): String {
            return "room/$roomId/media"
        }
    }
    object SpaceChildren : Screen("space/{spaceId}/{spaceName}") {
        fun createRoute(spaceId: String, spaceName: String): String {
            return "space/$spaceId/$spaceName"
        }
    }
}
