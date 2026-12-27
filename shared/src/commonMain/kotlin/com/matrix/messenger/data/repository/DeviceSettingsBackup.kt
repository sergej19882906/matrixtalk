package com.matrix.messenger.data.repository

import kotlinx.serialization.Serializable

/**
 * The settings of the device as they are exported and imported.
 *
 * The backup holds the preferences of the installation (theme, chat list, calls,
 * drafts): they belong to the device and not to the Matrix account, so they can
 * be moved to another device without an account.
 */
@Serializable
data class DeviceSettingsBackup(
    /** The format of the backup. */
    val version: Int = 1,
    /** The language of the app ("ru", "en", "be"). */
    val language: String? = null,
    /** The theme of the app. */
    val themeMode: String? = null,
    /** The palette of the app. */
    val themePalette: String? = null,
    /** The size of the text of the messages. */
    val messageFontSize: String? = null,
    /** The messages live in a bubble. */
    val messageBubbles: Boolean? = null,
    /** Public read receipts are sent. */
    val sendReadReceipts: Boolean? = null,
    /** The incoming calls are announced. */
    val callNotificationsEnabled: Boolean? = null,
    /** The unread counters are shown. */
    val showUnreadCounts: Boolean? = null,
    /** The chat list is compact. */
    val compactChatList: Boolean? = null,
    /** The muted chats are hidden. */
    val hideMutedChats: Boolean? = null,
    /** The sort mode of the chat list. */
    val chatSortMode: String? = null,
    /** The incoming calls ring. */
    val callRingtoneEnabled: Boolean? = null,
    /** The incoming calls vibrate. */
    val callVibrationEnabled: Boolean? = null,
    /** The microphone removes the background noise. */
    val noiseSuppressionEnabled: Boolean? = null,
    /** The images are compressed before they are sent. */
    val compressImages: Boolean? = null,
    /** The links are sent to the homeserver for a preview. */
    val urlPreviewsEnabled: Boolean? = null,
    /** The notifications of the app are on. */
    val notificationsEnabled: Boolean? = null,
    /** The archived rooms. */
    val archivedRooms: List<String>? = null,
    /** The pinned rooms. */
    val pinnedRooms: List<String>? = null,
    /** The unsent drafts of the composer. */
    val chatDrafts: Map<String, String>? = null,
)
