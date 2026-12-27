package com.matrix.messenger.ui.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.RoomMemberInfo
import com.matrix.messenger.data.model.RoomNotificationLevel
import com.matrix.messenger.data.model.RoomSettingsInfo
import com.matrix.messenger.data.model.withBotRules
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Element X style room settings: name / topic / avatar editing, notification
 * levels, member list with power levels and moderation actions (kick / ban /
 * unban / power level change / invite).
 */
class RoomSettingsViewModel(
    private val matrixRepository: MatrixRepository,
    private val roomId: String
) : ViewModel() {

    val settings: StateFlow<RoomSettingsInfo?> =
        matrixRepository.getRoomSettingsFlow(roomId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val members: StateFlow<List<RoomMemberInfo>> =
        combine(
            matrixRepository.getRoomMembersFlow(roomId),
            matrixRepository.botRules,
        ) { members, rules -> members.map { it.withBotRules(rules) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The commands the bot of the bridge of this room understands. */
    val bridgeCommands: StateFlow<List<String>> = combine(
        settings,
        matrixRepository.botRules,
    ) { info, rules ->
        val bot = info?.bridgeBot ?: return@combine emptyList()
        rules.byUser[bot]?.commands ?: rules.ruleFor(bot, null).commands
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Sends a command to the bot of the bridge of this room. */
    fun sendBridgeCommand(command: String) {
        launchAction(currentStrings.failedToSendBridgeCommand) {
            matrixRepository.sendTextMessage(roomId, command)
            _message.value = currentStrings.bridgeRoomSent
        }
    }

    private val _notificationLevel =
        MutableStateFlow(RoomNotificationLevel.ALL_MESSAGES)
    val notificationLevel: StateFlow<RoomNotificationLevel> = _notificationLevel.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // The link of the room is declared before the init block: the coroutine of
    // the init block runs right away (the dispatcher of the view model scope is
    // immediate), and it would find a not yet initialized field.
    private val _shareLink = MutableStateFlow<String?>(null)
    val shareLink: StateFlow<String?> = _shareLink.asStateFlow()

    init {
        viewModelScope.launch {
            _notificationLevel.value = runCatching {
                matrixRepository.getRoomNotificationLevel(roomId)
            }.getOrDefault(RoomNotificationLevel.ALL_MESSAGES)
        }
        viewModelScope.launch {
            _shareLink.value = runCatching { matrixRepository.getRoomShareLink(roomId) }.getOrNull()
        }
    }

    /** Server-side ignored senders (account data "m.ignored_user_list"). */
    val ignoredUsers: StateFlow<Set<String>> =
        matrixRepository.getIgnoredUsersFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun ignoreUser(userId: String) {
        launchAction(currentStrings.failedToIgnoreUser) {
            matrixRepository.ignoreUser(userId)
            _message.value = currentStrings.userIgnored
        }
    }

    fun unignoreUser(userId: String) {
        launchAction(currentStrings.failedToUnignoreUser) {
            matrixRepository.unignoreUser(userId)
            _message.value = currentStrings.userUnignored
        }
    }

    fun reportUser(userId: String, reason: String?) {
        launchAction(currentStrings.failedToSendReport) {
            matrixRepository.reportUser(userId, reason?.trim()?.takeIf { it.isNotBlank() })
            _message.value = currentStrings.reportSent
        }
    }

    fun endPoll(pollEventId: String) {
        launchAction(currentStrings.failedToEndPoll) {
            matrixRepository.sendPollEnd(roomId, pollEventId)
            _message.value = currentStrings.pollEnded
        }
    }

    fun showCopied() {
        _message.value = currentStrings.linkCopied
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun saveName(name: String) {
        if (name.isBlank()) return
        launchAction(currentStrings.failedToRenameRoom) {
            matrixRepository.setRoomName(roomId, name.trim())
            _message.value = currentStrings.roomNameSaved
        }
    }

    fun saveTopic(topic: String) {
        launchAction(currentStrings.failedToSaveTopic) {
            matrixRepository.setRoomTopic(roomId, topic.trim())
            _message.value = currentStrings.topicSaved
        }
    }

    fun uploadAvatar(filePath: String, mimeType: String) {
        launchAction(currentStrings.failedToUploadAvatar) {
            matrixRepository.setRoomAvatar(roomId, filePath)
            _message.value = currentStrings.avatarUpdated
        }
    }

    fun setNotificationLevel(level: RoomNotificationLevel) {
        _notificationLevel.value = level
        launchAction(currentStrings.failedToChangeNotifications) {
            matrixRepository.setRoomNotificationLevel(roomId, level)
        }
    }

    /**
     * Sets the message timer of the room (m.room.retention).
     * A null [maxLifetimeMs] removes the timer.
     */
    fun setRetention(maxLifetimeMs: Long?) {
        launchAction(currentStrings.failedToSetRetention) {
            matrixRepository.setRoomRetention(roomId, maxLifetimeMs)
            _message.value = currentStrings.retentionSaved
        }
    }

    /** Enables the encryption of the room (m.room.encryption). */
    fun enableEncryption() {
        launchAction(currentStrings.failedToEnableEncryption) {
            matrixRepository.enableRoomEncryption(roomId)
            _message.value = currentStrings.encryptionEnabled
        }
    }

    fun inviteUser(userId: String) {
        launchAction(currentStrings.failedToInviteUser) {
            matrixRepository.inviteUserToRoom(roomId, userId)
            _message.value = currentStrings.invitationSent
        }
    }

    fun kickUser(userId: String) {
        launchAction(currentStrings.failedToKickMember) {
            matrixRepository.kickUser(roomId, userId)
            _message.value = currentStrings.memberKicked
        }
    }

    fun banUser(userId: String) {
        launchAction(currentStrings.failedToBanMember) {
            matrixRepository.banUser(roomId, userId)
            _message.value = currentStrings.memberBanned
        }
    }

    fun unbanUser(userId: String) {
        launchAction(currentStrings.failedToUnbanMember) {
            matrixRepository.unbanUser(roomId, userId)
            _message.value = currentStrings.memberUnbanned
        }
    }

    fun setUserPowerLevel(userId: String, level: Long) {
        launchAction(currentStrings.failedToChangePermissions) {
            matrixRepository.setUserPowerLevel(roomId, userId, level)
            _message.value = currentStrings.permissionsUpdated
        }
    }

    fun leaveRoom(onLeft: () -> Unit) {
        launchAction(currentStrings.failedToLeaveRoom) {
            matrixRepository.leaveRoom(roomId)
            onLeft()
        }
    }

    /** Dumps the full available room history to a file via the platform save dialog. */
    fun exportHistory(html: Boolean) {
        launchAction(currentStrings.failedToExportChat) {
            val bytes = matrixRepository.exportRoomHistory(roomId, html)
            check(
                com.matrix.messenger.platform.exportFile(
                    fileName = "matrixtalk-export-" +
                        roomId.removePrefix("!").substringBefore(":") +
                        if (html) ".html" else ".json",
                    bytes = bytes
                )
            ) { currentStrings.failedToExportChat }
            _message.value = currentStrings.exportReady
        }
    }

    private fun launchAction(errorText: String, block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { block() }.onFailure { _message.value = currentStrings.withDetail(errorText, it.message) }
            _busy.value = false
        }
    }
}
