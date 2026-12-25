package com.matrix.messenger.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.matrix.messenger.data.repository.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** UI languages shipped with the app. Add a new entry + [AppStrings] implementation to extend. */
enum class AppLanguage(val code: String) {
    RU("ru"),
    EN("en"),
    BY("be");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: RU
    }
}

/** All localizable UI labels. Kept as an interface so every language is checked by the compiler. */
interface AppStrings {
    val languageName: String
    val back: String
    val cancel: String
    val save: String
    val delete: String
    val close: String
    val retry: String
    val open: String
    val send: String
    val create: String
    val invite: String
    val accept: String
    val decline: String
    val remove: String
    val search: String

    // Login
    val loginSubtitleAdd: String
    val loginSubtitle: String
    val serverLabel: String
    val serverPlaceholder: String
    val usernameLabel: String
    val usernameLabelToken: String
    val usernamePlaceholder: String
    val passwordLabel: String
    val accessTokenLabel: String
    val loginMethodPassword: String
    val loginMethodToken: String
    val createAccountViaElement: String
    val createAccountOnMatrixOrg: String
    val actionAddAccount: String
    val actionLogin: String

    // Home
    val chats: String
    val contacts: String
    val searchMessages: String
    val searchChats: String
    val searchContactsPlaceholder: String
    val newChat: String
    val settings: String
    val addAccount: String
    val createChat: String
    val spaces: String
    val roomCatalog: String
    val bridges: String
    val logout: String
    val filterAll: String
    val filterDirect: String
    val filterGroups: String
    val filterFavorites: String
    val filterUnread: String
    val noChats: String
    val noChatsInCategory: String
    val chatsNotFound: String
    val enterAtLeast2Chars: String
    val contactsNotFound: String
    val contactSearchFailed: String
    val profile: String
    val displayName: String
    val uploadAvatar: String
    val leaveChatTitle: String
    val leaveAndDelete: String
    val deleteAccountTitle: String
    val createChatTitle: String
    val chatNameOptional: String
    val participants: String
    val participantsPlaceholder: String
    val enableE2ee: String
    val needParticipant: String
    val accountSessionExpired: String
    val deleteAccountDescription: String
    val titleUntitled: String
    val noMessagesYet: String
    val unknownSender: String
    val notificationsMuted: String
    val chatActions: String
    val addToFavorites: String
    val removeFromFavorites: String
    val markAsRead: String
    val markAsUnread: String
    val leaveAndDeleteChat: String
    val deleteAccount: String
    val searchMessagesAction: String
    val contactsTab: String
    fun bridgeLabel(bridge: String): String
    fun invitesCount(count: Int): String
    fun leaveChatBody(roomName: String): String
    fun deleteAccountBody(userId: String): String

    // Settings
    val settingsTitle: String
    val sectionProfile: String
    val sectionAppearance: String
    val sectionNotifications: String
    val sectionSecurity: String
    val sectionAudioVideo: String
    val sectionProxy: String
    val sectionAbout: String
    val sectionAccount: String
    val sectionLanguage: String
    val sectionExperimental: String
    val languageLabel: String
    val languageRussian: String
    val languageEnglish: String
    val languageBelarusian: String
    val displayNameLabel: String
    val statusLabel: String
    val themeModeLabel: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val paletteLabel: String
    val notificationsMessages: String
    val notificationsHintAndroid: String
    val notificationsForNewRooms: String
    val allMessages: String
    val mentionsOnly: String
    val experimentalNote: String
    val flagE2eeCalls: String
    val flagE2eeCallsDesc: String
    val flagWidgets: String
    val flagWidgetsDesc: String
    val flagSso: String
    val flagSsoDesc: String
    val changeAvatar: String
    val logoutAccount: String

    // Settings: account actions, dialogs and security rows
    val deactivateConfirmTitle: String
    val deactivateConfirmBody: String
    val deactivateEraseMessages: String
    val continueLabel: String
    val deactivatePasswordTitle: String
    val deactivatePasswordDesc: String
    val deactivatePasswordLabel: String
    val deactivateConfirmButton: String
    val changePasswordTitle: String
    val changePasswordRowTitle: String
    val changePasswordRowDesc: String
    val newPasswordLabel: String
    val currentPasswordLabel: String
    val logoutAllDevices: String
    val identifiersTitle: String
    val identifiersRowTitle: String
    val identifiersRowDesc: String
    val identifiersNotBound: String
    val identifierEmail: String
    val identifierPhone: String
    val removeIdentifier: String
    val identifiersHint: String
    val pinLock: String
    val pinEnabledState: String
    val pinDisabledState: String
    val changePinTitle: String
    val setPinTitle: String
    val currentPinLabel: String
    val pinDigitsLabel: String
    val repeatPinLabel: String
    val changePinButton: String
    val enablePinButton: String
    val disablePinButton: String
    val sessionsTitle: String
    val sessionsDesc: String
    val keyBackupEnabled: String
    val keyBackupDisabled: String
    val keyBackupNotActive: String
    fun keyBackupVersion(version: String): String
    val micLabel: String
    val cameraLabel: String
    val devicesNotFound: String
    val proxyNoneLabel: String
    val proxyTypeHttp: String
    val proxyTypeSocks: String
    val proxyHost: String
    val proxyPort: String
    val proxyLogin: String
    val proxyPassword: String
    val proxyHint: String
    val proxySaveWithoutChanges: String
    val accountModeLabel: String
    val accountModeOff: String
    val keywordsTitle: String
    val removeKeywordContentDesc: String
    val newKeywordPlaceholder: String
    val addKeyword: String
    val keywordNotifyHint: String
    val pushRulesServerTitle: String
    val pushRulesToggleHide: String
    val pushRulesToggleShow: String
    val pushRulesToggleHint: String
    val pushersHint: String
    val ruleNoNotifySuffix: String
    val defaultDeviceLabel: String
    val deviceLabel: String
    val logsPrepared: String
    val shareLogs: String
    val clientDesc: String
    val deactivateAction: String
    val deactivateDesc: String

    // Chat
    val chatTitleFallback: String
    val peerFallback: String
    val micNoAccessRecording: String
    val micNoAccessBroadcast: String
    val micNoAccessCall: String
    val locationFailed: String
    val liveLocationUnavailable: String
    val sendVideoTitle: String
    val videoRecordedHint: String
    val preview: String
    fun callStartFailed(message: String): String
    val allParticipantsVerified: String
    val someParticipantsUnverified: String
    val encryptionEnabled: String
    val typingOne: String
    val typingMany: String
    val presenceOnline: String
    val presenceJustNow: String
    fun presenceMinutesAgo(minutes: Long): String
    fun presenceHoursAgo(hours: Long): String
    val presenceOffline: String
    val audioCall: String
    val videoCall: String
    val more: String
    val attachments: String
    val pinned: String
    val hidePinned: String
    val screenShare: String
    val screenShareUnavailable: String
    val screenShareDenied: String
    val groupCallElementCall: String
    val groupCallNative: String
    val searchInChat: String
    val closeSearch: String
    val roomSettings: String
    val inviteUser: String
    val loadEarlier: String
    val newPoll: String
    val pollQuestion: String
    fun pollOption(index: Int): String
    val addOption: String
    val needQuestionAndOptions: String
    val whatToShare: String
    fun screenN(id: Long): String
    val editMessage: String
    val deleteMessageTitle: String
    val deleteMessageDesc: String
    val leaveRoomTitle: String
    val leaveRoomBody: String
    val stickerPacksNotFound: String
    val addPackEllipsis: String
    val managePacks: String
    val sendFileAsSticker: String
    val addPackTitle: String
    val addPackLabel: String
    val addAction: String
    val packsNotSubscribed: String
    val deletePack: String
    val reportMessageTitle: String
    val reportReasonLabel: String
    val forwardTo: String
    val deleteMessagesTitle: String
    fun deleteMessagesBody(count: Int): String
    val liveLocationTitle: String
    val liveLocationPrompt: String
    val duration15m: String
    val duration1h: String
    val duration8h: String
    val verifyDeviceTitle: String
    val verifyCompareEmoji: String
    fun verifyCode(code: String): String
    val verifyWaiting: String
    val verifyMatch: String
    val verifyNoMatch: String
    val verifiedTitle: String
    val verifiedDesc: String
    val done: String
    val editedShort: String
    val messageDeleted: String
    val pollUnavailable: String
    val keyVerificationRequest: String
    val deviceUnknown: String
    fun deviceLabel(id: String): String
    val elementVerificationHint: String
    val playVideo: String
    fun audioUnavailable(body: String): String
    fun threadReply(count: Int): String
    val select: String
    val forward: String
    val reply: String
    val openThread: String
    val replyInThread: String
    val pin: String
    val unpin: String
    val edit: String
    val endPoll: String
    val report: String
    val selected: String
    val notSelected: String
    val noAttachmentsInHistory: String
    fun roomCallOngoing(participants: Int): String
    val join: String
    val joinAction: String
    val unknownReason: String
    fun pinnedCount(count: Int): String
    fun selectedCount(count: Int): String
    val chatListLoading: String
    fun replyLabel(name: String): String
    fun voiceMessageDraft(seconds: Int): String
    val cancelRecording: String
    val sendVoice: String
    val emoji: String
    val messagePlaceholder: String
    val attach: String
    val file: String
    val location: String
    val liveLocation: String
    val activeBroadcasts: String
    val voiceBroadcast: String
    val video: String
    val sticker: String
    val poll: String
    val voiceMessage: String
    val newMessages: String
    val map: String
    val broadcastEnded: String
    val broadcastStopped: String
    fun broadcastRemaining(time: String): String
    val broadcastActive: String
    val stop: String
    val sendLocationTitle: String
    val gpsUnavailable: String
    fun accuracyLabel(meters: Int): String
    val latitudeLabel: String
    val longitudeLabel: String
    val whoBroadcasting: String
    val noActiveBroadcasts: String
    val broadcastActiveLower: String
    fun remainingHoursMinutes(hours: Long, minutes: Long): String
    fun remainingMinutes(minutes: Long): String
    val remainingLessMinute: String
    val botChip: String
    val pause: String
    val play: String
    fun chunkCount(count: Int): String
    val broadcastFinished: String
    fun loadingChunk(index: Int, total: Int): String
    fun chunkLabel(index: Int, total: Int): String
    val waitingAudio: String
    val noRecordings: String
    val recordingInProgress: String
    fun broadcastOngoing(countLabel: String): String

    // Navigation / deep links
    val selectChatPlaceholder: String
    val callWidgetSessionError: String
    val callWidgetLoginRequired: String
    val widgets: String
    val noWidgets: String
    val widgetsLoadFailed: String
    val deepLinkJoinTitle: String
    val deepLinkOpenTitle: String
    val deepLinkOpen: String
    val deepLinkJoin: String
    val deepLinkResolving: String
    val deepLinkError: String
    fun deepLinkJoinMessage(target: String): String
    fun deepLinkOpenMessage(target: String): String
    fun deepLinkUserMessage(userId: String): String

    // Notifications / desktop
    val channelCalls: String
    val channelCallsDesc: String
    val channelMessages: String
    val channelMessagesDesc: String
    val channelSync: String
    val channelSyncDesc: String
    val actionReply: String
    val actionMarkRead: String
    val trayOpen: String
    val trayExit: String
    val trayTooltip: String
    val desktopNotificationReplyHint: String

    // Auth: registration, password reset, SSO
    val authRegisterTitle: String
    val authRegisterSubmit: String
    val authRegisterExternal: String
    val authConfirmPasswordLabel: String
    val authPasswordsDoNotMatch: String
    val authUsernameTaken: String
    val authUsernameAvailable: String
    val authEmailLabel: String
    val authEmailOptionalLabel: String
    val authUiaTitle: String
    val authTermsTitle: String
    val authTermsAccept: String
    val authTermsContinue: String
    val authRegistrationTokenLabel: String
    val authRegistrationTokenSubmit: String
    val authEmailSentHint: String
    val authEmailConfirmDone: String
    val authEmailResend: String
    val authRecaptchaHint: String
    val authOpenInBrowser: String
    val authCheckAgain: String
    val authContinueInBrowser: String
    val authFallbackHint: String
    val authForgotPassword: String
    val authResetTitle: String
    val authResetEmailHint: String
    val authSendResetEmail: String
    val authResetEmailSent: String
    val authNewPasswordLabel: String
    val authResetSubmit: String
    val authResetSuccess: String
    val authResetEmailNotVerified: String
    val authSsoLogin: String
    val authSsoChooseProvider: String
    val authSsoUnavailable: String
    val authSsoError: String
    val authSsoWaitingBrowser: String
    val authRegisterDisabled: String
    val authBackToLogin: String
    val authStepDummyHint: String
    val authEmailRequired: String
    val loginFieldsRequired: String
    val urlPreviewsSetting: String
    val urlPreviewsSettingDesc: String
    fun authUnknownStage(stage: String): String

    // Full localization: common labels and formatting
    val errorUnknown: String
    val refresh: String
    val gotIt: String
    val copy: String
    val copied: String
    val loadingShort: String
    val settingUp: String
    val confirm: String
    val enableAction: String
    val today: String
    val yesterday: String
    fun monthName(monthNumber: Int): String
    fun weekdayName(isoDayNumber: Int): String

    // Emoji picker
    val reactionSearchPlaceholder: String
    val reactionFrequent: String
    val reactionCustomEmoji: String
    val nothingFound: String

    // Devices, verification, keys
    val devicesTitle: String
    val renameDeviceTitle: String
    val deviceNameLabel: String
    val deleteDeviceTitle: String
    fun deleteDeviceBody(deviceName: String): String
    val confirmationTitle: String
    val accountPasswordLabel: String
    val backupEnabledTitle: String
    val backupRecoveryKeyWarning: String
    val savedAction: String
    val verificationCancelledTitle: String
    val verificationCancelledFallback: String
    val thisSession: String
    val trustVerifiedCrossSigned: String
    val trustUnverifiedRecovery: String
    val trustUnknown: String
    val recoveryKeyLabel: String
    val keysExportImportTitle: String
    val keysExportImportDesc: String
    val passphraseLabel: String
    val exportAction: String
    val importAction: String
    val keyBackupSectionTitle: String
    fun keyBackupActive(version: String): String
    val keyBackupNotConfigured: String
    val thisDeviceLower: String
    val renameAction: String
    val verifyAction: String
    val inactiveMoreMonth: String
    fun activeDaysAgo(days: Int): String
    fun activeToday(time: String): String
    val sessionVerified: String
    val verificationErrorPrefix: String
    val failedToLoadDevices: String
    val tokenInvalid: String
    val failedToSetupBackup: String
    val keysExported: String
    val exportErrorPrefix: String
    fun importedSessions(count: Int): String
    val importErrorPrefix: String
    val failedToReadFile: String
    val failedToStartVerification: String
    val renameErrorPrefix: String
    val failedToDeleteDevice: String

    // Room settings
    val roomSettingsTitle: String
    val reportReasonHint: String
    val encryptionOff: String
    val membersShort: String
    val roomNameLabel: String
    val roomTopicLabel: String
    val addTopicHint: String
    val notificationAllMessages: String
    val notificationMentionsOnly: String
    val notificationMute: String
    val roomLinkLabel: String
    val copyMatrixTo: String
    val filesAndMedia: String
    val filesAndMediaDesc: String
    val mediaTab: String
    val filesTab: String
    val noAttachmentsYet: String
    val fileDownloadComingSoon: String
    val failedToLoadAttachments: String
    val failedToLoadMoreAttachments: String
    val proxySavedRestart: String
    val failedToLoadNotificationSettings: String
    val failedToLoadProxySettings: String
    val failedToLoadLinkPreviewSetting: String
    val failedToSaveAudioInput: String
    val failedToSaveCamera: String
    val failedToSaveTheme: String
    val failedToSavePalette: String
    val failedToSaveLanguage: String
    val failedToSaveFlag: String
    val failedToSaveProxy: String
    val failedToLoadPushRules: String
    val failedToChangeNotificationSettings: String
    val failedToLogoutTryAgain: String
    val failedToDeactivateTryAgain: String
    val failedToChangePasswordTryAgain: String
    val passwordChanged: String
    val failedToLoadLinkedAddresses: String
    val failedToUnlinkAddress: String
    val failedToSaveNotificationSettings: String
    val failedToSaveLinkPreviewSetting: String
    val failedToSaveName: String
    val statusUpdated: String
    val failedToSaveStatusPrefix: String
    val exportChatLabel: String
    val exportChatDesc: String
    fun participantsWithCount(count: Int): String
    val searchMembersPlaceholder: String
    val noMembersFound: String
    val leaveRoomAction: String
    val roomNameDialog: String
    val reportUserTitle: String
    val exportHistoryHint: String
    val leaveRoomConfirmText: String
    val leaveAction: String
    fun editFieldDesc(label: String): String
    fun youWithId(id: String): String
    val roleAdmin: String
    val roleModerator: String
    val roleMember: String
    fun powerLevelLabel(level: Int): String
    val unbanAction: String
    val banAction: String
    val kickAction: String
    val unignoreAction: String
    val ignoreAction: String
    val changePowerLevel: String
    val failedToIgnoreUser: String
    val userIgnored: String
    val failedToUnignoreUser: String
    val userUnignored: String
    val failedToSendReport: String
    val reportSent: String
    val failedToEndPoll: String
    val pollEnded: String
    val linkCopied: String
    val failedToRenameRoom: String
    val roomNameSaved: String
    val failedToSaveTopic: String
    val topicSaved: String
    val failedToUploadAvatar: String
    val avatarUpdated: String
    val failedToChangeNotifications: String
    val failedToInviteUser: String
    val invitationSent: String
    val failedToKickMember: String
    val memberKicked: String
    val failedToBanMember: String
    val memberBanned: String
    val failedToUnbanMember: String
    val memberUnbanned: String
    val failedToChangePermissions: String
    val permissionsUpdated: String
    val failedToLeaveRoom: String
    val failedToExportChat: String
    val exportReady: String

    // Bridges
    val bridgesTitle: String
    val bridgesRunningTitle: String
    val bridgesNoneRunning: String
    fun bridgeRunningLine(network: String, count: Int, configured: Boolean): String
    val bridgesConnectTitle: String
    val bridgesConnectDesc: String
    fun bridgeSetupTitle(name: String): String
    fun bridgeImageHint(image: String): String
    val bridgesConfigureAction: String
    fun bridgeCategory(id: String): String
    fun bridgeSummary(id: String): String
    fun bridgeSetup(id: String): String

    // Spaces and room directory
    val spaceFallback: String
    val copyLinkDesc: String
    val manageAction: String
    val retryLoad: String
    fun spaceSummary(members: Int, loadedRooms: Int): String
    fun subspacesCount(count: Int): String
    fun roomsCount(count: Int): String
    val noRoomsInSpace: String
    val addRoomAction: String
    val leaveSpaceAction: String
    val spaceLinkUnavailable: String
    val spaceLinkCopiedHint: String
    val noTopic: String
    fun roomMembersRule(members: Int, rule: String): String
    val roomTypeUnknown: String
    val joiningAction: String
    fun leaveSpaceConfirm(name: String): String
    fun leaveSpaceBody(name: String): String
    val noSuitableRooms: String
    val recommendedLabel: String
    val moveUpDesc: String
    val moveDownDesc: String
    val removeRecommendationDesc: String
    val recommendDesc: String
    val removeLinkDesc: String
    val spaceChildrenTitle: String
    val spaceNoRooms: String
    fun membersCount(count: Int): String
    val roomCatalogSearchPlaceholder: String
    val roomsNotFound: String
    val spacesEmpty: String
    val spacesEmptyHint: String
    fun spacesLoaded(count: Int): String
    val failedToLoadRooms: String
    val failedToLoadSpaces: String
    val failedToLeave: String
    val failedToLoadSpace: String
    val failedToJoin: String
    val failedToChangeOrder: String
    val failedToChangeStatus: String
    val failedToRemoveLink: String
    val failedToAddRoom: String
    val failedToLoadCatalog: String

    // Threads
    val threadTitle: String
    val threadReplyPlaceholder: String
    val originalMessage: String
    val loadingOriginalMessage: String
    val originalMessageUnavailable: String
    fun threadLoadedReplies(count: Int): String
    val deleteMessageConfirm: String
    val failedToLoadReplies: String
    val failedToLoadPinnedMessages: String
    val failedToLoadReadReceipts: String
    val failedToLoadOriginal: String
    val failedToSendReply: String
    val reactionError: String
    val failedToChangePin: String
    val editError: String
    val deleteError: String
    val voteError: String
    val failedToOpenAttachment: String
    val fileUnavailable: String
    val failedToPlayAudio: String

    // Calls
    val callIncomingVideo: String
    val callIncomingAudio: String
    val callOutgoing: String
    fun screenShareWithDuration(duration: String): String
    val callSwitchCamera: String
    val callSpeaker: String
    val callEnd: String
    val callEndDesc: String
    val groupCallConnecting: String
    val groupCallReconnecting: String
    val groupCallInterrupted: String
    val groupCallTitle: String
    val groupCallEmpty: String
    val incomingGroupCallTitle: String
    val outgoingVideoCall: String
    val outgoingVoiceCall: String
    val incomingVoiceCall: String
    val callErrorPrefix: String
    val callConnectionFailed: String
    val groupCallConnectionLost: String
    val callYou: String
    val screenCaptureNoPermission: String
    val failedToStartScreenShare: String
    val failedToInitAudio: String
    val elementCallWebClient: String
    val cameraFrontSuffix: String
    val cameraBackSuffix: String

    // Push, notifications and platform dialogs
    val pushStatusActive: String
    val pushStatusPending: String
    fun pushStatusFailed(reason: String): String
    val pushStatusDisabled: String
    val pushStatusUnavailable: String
    val keyExportChooser: String
    val voiceBroadcastChannel: String
    val voiceBroadcastOngoingTitle: String
    val voiceBroadcastOngoingText: String
    val liveLocationChannel: String
    val liveLocationOngoingText: String
    val liveLocationActiveTitle: String
    val groupCallsChannel: String
    val groupCallOngoingTitle: String
    val screenShareChannel: String
    val screenShareOngoingTitle: String
    val personalCall: String
    val filePickerTitle: String
    val fileFilterName: String
    val saveFileTitle: String

    // Polls
    val pollEndedShort: String
    fun pollVotes(voters: Int): String
    val pollResultsHidden: String
    val pollFallbackVoted: String
    val pollEndedMessage: String
    val pollFallbackEnded: String

    // Lock, search, avatars
    val lockLoading: String
    fun lockRetryIn(seconds: Long): String
    val lockCheckingPin: String
    val lockEnterPin: String
    val backspaceDesc: String
    val pinMust4Digits: String
    val enterCurrentPin: String
    val tooManyAttempts: String
    val wrongPin: String
    val lockSettingsSaveFailed: String
    val searchAllChatsPlaceholder: String
    val searching: String
    val searchFailed: String
    val downloadDesc: String
    fun avatarDesc(name: String): String

    // Event descriptions
    fun eventDisplayNameChanged(subject: String, newDisplayName: String?): String
    fun eventProfileUpdated(subject: String): String
    fun eventMemberInfoUpdated(sender: String, subject: String): String
    fun eventJoined(sender: String): String
    fun eventAdded(sender: String, subject: String): String
    fun eventInvited(sender: String, subject: String): String
    fun eventBanned(sender: String, subject: String): String
    fun eventLeft(sender: String): String
    fun eventKicked(sender: String, subject: String): String
    fun eventKnocking(subject: String): String
    fun eventMembershipChanged(sender: String, subject: String, membership: String): String
    fun eventTopicChanged(sender: String, topic: String?): String
    fun eventNameChanged(sender: String, name: String?): String
    fun eventAvatarChanged(sender: String): String

    // Chat and home operations
    val verificationError: String
    val cancelVerificationError: String
    val failedToLoadMessages: String
    val failedToLoadRoomInfo: String
    val failedToLoadRoomTrust: String
    val failedToLoadTyping: String
    val failedToLoadTypingStatus: String
    val failedToSendTyping: String
    val specifyUserId: String
    val specifyAliasOrRoomId: String
    fun joinedTarget(target: String): String
    val leftRoom: String
    val helpCommands: String
    fun unknownCommand(command: String): String
    val fileSendError: String
    val videoSendError: String
    val stickerSendError: String
    val failedToLoadStickerPacks: String
    val failedToLoadPacks: String
    val failedToAddPack: String
    val packAdded: String
    val failedToRemovePack: String
    val packRemoved: String
    fun deletedCount(count: Int): String
    val forwardError: String
    fun forwardedCount(count: Int): String
    val forwarded: String
    val failedToLoadChatList: String
    val failedToStartLiveLocation: String
    val liveLocationStarted: String
    val failedToStopLiveLocation: String
    val locationSendError: String
    val voiceRecordingStartFailed: String
    val recordingNotSaved: String
    val voiceSendError: String
    val failedToOpenAudio: String
    val playbackError: String
    val failedToLoadBroadcastChunk: String
    val failedToStartBroadcast: String
    val failedToStopBroadcast: String
    val failedToOpenFile: String
    val fileOpenError: String
    val leaveRoomError: String
    val inviteUserIdPrompt: String
    val failedToInvite: String
    val failedToCreatePoll: String
    val failedToVote: String
    val failedToSwitchAccount: String
    val failedToDeleteAccount: String
    val failedToAcceptInvite: String
    val failedToDeclineInvite: String
    val createChatError: String
    val joinRoomError: String
    val profileNameUpdated: String
    val profileNameUpdateError: String
    val avatarUploadError: String
    val chatRemoved: String
    val chatDeleteError: String
    val failedToChangeFavorite: String
    val authEnterToken: String
    val authTimeout: String
    val authClientComponentFailed: String
    val authLoginFailed: String

    // Repository messages
    val actionErrorPrefix: String
    fun restoreSessionFailed(detail: String): String
    val failedToRestoreSessionPrefix: String
    val sendErrorPrefix: String
    val reactionSendError: String
    val loadErrorPrefix: String
    val loginErrorTitle: String
    val loginTokenErrorTitle: String
    val loginSsoErrorTitle: String
    val syncError: String
    val syncStopped: String
    val accountNotFound: String
    val accountSessionExpiredLong: String
    val accountActiveUseLogout: String
    fun serverDidNotEndSession(code: Int): String
    fun sessionExpiredForUser(userId: String): String
    val selectedFileEmpty: String
    val invalidStickerUrl: String
    val failedToLoadSticker: String
    val myStickers: String
    val roomPack: String
    fun packName(stateKey: String): String
    val invalidRoomReference: String
    val notRoomLink: String
    val noStickerPacksInRoom: String
    val failedToDetermineHistoryStart: String
    val serverNoHistoryToken: String
    fun attachmentPrefix(body: String): String
    fun locationPrefix(body: String): String
    fun stickerPrefix(body: String): String
    val voiceMessagePrefix: String
    val pollPrefix: String
    val liveLocationPrefix: String
    fun exportHtmlTitle(roomId: String): String
    val exportHtmlHeading: String
    fun exportHtmlRoomLine(roomId: String): String
    val broadcastAlreadyRunning: String
    val attachmentFallback: String
    val crossSigningNotConfigured: String
    val verificationMethodUnavailable: String
    val encryptionKeysUnavailable: String
    val roomForEventNotFound: String
    val redactionReason: String
    val chooseImageFile: String
    val tooManyConfirmAttempts: String
    val unsupportedAuthType: String
    val notSignedIn: String
    val wrongPasswordOrServerRefusal: String
    val sessionExpiredTokenRejected: String
    val pollTooFewOptions: String
    val voiceBroadcastStarted: String
    val voiceBroadcastEnded: String
    val roomUpdatedNewVersion: String
    val encryptionEnabledInRoom: String
    val replyFallbackMessage: String
    val localAccountReadFailed: String
    val localStoreUnreadable: String
    val failedToMoveLocalAccount: String
    val invalidPassphraseOrFile: String
    val sessionExpiredFragment: String
}

object RuStrings : AppStrings {
    override val languageName = "Русский"
    override val back = "Назад"
    override val cancel = "Отмена"
    override val save = "Сохранить"
    override val delete = "Удалить"
    override val close = "Закрыть"
    override val retry = "Повторить"
    override val open = "Открыть"
    override val send = "Отправить"
    override val create = "Создать"
    override val invite = "Пригласить"
    override val accept = "Принять"
    override val decline = "Отклонить"
    override val remove = "Удалить"
    override val search = "Поиск"

    override val loginSubtitleAdd = "Войдите в другой аккаунт — текущий останется в списке"
    override val loginSubtitle = "Войдите в свой аккаунт"
    override val serverLabel = "Сервер"
    override val serverPlaceholder = "matrix.org или ваш сервер"
    override val usernameLabel = "Имя пользователя"
    override val usernameLabelToken = "Matrix user ID"
    override val usernamePlaceholder = "@username:matrix.org"
    override val passwordLabel = "Пароль"
    override val accessTokenLabel = "Access token"
    override val loginMethodPassword = "Вход по паролю"
    override val loginMethodToken = "Вход по access token"
    override val createAccountViaElement = "Нет аккаунта? Создать через Element Web"
    override val createAccountOnMatrixOrg = "Нет аккаунта? Зарегистрируйтесь на matrix.org"
    override val actionAddAccount = "Добавить аккаунт"
    override val actionLogin = "Войти"

    override val chats = "Чаты"
    override val contacts = "Контакты"
    override val searchMessages = "Поиск сообщений"
    override val searchChats = "Поиск чатов..."
    override val searchContactsPlaceholder = "Имя или Matrix ID"
    override val newChat = "Новый чат"
    override val settings = "Настройки"
    override val addAccount = "Добавить аккаунт"
    override val createChat = "Создать чат"
    override val spaces = "Пространства"
    override val roomCatalog = "Каталог комнат"
    override val bridges = "Мосты"
    override val logout = "Выйти"
    override val filterAll = "Все"
    override val filterDirect = "Личные"
    override val filterGroups = "Группы"
    override val filterFavorites = "Избранные"
    override val filterUnread = "Непрочитанные"
    override val noChats = "Нет чатов"
    override val noChatsInCategory = "В этой категории пусто"
    override val chatsNotFound = "Чаты не найдены"
    override val enterAtLeast2Chars = "Введите не менее 2 символов для поиска"
    override val contactsNotFound = "Контакты не найдены"
    override val contactSearchFailed = "Не удалось выполнить поиск"
    override val profile = "Профиль"
    override val displayName = "Display name"
    override val uploadAvatar = "Загрузить аватар"
    override val leaveChatTitle = "Удалить чат?"
    override val leaveAndDelete = "Выйти и удалить"
    override val deleteAccountTitle = "Удалить аккаунт?"
    override val createChatTitle = "Создать чат"
    override val chatNameOptional = "Название (необязательно)"
    override val participants = "Участники"
    override val participantsPlaceholder = "@user1:server, @user2:server"
    override val enableE2ee = "Включить сквозное шифрование"
    override val needParticipant = "Укажите минимум одного участника (@user:server)"
    override val accountSessionExpired = "Сессия истекла — войдите заново"
    override val deleteAccountDescription = "Удалить аккаунт"
    override val titleUntitled = "Без названия"
    override val noMessagesYet = "Нет сообщений"
    override val unknownSender = "Неизвестно"
    override val notificationsMuted = "Уведомления отключены"
    override val chatActions = "Действия с чатом"
    override val addToFavorites = "В избранное"
    override val removeFromFavorites = "Убрать из избранного"
    override val markAsRead = "Отметить прочитанной"
    override val markAsUnread = "Отметить как непрочитанную"
    override val leaveAndDeleteChat = "Выйти и удалить чат"
    override val deleteAccount = "Удалить аккаунт"
    override val searchMessagesAction = "Поиск сообщений"
    override val contactsTab = "Контакты"
    override fun bridgeLabel(bridge: String) = "Мост: $bridge"
    override fun invitesCount(count: Int) = "Приглашения: $count"
    override fun leaveChatBody(roomName: String) =
        "Вы выйдете из комнаты «$roomName». Она исчезнет из списка чатов."
    override fun deleteAccountBody(userId: String) =
        "Локальные данные аккаунта $userId — история, ключи шифрования и настройки — будут удалены с этого устройства."

    override val settingsTitle = "Настройки"
    override val sectionProfile = "Профиль"
    override val sectionAppearance = "Внешний вид"
    override val sectionNotifications = "Уведомления"
    override val sectionSecurity = "Безопасность и сессии"
    override val sectionAudioVideo = "Звук и видео"
    override val sectionProxy = "Прокси"
    override val sectionAbout = "О приложении"
    override val sectionAccount = "Аккаунт"
    override val sectionLanguage = "Язык"
    override val sectionExperimental = "Экспериментальные функции"
    override val languageLabel = "Язык интерфейса"
    override val languageRussian = "Русский"
    override val languageEnglish = "English"
    override val languageBelarusian = "Беларуская"
    override val displayNameLabel = "Отображаемое имя"
    override val statusLabel = "Статус (виден другим)"
    override val themeModeLabel = "Тема оформления"
    override val themeSystem = "Как в системе"
    override val themeLight = "Светлая"
    override val themeDark = "Тёмная"
    override val paletteLabel = "Палитра цветов (element-themes)"
    override val notificationsMessages = "Уведомления о сообщениях"
    override val notificationsHintAndroid = "Фоновая проверка новых сообщений каждые 15 минут (Android)"
    override val notificationsForNewRooms = "Для новых комнат:"
    override val allMessages = "Все"
    override val mentionsOnly = "Упоминания"
    override val experimentalNote = "Флаги риска: отключайте функции, если они нестабильны на вашем сервере."
    override val flagE2eeCalls = "E2EE-звонки"
    override val flagE2eeCallsDesc = "Личные и групповые зашифрованные звонки"
    override val flagWidgets = "Виджеты и Element Call"
    override val flagWidgetsDesc = "Веб-виджеты звонков (включая Element Call)"
    override val flagSso = "SSO / OIDC вход"
    override val flagSsoDesc = "Вход через единый провайдер (экспериментально)"
    override val changeAvatar = "Сменить аватар"
    override val logoutAccount = "Выйти из аккаунта"

    override val deactivateConfirmTitle = "Деактивировать аккаунт?"
    override val deactivateConfirmBody = "Аккаунт будет удалён навсегда. Вы потеряете доступ ко всем комнатах и не сможете войти под этим же пользователем. Это действие необратимо."
    override val deactivateEraseMessages = "Также стереть мои сообщения"
    override val continueLabel = "Продолжить"
    override val deactivatePasswordTitle = "Подтвердите паролем"
    override val deactivatePasswordDesc = "Для удаления аккаунта введите пароль."
    override val deactivatePasswordLabel = "Пароль"
    override val deactivateConfirmButton = "Деактивировать"
    override val changePasswordTitle = "Сменить пароль"
    override val changePasswordRowTitle = "Сменить пароль"
    override val changePasswordRowDesc = "Обновить пароль аккаунта"
    override val newPasswordLabel = "Новый пароль"
    override val currentPasswordLabel = "Текущий пароль"
    override val logoutAllDevices = "Выйти на всех устройствах"
    override val identifiersTitle = "Email и телефон"
    override val identifiersRowTitle = "Email и телефон"
    override val identifiersRowDesc = "Привязанные адреса аккаунта"
    override val identifiersNotBound = "Не привязано"
    override val identifierEmail = "email"
    override val identifierPhone = "телефон"
    override val removeIdentifier = "Удалить"
    override val identifiersHint = "Добавление нового email — через веб-клиент Element или приглашение администратора"
    override val pinLock = "Блокировка приложения PIN"
    override val pinEnabledState = "Включена · изменить или отключить"
    override val pinDisabledState = "Выключена · задать PIN"
    override val changePinTitle = "Изменить PIN"
    override val setPinTitle = "Задать PIN"
    override val currentPinLabel = "Текущий PIN"
    override val pinDigitsLabel = "PIN (4 цифры)"
    override val repeatPinLabel = "Повторите PIN"
    override val changePinButton = "Изменить"
    override val enablePinButton = "Включить"
    override val disablePinButton = "Отключить"
    override val sessionsTitle = "Сессии и ключи"
    override val sessionsDesc = "Верификация, выход с устройств, экспорт и импорт ключей"
    override val keyBackupEnabled = "Резервное копирование ключей включено"
    override val keyBackupDisabled = "Резервное копирование ключей не активно"
    override val keyBackupNotActive = "Включите резервное копирование в Element, чтобы переносить историю."
    override fun keyBackupVersion(version: String) = "Версия: $version. История расшифровывается автоматически."
    override val micLabel = "Микрофон"
    override val cameraLabel = "Камера"
    override val devicesNotFound = "Устройства не найдены"
    override val proxyNoneLabel = "Нет"
    override val proxyTypeHttp = "HTTP"
    override val proxyTypeSocks = "SOCKS5"
    override val proxyHost = "Хост"
    override val proxyPort = "Порт"
    override val proxyLogin = "Логин (опционально)"
    override val proxyPassword = "Пароль (опционально)"
    override val proxyHint = "Весь трафик Matrix (включая фоновую синхронизацию) пойдёт через прокси. Применяется после перезапуска приложения."
    override val proxySaveWithoutChanges = "Сохранить (без изменений)"
    override val accountModeLabel = "Режим аккаунта (сервер)"
    override val accountModeOff = "Выкл."
    override val keywordsTitle = "Ключевые слова"
    override val removeKeywordContentDesc = "Удалить ключевое слово"
    override val newKeywordPlaceholder = "Новое ключевое слово"
    override val addKeyword = "Добавить"
    override val keywordNotifyHint = "Сообщения с ключевым словом уведомляют даже в комнатах без звука."
    override val pushRulesServerTitle = "Правила уведомлений (сервер)"
    override val pushRulesToggleHide = "скрыть"
    override val pushRulesToggleShow = "показать"
    override val pushRulesToggleHint = "Правила (тумблер = включено):"
    override val pushersHint = "Пушеры (куда доставляются уведомления):"
    override val ruleNoNotifySuffix = " (без уведомления)"
    override val defaultDeviceLabel = "По умолчанию"
    override val deviceLabel = "Устройство"
    override fun deviceLabel(id: String) = "Устройство $id"
    override val logsPrepared = "Журналы подготовлены"
    override val shareLogs = "Поделиться журналами (для баг-репорта)"
    override val clientDesc = "Клиент Matrix на Kotlin Multiplatform"
    override val deactivateAction = "Деактивировать аккаунт"
    override val deactivateDesc = "Безвозвратно удаляет аккаунт на сервере."

    override val chatTitleFallback = "Чат"
    override val peerFallback = "Собеседник"
    override val micNoAccessRecording = "Нет доступа к микрофону — запись невозможна"
    override val micNoAccessBroadcast = "Нет доступа к микрофону — трансляция невозможна"
    override val micNoAccessCall = "Нет доступа к микрофону — звонок невозможен"
    override val locationFailed = "Не удалось определить местоположение"
    override val liveLocationUnavailable = "Live-геолокация недоступна на этом устройстве"
    override val sendVideoTitle = "Отправить видео?"
    override val videoRecordedHint = "Видео записано. Просмотрите его перед отправкой."
    override val preview = "Просмотреть"
    override fun callStartFailed(message: String) = "Не удалось начать звонок: $message"
    override val allParticipantsVerified = "Все участники верифицированы"
    override val someParticipantsUnverified = "Есть неверифицированные участники"
    override val encryptionEnabled = "Шифрование включено"
    override val typingOne = "печатает…"
    override val typingMany = "печатают…"
    override val presenceOnline = "в сети"
    override val presenceJustNow = "был(а) только что"
    override fun presenceMinutesAgo(minutes: Long) = "был(а) $minutes мин назад"
    override fun presenceHoursAgo(hours: Long) = "был(а) $hours ч назад"
    override val presenceOffline = "не в сети"
    override val audioCall = "Аудио звонок"
    override val videoCall = "Видео звонок"
    override val more = "Ещё"
    override val attachments = "Вложения"
    override val pinned = "Закреплённые"
    override val hidePinned = "Скрыть закреплённые"
    override val screenShare = "Демонстрация экрана"
    override val screenShareUnavailable = "Демонстрация экрана недоступна на этом устройстве"
    override val screenShareDenied = "Разрешение на захват экрана не выдано"
    override val groupCallElementCall = "Групповой звонок (Element Call)"
    override val groupCallNative = "Групповой звонок (нативный)"
    override val searchInChat = "Поиск в чате"
    override val closeSearch = "Закрыть поиск"
    override val roomSettings = "Настройки комнаты"
    override val inviteUser = "Пригласить пользователя"
    override val loadEarlier = "Загрузить ранее"
    override val newPoll = "Новый опрос"
    override val pollQuestion = "Вопрос"
    override fun pollOption(index: Int) = "Вариант $index"
    override val addOption = "Добавить вариант"
    override val needQuestionAndOptions = "Нужен вопрос и минимум 2 варианта"
    override val whatToShare = "Что показать?"
    override fun screenN(id: Long) = "Экран $id"
    override val editMessage = "Редактировать сообщение"
    override val deleteMessageTitle = "Удалить сообщение?"
    override val deleteMessageDesc = "Это удалит сообщение для участников комнаты, если сервер разрешает удаление."
    override val leaveRoomTitle = "Удалить чат?"
    override val leaveRoomBody = "Вы выйдете из комнаты. Она исчезнет из списка чатов."
    override val stickerPacksNotFound = "Стикер-паки не найдены. Паки берутся из комнат с im.ponies.room_emotes (MSC2545)."
    override val addPackEllipsis = "Добавить пак…"
    override val managePacks = "Управление паками"
    override val sendFileAsSticker = "Отправить файл как стикер"
    override val addPackTitle = "Добавить пак"
    override val addPackLabel = "Ссылка matrix.to, #алиас:сервер или !roomId:сервер"
    override val addAction = "Добавить"
    override val packsNotSubscribed = "Вы не подписаны на паки комнат"
    override val deletePack = "Удалить пак"
    override val reportMessageTitle = "Пожаловаться на сообщение"
    override val reportReasonLabel = "Причина (необязательно)"
    override val forwardTo = "Переслать в…"
    override val deleteMessagesTitle = "Удалить сообщения?"
    override fun deleteMessagesBody(count: Int) =
        "Будет удалено сообщений: $count. Это удалит их для участников комнаты, если сервер разрешает удаление."
    override val liveLocationTitle = "Live-геолокация"
    override val liveLocationPrompt = "Ваша геолокация будет транслироваться в комнате в реальном времени. Выберите длительность:"
    override val duration15m = "15 минут"
    override val duration1h = "1 час"
    override val duration8h = "8 часов"
    override val verifyDeviceTitle = "Верификация устройства"
    override val verifyCompareEmoji = "Сравните эмодзи с другим устройством. Они должны совпадать:"
    override fun verifyCode(code: String) = "Код: $code"
    override val verifyWaiting = "Ожидание другого устройства… Оно должно подтвердить запрос на верификацию."
    override val verifyMatch = "Совпадают"
    override val verifyNoMatch = "Не совпадают"
    override val verifiedTitle = "Устройство верифицировано"
    override val verifiedDesc = "Сессии подтверждены. Ключи зашифрованных чатов будут доступны обоим устройствам."
    override val done = "Готово"
    override val editedShort = "(ред.)"
    override val messageDeleted = "Сообщение удалено"
    override val pollUnavailable = "Голосование недоступно"
    override val keyVerificationRequest = "Запрос верификации ключа"
    override val deviceUnknown = "неизвестно"
    override val elementVerificationHint = "Element отменяет запросы верификации из чата — верифицируйте эту сессию через Настройки → Сессии в Element"
    override val playVideo = "Воспроизвести видео"
    override fun audioUnavailable(body: String) = "Аудио: $body · воспроизведение недоступно"
    override fun threadReply(count: Int) = "💬 В ветке: $count"
    override val select = "Выбрать"
    override val forward = "Переслать"
    override val reply = "Ответить"
    override val openThread = "Открыть ветку"
    override val replyInThread = "Ответить в ветке"
    override val pin = "Закрепить"
    override val unpin = "Открепить"
    override val edit = "Редактировать"
    override val endPoll = "Завершить опрос"
    override val report = "Пожаловаться"
    override val selected = "Выбрано"
    override val notSelected = "Не выбрано"
    override val noAttachmentsInHistory = "В загруженной истории нет вложений"
    override fun roomCallOngoing(participants: Int) = "В комнате идёт звонок ($participants)"
    override val join = "Присоединиться"
    override val joinAction = "Вступить"
    override val unknownReason = "неизвестная причина"
    override fun pinnedCount(count: Int) = "Закреплённые: $count"
    override fun selectedCount(count: Int) = "Выбрано: $count"
    override val chatListLoading = "Список чатов загружается…"
    override fun replyLabel(name: String) = "Ответ: $name"
    override fun voiceMessageDraft(seconds: Int) =
        "● Голосовое ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    override val cancelRecording = "Отменить запись"
    override val sendVoice = "Отправить голосовое"
    override val emoji = "Эмодзи"
    override val messagePlaceholder = "Сообщение..."
    override val attach = "Прикрепить"
    override val file = "Файл"
    override val location = "Геолокация"
    override val liveLocation = "Live-геолокация"
    override val activeBroadcasts = "Активные трансляции"
    override val voiceBroadcast = "Голосовая трансляция"
    override val video = "Видео"
    override val sticker = "Стикер"
    override val poll = "Опрос"
    override val voiceMessage = "Голосовое сообщение"
    override val newMessages = "Новые сообщения"
    override val map = "Карта"
    override val broadcastEnded = "Завершена"
    override val broadcastStopped = "Трансляция остановлена"
    override fun broadcastRemaining(time: String) = "Осталось: $time"
    override val broadcastActive = "Трансляция активна"
    override val stop = "Остановить"
    override val sendLocationTitle = "Отправить геолокацию"
    override val gpsUnavailable = "GPS недоступен — введите координаты вручную"
    override fun accuracyLabel(meters: Int) = " (±$meters м)"
    override val latitudeLabel = "Широта (-90…90)"
    override val longitudeLabel = "Долгота (-180…180)"
    override val whoBroadcasting = "Кто сейчас транслирует"
    override val noActiveBroadcasts = "Нет активных трансляций"
    override val broadcastActiveLower = "трансляция активна"
    override fun remainingHoursMinutes(hours: Long, minutes: Long) = "осталось $hours ч $minutes мин"
    override fun remainingMinutes(minutes: Long) = "осталось $minutes мин"
    override val remainingLessMinute = "осталось меньше минуты"
    override val botChip = "БОТ"
    override val pause = "Пауза"
    override val play = "Воспроизвести"
    override fun chunkCount(count: Int): String = when {
        count % 10 == 1 && count % 100 != 11 -> "$count чанк"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "$count чанка"
        else -> "$count чанков"
    }
    override val broadcastFinished = "Трансляция завершена"
    override fun loadingChunk(index: Int, total: Int) = "Загрузка чанка $index/$total…"
    override fun chunkLabel(index: Int, total: Int) = "Чанк $index/$total"
    override val waitingAudio = "Ожидание аудио…"
    override val noRecordings = "Записей нет"
    override val recordingInProgress = "Идёт запись трансляции"
    override fun broadcastOngoing(countLabel: String) = "Трансляция идёт · $countLabel"

    override val selectChatPlaceholder = "Выберите чат слева"
    override val callWidgetSessionError = "Не удалось загрузить данные сессии"
    override val callWidgetLoginRequired = "Для звонка необходимо войти в аккаунт"
    override val widgets = "Виджеты"
    override val noWidgets = "В этой комнате нет виджетов"
    override val widgetsLoadFailed = "Не удалось загрузить виджеты комнаты"
    override val deepLinkJoinTitle = "Присоединиться к комнате?"
    override val deepLinkOpenTitle = "Открыть ссылку Matrix?"
    override val deepLinkOpen = "Открыть"
    override val deepLinkJoin = "Присоединиться"
    override val deepLinkResolving = "Обработка ссылки…"
    override val deepLinkError = "Не удалось обработать ссылку"
    override fun deepLinkJoinMessage(target: String) = "Присоединиться к комнате $target?"
    override fun deepLinkOpenMessage(target: String) = "Открыть $target в MatrixTalk?"
    override fun deepLinkUserMessage(userId: String) = "Открыть личный чат с $userId?"

    override val channelCalls = "Звонки"
    override val channelCallsDesc = "Уведомления о входящих звонках"
    override val channelMessages = "Сообщения"
    override val channelMessagesDesc = "Уведомления о новых сообщениях"
    override val channelSync = "Синхронизация"
    override val channelSyncDesc = "Фоновая синхронизация Matrix"
    override val actionReply = "Ответить"
    override val actionMarkRead = "Прочитано"
    override val trayOpen = "Открыть MatrixTalk"
    override val trayExit = "Выход"
    override val trayTooltip = "MatrixTalk"
    override val desktopNotificationReplyHint = "Откройте приложение, чтобы ответить"

    override val authRegisterTitle = "Регистрация"
    override val authRegisterSubmit = "Зарегистрироваться"
    override val authRegisterExternal = "Открыть регистрацию в браузере"
    override val authConfirmPasswordLabel = "Повторите пароль"
    override val authPasswordsDoNotMatch = "Пароли не совпадают"
    override val authUsernameTaken = "Это имя уже занято"
    override val authUsernameAvailable = "Имя свободно"
    override val authEmailLabel = "Email"
    override val authEmailOptionalLabel = "Email (если сервер требует подтверждение)"
    override val authUiaTitle = "Сервер требует дополнительного подтверждения"
    override val authTermsTitle = "Условия сервера"
    override val authTermsAccept = "Я принимаю условия"
    override val authTermsContinue = "Принять и продолжить"
    override val authRegistrationTokenLabel = "Токен регистрации"
    override val authRegistrationTokenSubmit = "Отправить токен"
    override val authEmailSentHint = "Письмо отправлено. Перейдите по ссылке из письма, затем нажмите кнопку ниже."
    override val authEmailConfirmDone = "Я подтвердил(а) email"
    override val authEmailResend = "Отправить письмо ещё раз"
    override val authRecaptchaHint = "Сервер требует reCAPTCHA. Откройте страницу в браузере, подтвердите её и нажмите «Проверить снова»."
    override val authOpenInBrowser = "Открыть в браузере"
    override val authCheckAgain = "Проверить снова"
    override val authContinueInBrowser = "Продолжить в браузере"
    override val authFallbackHint = "Этот шаг пока нельзя пройти в приложении. Можно открыть страницу сервера в браузере и вернуться сюда."
    override val authForgotPassword = "Забыли пароль?"
    override val authResetTitle = "Сброс пароля"
    override val authResetEmailHint = "Укажите email, привязанный к аккаунту"
    override val authSendResetEmail = "Отправить письмо"
    override val authResetEmailSent = "Письмо отправлено. Перейдите по ссылке из письма и задайте новый пароль ниже."
    override val authNewPasswordLabel = "Новый пароль"
    override val authResetSubmit = "Сбросить пароль"
    override val authResetSuccess = "Пароль изменён. Войдите с новым паролем."
    override val authResetEmailNotVerified = "Email ещё не подтверждён. Перейдите по ссылке из письма и попробуйте снова."
    override val authSsoLogin = "Войти через SSO"
    override val authSsoChooseProvider = "Выберите провайдера"
    override val authSsoUnavailable = "Сервер не поддерживает SSO"
    override val authSsoError = "Не удалось завершить вход через SSO"
    override val authSsoWaitingBrowser = "Войдите в браузере, затем вернитесь в приложение"
    override val authRegisterDisabled = "Сервер закрыл регистрацию"
    override val authBackToLogin = "К входу"
    override val authStepDummyHint = "Подтверждение у сервера…"
    override val authEmailRequired = "Укажите email"
    override val loginFieldsRequired = "Введите логин и пароль"
    override val urlPreviewsSetting = "Предпросмотр ссылок"
    override val urlPreviewsSettingDesc = "Ссылки из сообщений отправляются на ваш homeserver, чтобы получить заголовок и картинку. Выключено — ссылки не покидают устройство."
    override fun authUnknownStage(stage: String) = "Сервер требует неподдерживаемый шаг: $stage"

    override val errorUnknown = "неизвестная ошибка"
    override val refresh = "Обновить"
    override val gotIt = "Понятно"
    override val copy = "Копировать"
    override val copied = "Скопировано"
    override val loadingShort = "Загрузка…"
    override val settingUp = "Настройка…"
    override val confirm = "Подтвердить"
    override val enableAction = "Включить"
    override val today = "Сегодня"
    override val yesterday = "Вчера"
    override fun monthName(monthNumber: Int) = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    ).getOrElse(monthNumber - 1) { "" }
    override fun weekdayName(isoDayNumber: Int) = listOf(
        "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    ).getOrElse(isoDayNumber - 1) { "" }

    override val reactionSearchPlaceholder = "Поиск реакции"
    override val reactionFrequent = "Часто используемые"
    override val reactionCustomEmoji = "Кастомные эмодзи"
    override val nothingFound = "Ничего не найдено"

    override val devicesTitle = "Устройства"
    override val renameDeviceTitle = "Переименовать устройство"
    override val deviceNameLabel = "Имя устройства"
    override val deleteDeviceTitle = "Удалить устройство?"
    override fun deleteDeviceBody(deviceName: String) =
        "Сессия «$deviceName» будет завершена и её ключи шифрования недоступны."
    override val confirmationTitle = "Подтверждение"
    override val accountPasswordLabel = "Пароль аккаунта"
    override val backupEnabledTitle = "Резервное копирование включено"
    override val backupRecoveryKeyWarning =
        "Сохраните ключ восстановления — без него нельзя восстановить историю зашифрованных чатов на новом устройстве. Ключ больше не будет показан."
    override val savedAction = "Сохранил"
    override val verificationCancelledTitle = "Верификация отменена"
    override val verificationCancelledFallback = "Верификация не была завершена"
    override val thisSession = "Эта сессия"
    override val trustVerifiedCrossSigned = "Верифицирована (кросс-подписана)"
    override val trustUnverifiedRecovery = "Не верифицирована — подтвердите её ключом восстановления"
    override val trustUnknown = "Статус доверия неизвестен"
    override val recoveryKeyLabel = "Ключ восстановления"
    override val keysExportImportTitle = "Экспорт и импорт ключей"
    override val keysExportImportDesc = "Файл с ключами расшифровки истории (формат Element). Храните в надёжном месте."
    override val passphraseLabel = "Парольная фраза"
    override val exportAction = "Экспортировать"
    override val importAction = "Импортировать"
    override val keyBackupSectionTitle = "Резервное копирование ключей"
    override fun keyBackupActive(version: String) = "Активно (версия $version)"
    override val keyBackupNotConfigured = "Не настроено — история чатов недоступна на новых устройствах"
    override val thisDeviceLower = "это устройство"
    override val renameAction = "Переименовать"
    override val verifyAction = "Верифицировать"
    override val inactiveMoreMonth = "неактивно более месяца"
    override fun activeDaysAgo(days: Int) = "активно $days дн. назад"
    override fun activeToday(time: String) = "активно сегодня, $time"
    override val sessionVerified = "Сессия верифицирована"
    override val verificationErrorPrefix = "Ошибка верификации"
    override val failedToLoadDevices = "Не удалось загрузить устройства"
    override val tokenInvalid = "Сессия недействительна (токен отозван сервером). Выйдите из приложения и войдите заново."
    override val failedToSetupBackup = "Не удалось настроить резервное копирование"
    override val keysExported = "Ключи экспортированы. Храните файл в надёжном месте."
    override val exportErrorPrefix = "Ошибка экспорта"
    override fun importedSessions(count: Int) = "Импортировано сессий: $count"
    override val importErrorPrefix = "Ошибка импорта"
    override val failedToReadFile = "Не удалось прочитать файл"
    override val failedToStartVerification = "Не удалось начать верификацию"
    override val renameErrorPrefix = "Ошибка переименования"
    override val failedToDeleteDevice = "Не удалось удалить устройство"

    override val roomSettingsTitle = "Настройки комнаты"
    override val reportReasonHint = "Причина (необязательно)"
    override val encryptionOff = "Без шифрования"
    override val membersShort = "участн."
    override val roomNameLabel = "Название"
    override val roomTopicLabel = "Описание"
    override val addTopicHint = "Добавить описание"
    override val notificationAllMessages = "Все сообщения"
    override val notificationMentionsOnly = "Только упоминания"
    override val notificationMute = "Без звука"
    override val roomLinkLabel = "Ссылка на комнату"
    override val copyMatrixTo = "Скопировать matrix.to"
    override val filesAndMedia = "Файлы и медиа"
    override val filesAndMediaDesc = "Медиа и файлы этой комнаты"
    override val mediaTab = "Медиа"
    override val filesTab = "Файлы"
    override val noAttachmentsYet = "Пока нет вложений"
    override val fileDownloadComingSoon = "Скачивание файлов в панели — скоро"
    override val failedToLoadAttachments = "Не удалось загрузить вложения"
    override val failedToLoadMoreAttachments = "Не удалось загрузить ещё вложения"
    override val proxySavedRestart = "Прокси сохранён — применится после перезапуска приложения"
    override val failedToLoadNotificationSettings = "Не удалось загрузить настройки уведомлений"
    override val failedToLoadProxySettings = "Не удалось загрузить настройки прокси"
    override val failedToLoadLinkPreviewSetting = "Не удалось загрузить настройку предпросмотра ссылок"
    override val failedToSaveAudioInput = "Не удалось сохранить устройство ввода"
    override val failedToSaveCamera = "Не удалось сохранить камеру"
    override val failedToSaveTheme = "Не удалось сохранить тему"
    override val failedToSavePalette = "Не удалось сохранить палитру"
    override val failedToSaveLanguage = "Не удалось сохранить язык"
    override val failedToSaveFlag = "Не удалось сохранить флаг"
    override val failedToSaveProxy = "Не удалось сохранить прокси"
    override val failedToLoadPushRules = "Не удалось загрузить правила уведомлений"
    override val failedToChangeNotificationSettings = "Не удалось изменить настройки уведомлений"
    override val failedToLogoutTryAgain = "Не удалось выйти из аккаунта. Повторите попытку"
    override val failedToDeactivateTryAgain = "Не удалось деактивировать аккаунт. Повторите попытку"
    override val failedToChangePasswordTryAgain = "Не удалось изменить пароль. Повторите попытку"
    override val passwordChanged = "Пароль изменён"
    override val failedToLoadLinkedAddresses = "Не удалось загрузить привязанные адреса"
    override val failedToUnlinkAddress = "Не удалось отвязать адрес"
    override val failedToSaveNotificationSettings = "Не удалось сохранить настройки уведомлений"
    override val failedToSaveLinkPreviewSetting = "Не удалось сохранить настройку предпросмотра ссылок"
    override val failedToSaveName = "Не удалось сохранить имя"
    override val statusUpdated = "Статус обновлён"
    override val failedToSaveStatusPrefix = "Не удалось сохранить статус"
    override val exportChatLabel = "Экспорт переписки"
    override val exportChatDesc = "Сохранить историю комнаты в файл"
    override fun participantsWithCount(count: Int) = "Участники ($count)"
    override val searchMembersPlaceholder = "Поиск участников"
    override val noMembersFound = "Никого не найдено"
    override val leaveRoomAction = "Выйти из комнаты"
    override val roomNameDialog = "Название комнаты"
    override val reportUserTitle = "Пожаловаться на пользователя"
    override val exportHistoryHint = "Экспортируется вся доступная история комнаты"
    override val leaveRoomConfirmText = "Вы покинете комнату и удалите её из списка чатов."
    override val leaveAction = "Выйти"
    override fun editFieldDesc(label: String) = "Изменить $label"
    override fun youWithId(id: String) = "Вы · $id"
    override val roleAdmin = "Админ"
    override val roleModerator = "Модератор"
    override val roleMember = "Участник"
    override fun powerLevelLabel(level: Int) = "Уровень прав: $level"
    override val unbanAction = "Разбанить"
    override val banAction = "Забанить"
    override val kickAction = "Исключить из комнаты"
    override val unignoreAction = "Разблокировать"
    override val ignoreAction = "Заблокировать"
    override val changePowerLevel = "Изменить уровень прав"
    override val failedToIgnoreUser = "Не удалось заблокировать пользователя"
    override val userIgnored = "Пользователь заблокирован"
    override val failedToUnignoreUser = "Не удалось разблокировать пользователя"
    override val userUnignored = "Разблокирован"
    override val failedToSendReport = "Не удалось отправить жалобу"
    override val reportSent = "Жалоба отправлена"
    override val failedToEndPoll = "Не удалось завершить опрос"
    override val pollEnded = "Опрос завершён"
    override val linkCopied = "Ссылка скопирована"
    override val failedToRenameRoom = "Не удалось переименовать комнату"
    override val roomNameSaved = "Название сохранено"
    override val failedToSaveTopic = "Не удалось сохранить описание"
    override val topicSaved = "Описание сохранено"
    override val failedToUploadAvatar = "Не удалось загрузить аватар"
    override val avatarUpdated = "Аватар обновлён"
    override val failedToChangeNotifications = "Не удалось изменить уведомления"
    override val failedToInviteUser = "Не удалось пригласить пользователя"
    override val invitationSent = "Приглашение отправлено"
    override val failedToKickMember = "Не удалось исключить участника"
    override val memberKicked = "Участник исключён"
    override val failedToBanMember = "Не удалось забанить участника"
    override val memberBanned = "Участник забанен"
    override val failedToUnbanMember = "Не удалось разбанить участника"
    override val memberUnbanned = "Участник разбанен"
    override val failedToChangePermissions = "Не удалось изменить права"
    override val permissionsUpdated = "Права обновлены"
    override val failedToLeaveRoom = "Не удалось выйти из комнаты"
    override val failedToExportChat = "Не удалось экспортировать переписку"
    override val exportReady = "Экспорт готов"

    override val bridgesTitle = "Мосты"
    override val bridgesRunningTitle = "Запущенные мосты"
    override val bridgesNoneRunning = "Мостов в вашем аккаунте не найдено. Настройте их ниже — комнаты появятся здесь автоматически."
    override fun bridgeRunningLine(network: String, count: Int, configured: Boolean) =
        "• $network — $count комн.${if (configured) "  ✓ настроен" else ""}"
    override val bridgesConnectTitle = "Подключение внешних мессенджеров"
    override val bridgesConnectDesc = "Мосты запускаются на вашем Matrix homeserver. Приложение показывает инструкции и статус настройки."
    override fun bridgeSetupTitle(name: String) = "Настройка $name"
    override fun bridgeImageHint(image: String) = "Готовый образ: ghcr.io/sergej19882906/matrixtalk-$image"
    override val bridgesConfigureAction = "Настроить"
    override fun bridgeCategory(id: String) = when (id) {
        "messengers" -> "Мессенджеры"
        "networks" -> "Сети и протоколы"
        "integrations" -> "Интеграции и автоматизация"
        else -> id
    }
    override fun bridgeSummary(id: String) = when (id) {
        "telegram" -> "Личные чаты, группы и каналы Telegram через Matrix."
        "whatsapp" -> "Синхронизация WhatsApp с комнатами Matrix."
        "signal" -> "Подключение Signal как linked-устройства."
        "meta" -> "Facebook Messenger и Instagram Direct в Matrix."
        "gmessages" -> "SMS/RCS с Android-устройства как второе устройство."
        "discord" -> "Каналы и серверы Discord: двусторонние сообщения."
        "slack" -> "Рабочие каналы и личные сообщения Slack."
        "irc" -> "IRC-каналы и приваты: каждый канал становится комнатой."
        "xmpp" -> "Jabber/XMPP-конференции и контакты."
        "email" -> "Переписка по email как чаты Matrix."
        "hookshot" -> "Уведомления о коммитах, issues, PR и webhooks в комнатах."
        "rss" -> "Новости из фидов приходят сообщениями в комнату."
        else -> ""
    }
    override fun bridgeSetup(id: String) = when (id) {
        "telegram" -> "Запустите mautrix-telegram на homeserver и откройте ссылку авторизации в его bridge-комнате."
        "whatsapp" -> "Запустите mautrix-whatsapp, затем отсканируйте QR-код в bridge-комнате."
        "signal" -> "Запустите mautrix-signal и завершите привязку устройства по инструкции bridge-сервиса."
        "meta" -> "Запустите mautrix-meta и авторизуйтесь в аккаунт Meta через bridge-комнату."
        "gmessages" -> "Запустите mautrix-gmessages и свяжите телефон по QR-коду из bridge-комнаты."
        "discord" -> "Запустите mautrix-discord, добавьте бота на сервер Discord и привяжите каналы в комнатах."
        "slack" -> "Запустите mautrix-slack и пройдите OAuth-вход в bridge-комнате."
        "irc" -> "Запустите heisenbridge, затем напишите его боту команду для подключения к IRC-сети."
        "xmpp" -> "Запустите biboumi (или matrix-xmpp-bridge) на homeserver и добавьте JID в bridge-комнату."
        "email" -> "Запустите mautrix-email и укажите почтовый аккаунт в bridge-комнате."
        "hookshot" -> "Запустите matrix-hookshot, подключите репозитории через его команды в комнате (help — !hookshot)."
        "rss" -> "Запустите mautrix-rss и добавьте URL фида командой боту в комнате."
        else -> ""
    }

    override val spaceFallback = "Пространство"
    override val copyLinkDesc = "Скопировать ссылку"
    override val manageAction = "Управление"
    override val retryLoad = "Повторить загрузку"
    override fun spaceSummary(members: Int, loadedRooms: Int) =
        "$members участн. · загружено комнат: $loadedRooms"
    override fun subspacesCount(count: Int) = "Подпространства ($count)"
    override fun roomsCount(count: Int) = "Комнаты ($count)"
    override val noRoomsInSpace = "В этом пространстве пока нет комнат"
    override val addRoomAction = "Добавить комнату"
    override val leaveSpaceAction = "Выйти из пространства"
    override val spaceLinkUnavailable = "Ссылка недоступна: у пространства нет публичного адреса."
    override val spaceLinkCopiedHint = "Ссылка скопирована в буфер при нажатии иконки выше"
    override val noTopic = "Описание отсутствует"
    override fun roomMembersRule(members: Int, rule: String) = "$members участн. · $rule"
    override val roomTypeUnknown = "Тип комнаты не определён сервером."
    override val joiningAction = "Присоединение…"
    override fun leaveSpaceConfirm(name: String) = "Покинуть «$name»?"
    override fun leaveSpaceBody(name: String) =
        "Покинуть «$name»? Комнаты пространства останутся в списке чатов."
    override val noSuitableRooms = "Нет подходящих комнат — все уже добавлены"
    override val recommendedLabel = "рекомендуется"
    override val moveUpDesc = "Выше"
    override val moveDownDesc = "Ниже"
    override val removeRecommendationDesc = "Убрать рекомендацию"
    override val recommendDesc = "Рекомендовать"
    override val removeLinkDesc = "Удалить связь"
    override val spaceChildrenTitle = "Спейс"
    override val spaceNoRooms = "В спейсе пока нет комнат"
    override fun membersCount(count: Int) = "$count участников"
    override val roomCatalogSearchPlaceholder = "Поиск по каталогу сервера…"
    override val roomsNotFound = "Комнаты не найдены"
    override val spacesEmpty = "Пространств нет"
    override val spacesEmptyHint = "Пространства создаются в Element и появляются здесь автоматически."
    override fun spacesLoaded(count: Int) = "Загружено: $count"
    override val failedToLoadRooms = "Не удалось загрузить комнаты"
    override val failedToLoadSpaces = "Не удалось загрузить пространства"
    override val failedToLeave = "Не удалось выйти"
    override val failedToLoadSpace = "Не удалось загрузить пространство"
    override val failedToJoin = "Не удалось присоединиться"
    override val failedToChangeOrder = "Не удалось изменить порядок"
    override val failedToChangeStatus = "Не удалось изменить статус"
    override val failedToRemoveLink = "Не удалось удалить связь"
    override val failedToAddRoom = "Не удалось добавить комнату"
    override val failedToLoadCatalog = "Не удалось загрузить каталог"

    override val threadTitle = "Ветка"
    override val threadReplyPlaceholder = "Ответить в ветке..."
    override val originalMessage = "Исходное сообщение"
    override val loadingOriginalMessage = "Загрузка исходного сообщения…"
    override val originalMessageUnavailable = "Исходное сообщение недоступно"
    override fun threadLoadedReplies(count: Int) =
        "Загружено ответов: $count. Более ранние ответы могут отсутствовать."
    override val deleteMessageConfirm = "Сообщение будет удалено для участников комнаты, если сервер разрешит."
    override val failedToLoadReplies = "Не удалось загрузить ответы"
    override val failedToLoadPinnedMessages = "Не удалось загрузить закреплённые сообщения"
    override val failedToLoadReadReceipts = "Не удалось загрузить отметки прочтения"
    override val failedToLoadOriginal = "Не удалось загрузить исходное сообщение"
    override val failedToSendReply = "Не удалось отправить ответ"
    override val reactionError = "Ошибка реакции"
    override val failedToChangePin = "Не удалось изменить закреп"
    override val editError = "Ошибка редактирования"
    override val deleteError = "Ошибка удаления"
    override val voteError = "Ошибка голосования"
    override val failedToOpenAttachment = "Не удалось открыть вложение"
    override val fileUnavailable = "Файл недоступен"
    override val failedToPlayAudio = "Не удалось воспроизвести аудио"

    override val callIncomingVideo = "Входящий видеозвонок"
    override val callIncomingAudio = "Входящий аудиозвонок"
    override val callOutgoing = "Вызов..."
    override fun screenShareWithDuration(duration: String) = "Демонстрация экрана · $duration"
    override val callSwitchCamera = "Сменить камеру"
    override val callSpeaker = "Динамик"
    override val callEnd = "Завершить"
    override val callEndDesc = "Завершить звонок"
    override val groupCallConnecting = "Подключение..."
    override val groupCallReconnecting = "Переподключение..."
    override val groupCallInterrupted = "Звонок прерван"
    override val groupCallTitle = "Групповой звонок"
    override val groupCallEmpty = "В звонке пока никого нет"
    override val incomingGroupCallTitle = "Входящий групповой звонок"
    override val outgoingVideoCall = "Исходящий видеозвонок"
    override val outgoingVoiceCall = "Исходящий голосовой звонок"
    override val incomingVoiceCall = "Входящий голосовой звонок"
    override val callErrorPrefix = "Ошибка"
    override val callConnectionFailed = "Соединение не удалось"
    override val groupCallConnectionLost = "Соединение с сервером звонков потеряно"
    override val callYou = "Вы"
    override val screenCaptureNoPermission = "Нет разрешения на захват экрана"
    override val failedToStartScreenShare = "Не удалось начать демонстрацию экрана"
    override val failedToInitAudio = "Не удалось инициализировать аудио"
    override val elementCallWebClient = "Element Call — веб-клиент"
    override val cameraFrontSuffix = " (фронтальная)"
    override val cameraBackSuffix = " (основная)"

    override val pushStatusActive = "Push зарегистрирован на сервере (ntfy)"
    override val pushStatusPending = "Регистрация push ожидает подтверждения сервера"
    override fun pushStatusFailed(reason: String) = "Ошибка регистрации push: $reason"
    override val pushStatusDisabled = "Уведомления отключены"
    override val pushStatusUnavailable = "Мгновенный push не настроен; фоновая проверка с ограничениями Android"
    override val keyExportChooser = "Экспорт ключей"
    override val voiceBroadcastChannel = "Голосовая трансляция"
    override val voiceBroadcastOngoingTitle = "Голосовая трансляция идёт"
    override val voiceBroadcastOngoingText = "Ваша трансляция записывается и отправляется участникам"
    override val liveLocationChannel = "Трансляция геолокации"
    override val liveLocationOngoingText = "Ваша геолокация передаётся участникам комнаты"
    override val liveLocationActiveTitle = "Live-геолокация активна"
    override val groupCallsChannel = "Групповые звонки"
    override val groupCallOngoingTitle = "Идёт групповой звонок"
    override val screenShareChannel = "Демонстрация экрана"
    override val screenShareOngoingTitle = "Идёт демонстрация экрана"
    override val personalCall = "Личный звонок"
    override val filePickerTitle = "Выбрать файл"
    override val fileFilterName = "Допустимые файлы"
    override val saveFileTitle = "Сохранить файл"

    override val pollEndedShort = "завершён"
    override fun pollVotes(voters: Int) = "Голосов: $voters"
    override val pollResultsHidden = " · результаты скрыты до завершения"
    override val pollFallbackVoted = "[FALLBACK] Проголосовал в опросе"
    override val pollEndedMessage = "Опрос завершён"
    override val pollFallbackEnded = "[FALLBACK] Опрос завершён"

    override val lockLoading = "Загрузка настроек блокировки…"
    override fun lockRetryIn(seconds: Long) = "Повторите через $seconds с"
    override val lockCheckingPin = "Проверка PIN…"
    override val lockEnterPin = "Введите PIN"
    override val backspaceDesc = "Стереть"
    override val pinMust4Digits = "PIN должен содержать 4 цифры"
    override val enterCurrentPin = "Введите текущий PIN"
    override val tooManyAttempts = "Слишком много попыток. Подождите перед повтором"
    override val wrongPin = "Неверный PIN"
    override val lockSettingsSaveFailed = "Не удалось прочитать или сохранить настройки блокировки. Повторите попытку"
    override val searchAllChatsPlaceholder = "Поиск по всем чатам…"
    override val searching = "Поиск…"
    override val searchFailed = "Ошибка поиска"
    override val downloadDesc = "Скачать"
    override fun avatarDesc(name: String) = "Аватар $name"

    override fun eventDisplayNameChanged(subject: String, newDisplayName: String?): String =
        if (newDisplayName.isNullOrBlank()) "$subject удалил отображаемое имя"
        else "$subject изменил отображаемое имя на «$newDisplayName»"
    override fun eventProfileUpdated(subject: String) = "$subject обновил профиль участника"
    override fun eventMemberInfoUpdated(sender: String, subject: String) =
        "$sender обновил сведения об участнике $subject"
    override fun eventJoined(sender: String) = "$sender присоединился к чату"
    override fun eventAdded(sender: String, subject: String) = "$sender добавил $subject в чат"
    override fun eventInvited(sender: String, subject: String) = "$sender пригласил $subject"
    override fun eventBanned(sender: String, subject: String) = "$sender забанил $subject"
    override fun eventLeft(sender: String) = "$sender покинул чат"
    override fun eventKicked(sender: String, subject: String) = "$sender исключил $subject"
    override fun eventKnocking(subject: String) = "$subject просит войти в чат"
    override fun eventMembershipChanged(sender: String, subject: String, membership: String) =
        "$sender изменил статус участника $subject ($membership)"
    override fun eventTopicChanged(sender: String, topic: String?): String =
        if (topic.isNullOrBlank()) "$sender удалил описание комнаты"
        else "$sender изменил описание: $topic"
    override fun eventNameChanged(sender: String, name: String?): String =
        if (name.isNullOrBlank()) "$sender удалил название комнаты"
        else "$sender изменил название на «$name»"
    override fun eventAvatarChanged(sender: String) = "$sender изменил аватар комнаты"

    override val verificationError = "Ошибка верификации"
    override val cancelVerificationError = "Ошибка отмены верификации"
    override val failedToLoadMessages = "Не удалось загрузить сообщения"
    override val failedToLoadRoomInfo = "Не удалось загрузить сведения комнаты"
    override val failedToLoadRoomTrust = "Не удалось загрузить доверие комнаты"
    override val failedToLoadTyping = "Не удалось загрузить статус набора"
    override val failedToLoadTypingStatus = "Не удалось загрузить статус набора"
    override val failedToSendTyping = "Не удалось отправить статус набора"
    override val specifyUserId = "Укажите @user:server"
    override val specifyAliasOrRoomId = "Укажите #alias:server или roomId"
    override fun joinedTarget(target: String) = "Присоединился к $target"
    override val leftRoom = "Вы вышли из комнаты"
    override val helpCommands = "/me /join #alias /leave /invite @user /kick @user /ban @user [причина] /unban @user"
    override fun unknownCommand(command: String) = "Неизвестная команда: /$command. /help — список"
    override val fileSendError = "Ошибка отправки файла"
    override val videoSendError = "Ошибка отправки видео"
    override val stickerSendError = "Ошибка отправки стикера"
    override val failedToLoadStickerPacks = "Не удалось загрузить стикер-паки"
    override val failedToLoadPacks = "Не удалось загрузить паки"
    override val failedToAddPack = "Не удалось добавить пак"
    override val packAdded = "Пак добавлен"
    override val failedToRemovePack = "Не удалось удалить пак"
    override val packRemoved = "Пак удалён"
    override fun deletedCount(count: Int) = "Удалено: $count"
    override val forwardError = "Ошибка пересылки"
    override fun forwardedCount(count: Int) = "Переслано: $count"
    override fun attachmentPrefix(body: String) = "[вложение: $body]"
    override val forwarded = "Переслано"
    override val failedToLoadChatList = "Не удалось загрузить список чатов"
    override val failedToStartLiveLocation = "Не удалось запустить трансляцию геолокации"
    override val liveLocationStarted = "Трансляция геолокации запущена"
    override val failedToStopLiveLocation = "Не удалось остановить трансляцию геолокации"
    override val locationSendError = "Ошибка отправки геолокации"
    override val voiceRecordingStartFailed = "Не удалось начать запись — проверьте микрофон"
    override val recordingNotSaved = "Запись не сохранилась"
    override val voiceSendError = "Ошибка отправки голосового"
    override val failedToOpenAudio = "Не удалось открыть аудио"
    override val playbackError = "Ошибка воспроизведения"
    override val failedToLoadBroadcastChunk = "Не удалось загрузить фрагмент трансляции"
    override val failedToStartBroadcast = "Не удалось начать трансляцию"
    override val failedToStopBroadcast = "Не удалось остановить трансляцию"
    override val failedToOpenFile = "Не удалось открыть файл"
    override val fileOpenError = "Ошибка открытия файла"
    override val leaveRoomError = "Ошибка выхода из комнаты"
    override val inviteUserIdPrompt = "Введите user ID вида @user:server"
    override val failedToInvite = "Не удалось пригласить"
    override val failedToCreatePoll = "Не удалось создать опрос"
    override val failedToVote = "Не удалось проголосовать"
    override val failedToSwitchAccount = "Не удалось переключить аккаунт"
    override val failedToDeleteAccount = "Не удалось удалить аккаунт"
    override val failedToAcceptInvite = "Не удалось принять приглашение"
    override val failedToDeclineInvite = "Не удалось отклонить приглашение"
    override val createChatError = "Ошибка создания чата"
    override val joinRoomError = "Ошибка входа в комнату"
    override val profileNameUpdated = "Имя профиля обновлено"
    override val profileNameUpdateError = "Ошибка изменения имени"
    override val avatarUploadError = "Ошибка загрузки аватара"
    override val chatRemoved = "Чат удалён из списка"
    override val chatDeleteError = "Ошибка удаления чата"
    override val failedToChangeFavorite = "Не удалось изменить избранное"
    override val authEnterToken = "Введите user ID и access token"
    override val authTimeout = "Сервер не ответил за 60 секунд. Проверьте адрес сервера и подключение к сети."
    override val authClientComponentFailed = "Не удалось загрузить компонент Matrix-клиента. Переустановите приложение."
    override val authLoginFailed = "Не удалось выполнить вход"

    override val actionErrorPrefix = "Ошибка"
    override fun restoreSessionFailed(detail: String) = "Не удалось восстановить сессию: $detail"
    override val failedToRestoreSessionPrefix = "Не удалось восстановить сессию"
    override val sendErrorPrefix = "Ошибка отправки"
    override val reactionSendError = "Ошибка отправки реакции"
    override val loadErrorPrefix = "Ошибка загрузки"

    override val loginErrorTitle = "Ошибка входа"
    override val loginTokenErrorTitle = "Ошибка входа по токену"
    override val loginSsoErrorTitle = "Ошибка входа через SSO"
    override val syncError = "Ошибка синхронизации"
    override val syncStopped = "Синхронизация остановлена"
    override val accountNotFound = "Аккаунт не найден"
    override val accountSessionExpiredLong = "Сессия аккаунта истекла — войдите в него заново"
    override val accountActiveUseLogout = "Этот аккаунт активен — используйте «Выйти»"
    override fun serverDidNotEndSession(code: Int) = "Сервер не завершил сессию ($code)"
    override fun sessionExpiredForUser(userId: String) =
        "Сессия аккаунта $userId истекла. Войдите в него заново через «Добавить аккаунт»."
    override val selectedFileEmpty = "Выбранный файл пуст"
    override val invalidStickerUrl = "Некорректный URL стикера"
    override val failedToLoadSticker = "Не удалось загрузить стикер"
    override val myStickers = "Мои стикеры"
    override val roomPack = "Пак комнаты"
    override fun packName(stateKey: String) = if (stateKey.isBlank()) roomPack else "Пак $stateKey"
    override val invalidRoomReference = "Укажите ссылку matrix.to, #алиас:сервер или !roomId:сервер"
    override val notRoomLink = "Не похоже на ссылку комнаты: ожидается #алиас:сервер или !roomId:сервер"
    override val noStickerPacksInRoom = "В этой комнате нет стикер-паков (im.ponies.room_emotes)"
    override val failedToDetermineHistoryStart = "Не удалось определить начало истории"
    override val serverNoHistoryToken = "Сервер не отдал токен истории"
    override fun locationPrefix(body: String) = "[геолокация: $body]"
    override fun stickerPrefix(body: String) = "[стикер: $body]"
    override val voiceMessagePrefix = "[голосовое сообщение]"
    override val pollPrefix = "[опрос]"
    override val liveLocationPrefix = "[live-геолокация]"
    override fun exportHtmlTitle(roomId: String) = "MatrixTalk — экспорт $roomId"
    override val exportHtmlHeading = "MatrixTalk — экспорт переписки"
    override fun exportHtmlRoomLine(roomId: String) = "Комната: $roomId"
    override val broadcastAlreadyRunning = "Трансляция уже идёт в другой комнате"
    override val attachmentFallback = "Вложение"
    override val crossSigningNotConfigured = "Кросс-подпись не настроена"
    override val verificationMethodUnavailable = "Метод верификации недоступен"
    override val encryptionKeysUnavailable = "Ключи шифрования недоступны в этой сессии"
    override val roomForEventNotFound = "Комната для события не найдена"
    override val redactionReason = "Удалено"
    override val chooseImageFile = "Выберите файл изображения"
    override val tooManyConfirmAttempts = "Слишком много попыток подтверждения"
    override val unsupportedAuthType = "Сервер требует неподдерживаемый тип подтверждения"
    override val notSignedIn = "Не выполнен вход"
    override val wrongPasswordOrServerRefusal = "Неверный пароль или отказ сервера"
    override val sessionExpiredTokenRejected = "Сессия истекла — сервер отклонил токен (M_UNKNOWN_TOKEN). Войдите заново."
    override val pollTooFewOptions = "Нужно минимум 2 варианта ответа"
    override val voiceBroadcastStarted = "Начал голосовую трансляцию"
    override val voiceBroadcastEnded = "Завершил голосовую трансляцию"
    override val roomUpdatedNewVersion = "Комната обновлена — открыта новая версия чата"
    override val encryptionEnabledInRoom = "Шифрование включено в этой комнате"
    override val replyFallbackMessage = "Сообщение"
    override val localAccountReadFailed = "Не удалось прочитать локальные данные аккаунта. Они сохранены — поделитесь журналами («О приложении») и перезапустите приложение."
    override val localStoreUnreadable = "Локальное хранилище аккаунта не читается; миграция будет повторена при следующем запуске"
    override val failedToMoveLocalAccount = "Не удалось перенести локальные данные аккаунта"
    override val invalidPassphraseOrFile = "Неверная парольная фраза или повреждённый файл"
    override val sessionExpiredFragment = "Сессия истекла"
}

object EnStrings : AppStrings {
    override val languageName = "English"
    override val back = "Back"
    override val cancel = "Cancel"
    override val save = "Save"
    override val delete = "Delete"
    override val close = "Close"
    override val retry = "Retry"
    override val open = "Open"
    override val send = "Send"
    override val create = "Create"
    override val invite = "Invite"
    override val accept = "Accept"
    override val decline = "Decline"
    override val remove = "Remove"
    override val search = "Search"

    override val loginSubtitleAdd = "Sign in to another account — the current one stays in the list"
    override val loginSubtitle = "Sign in to your account"
    override val serverLabel = "Server"
    override val serverPlaceholder = "matrix.org or your server"
    override val usernameLabel = "Username"
    override val usernameLabelToken = "Matrix user ID"
    override val usernamePlaceholder = "@username:matrix.org"
    override val passwordLabel = "Password"
    override val accessTokenLabel = "Access token"
    override val loginMethodPassword = "Sign in with password"
    override val loginMethodToken = "Sign in with access token"
    override val createAccountViaElement = "No account? Create one via Element Web"
    override val createAccountOnMatrixOrg = "No account? Sign up on matrix.org"
    override val actionAddAccount = "Add account"
    override val actionLogin = "Sign in"

    override val chats = "Chats"
    override val contacts = "Contacts"
    override val searchMessages = "Search messages"
    override val searchChats = "Search chats..."
    override val searchContactsPlaceholder = "Name or Matrix ID"
    override val newChat = "New chat"
    override val settings = "Settings"
    override val addAccount = "Add account"
    override val createChat = "Create chat"
    override val spaces = "Spaces"
    override val roomCatalog = "Room directory"
    override val bridges = "Bridges"
    override val logout = "Sign out"
    override val filterAll = "All"
    override val filterDirect = "Direct"
    override val filterGroups = "Groups"
    override val filterFavorites = "Favorites"
    override val filterUnread = "Unread"
    override val noChats = "No chats"
    override val noChatsInCategory = "Nothing in this category"
    override val chatsNotFound = "No chats found"
    override val enterAtLeast2Chars = "Enter at least 2 characters to search"
    override val contactsNotFound = "No contacts found"
    override val contactSearchFailed = "Search failed"
    override val profile = "Profile"
    override val displayName = "Display name"
    override val uploadAvatar = "Upload avatar"
    override val leaveChatTitle = "Delete chat?"
    override val leaveAndDelete = "Leave and delete"
    override val deleteAccountTitle = "Delete account?"
    override val createChatTitle = "Create chat"
    override val chatNameOptional = "Name (optional)"
    override val participants = "Participants"
    override val participantsPlaceholder = "@user1:server, @user2:server"
    override val enableE2ee = "Enable end-to-end encryption"
    override val needParticipant = "Specify at least one participant (@user:server)"
    override val accountSessionExpired = "Session expired — sign in again"
    override val deleteAccountDescription = "Delete account"
    override val titleUntitled = "Untitled"
    override val noMessagesYet = "No messages"
    override val unknownSender = "Unknown"
    override val notificationsMuted = "Notifications muted"
    override val chatActions = "Chat actions"
    override val addToFavorites = "Add to favorites"
    override val removeFromFavorites = "Remove from favorites"
    override val markAsRead = "Mark as read"
    override val markAsUnread = "Mark as unread"
    override val leaveAndDeleteChat = "Leave and delete chat"
    override val deleteAccount = "Delete account"
    override val searchMessagesAction = "Search messages"
    override val contactsTab = "Contacts"
    override fun bridgeLabel(bridge: String) = "Bridge: $bridge"
    override fun invitesCount(count: Int) = "Invites: $count"
    override fun leaveChatBody(roomName: String) =
        "You will leave the room \"$roomName\". It will disappear from the chat list."
    override fun deleteAccountBody(userId: String) =
        "Local data of $userId — history, encryption keys and settings — will be deleted from this device."

    override val settingsTitle = "Settings"
    override val sectionProfile = "Profile"
    override val sectionAppearance = "Appearance"
    override val sectionNotifications = "Notifications"
    override val sectionSecurity = "Security & sessions"
    override val sectionAudioVideo = "Audio & video"
    override val sectionProxy = "Proxy"
    override val sectionAbout = "About"
    override val sectionAccount = "Account"
    override val sectionLanguage = "Language"
    override val sectionExperimental = "Experimental features"
    override val languageLabel = "Interface language"
    override val languageRussian = "Русский"
    override val languageEnglish = "English"
    override val languageBelarusian = "Беларуская"
    override val displayNameLabel = "Display name"
    override val statusLabel = "Status (visible to others)"
    override val themeModeLabel = "Theme"
    override val themeSystem = "System default"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val paletteLabel = "Color palette (element-themes)"
    override val notificationsMessages = "Message notifications"
    override val notificationsHintAndroid = "Background check for new messages every 15 minutes (Android)"
    override val notificationsForNewRooms = "For new rooms:"
    override val allMessages = "All"
    override val mentionsOnly = "Mentions"
    override val experimentalNote = "Risk flags: disable features that are unstable on your homeserver."
    override val flagE2eeCalls = "E2EE calls"
    override val flagE2eeCallsDesc = "Encrypted direct and group calls"
    override val flagWidgets = "Widgets and Element Call"
    override val flagWidgetsDesc = "Web call widgets (including Element Call)"
    override val flagSso = "SSO / OIDC sign-in"
    override val flagSsoDesc = "Single sign-on via identity provider (experimental)"
    override val changeAvatar = "Change avatar"
    override val logoutAccount = "Sign out"

    override val deactivateConfirmTitle = "Deactivate account?"
    override val deactivateConfirmBody = "The account will be deleted permanently. You will lose access to all rooms and will no longer be able to sign in with the same user."
    override val deactivateEraseMessages = "Also erase my messages"
    override val continueLabel = "Continue"
    override val deactivatePasswordTitle = "Confirm with password"
    override val deactivatePasswordDesc = "Enter your password to delete the account."
    override val deactivatePasswordLabel = "Password"
    override val deactivateConfirmButton = "Deactivate"
    override val changePasswordTitle = "Change password"
    override val changePasswordRowTitle = "Change password"
    override val changePasswordRowDesc = "Update the account password"
    override val newPasswordLabel = "New password"
    override val currentPasswordLabel = "Current password"
    override val logoutAllDevices = "Log out on all devices"
    override val identifiersTitle = "Email and phone"
    override val identifiersRowTitle = "Email and phone"
    override val identifiersRowDesc = "Addresses bound to the account"
    override val identifiersNotBound = "Not bound"
    override val identifierEmail = "email"
    override val identifierPhone = "phone"
    override val removeIdentifier = "Remove"
    override val identifiersHint = "Add a new email via the Element Web client or by inviting an administrator"
    override val pinLock = "App PIN lock"
    override val pinEnabledState = "Enabled · change or disable"
    override val pinDisabledState = "Disabled · set a PIN"
    override val changePinTitle = "Change PIN"
    override val setPinTitle = "Set PIN"
    override val currentPinLabel = "Current PIN"
    override val pinDigitsLabel = "PIN (4 digits)"
    override val repeatPinLabel = "Repeat PIN"
    override val changePinButton = "Change"
    override val enablePinButton = "Enable"
    override val disablePinButton = "Disable"
    override val sessionsTitle = "Sessions and keys"
    override val sessionsDesc = "Verification, sign-out from devices, export and import of keys"
    override val keyBackupEnabled = "Key backup enabled"
    override val keyBackupDisabled = "Key backup not active"
    override val keyBackupNotActive = "Enable key backup in Element to carry over history."
    override fun keyBackupVersion(version: String) = "Version: $version. History is decrypted automatically."
    override val micLabel = "Microphone"
    override val cameraLabel = "Camera"
    override val devicesNotFound = "No devices found"
    override val proxyNoneLabel = "None"
    override val proxyTypeHttp = "HTTP"
    override val proxyTypeSocks = "SOCKS5"
    override val proxyHost = "Host"
    override val proxyPort = "Port"
    override val proxyLogin = "Login (optional)"
    override val proxyPassword = "Password (optional)"
    override val proxyHint = "All Matrix traffic (including background sync) goes through the proxy. Applied after app restart."
    override val proxySaveWithoutChanges = "Save (no changes)"
    override val accountModeLabel = "Account mode (server)"
    override val accountModeOff = "Off"
    override val keywordsTitle = "Keywords"
    override val removeKeywordContentDesc = "Remove keyword"
    override val newKeywordPlaceholder = "New keyword"
    override val addKeyword = "Add"
    override val keywordNotifyHint = "Messages with a keyword notify even in rooms without sound."
    override val pushRulesServerTitle = "Notification rules (server)"
    override val pushRulesToggleHide = "hide"
    override val pushRulesToggleShow = "show"
    override val pushRulesToggleHint = "Rules (toggle = enabled):"
    override val pushersHint = "Pushers (where notifications are delivered):"
    override val ruleNoNotifySuffix = " (no notification)"
    override val defaultDeviceLabel = "Default"
    override val deviceLabel = "Device"
    override fun deviceLabel(id: String) = "Device $id"
    override val logsPrepared = "Logs prepared"
    override val shareLogs = "Share logs (for bug reports)"
    override val clientDesc = "Matrix client on Kotlin Multiplatform"
    override val deactivateAction = "Deactivate account"
    override val deactivateDesc = "Permanently deletes the account on the server."

    override val chatTitleFallback = "Chat"
    override val peerFallback = "Peer"
    override val micNoAccessRecording = "No microphone access — recording is unavailable"
    override val micNoAccessBroadcast = "No microphone access — broadcasting is unavailable"
    override val micNoAccessCall = "No microphone access — calling is unavailable"
    override val locationFailed = "Could not determine location"
    override val liveLocationUnavailable = "Live location is unavailable on this device"
    override val sendVideoTitle = "Send video?"
    override val videoRecordedHint = "The video has been recorded. Preview it before sending."
    override val preview = "Preview"
    override fun callStartFailed(message: String) = "Could not start the call: $message"
    override val allParticipantsVerified = "All participants are verified"
    override val someParticipantsUnverified = "Some participants are unverified"
    override val encryptionEnabled = "Encryption is on"
    override val typingOne = "typing…"
    override val typingMany = "are typing…"
    override val presenceOnline = "online"
    override val presenceJustNow = "last seen just now"
    override fun presenceMinutesAgo(minutes: Long) = "last seen $minutes min ago"
    override fun presenceHoursAgo(hours: Long) = "last seen $hours h ago"
    override val presenceOffline = "offline"
    override val audioCall = "Audio call"
    override val videoCall = "Video call"
    override val more = "More"
    override val attachments = "Attachments"
    override val pinned = "Pinned"
    override val hidePinned = "Hide pinned"
    override val screenShare = "Share screen"
    override val screenShareUnavailable = "Screen sharing is unavailable on this device"
    override val screenShareDenied = "Screen capture permission was not granted"
    override val groupCallElementCall = "Group call (Element Call)"
    override val groupCallNative = "Group call (native)"
    override val searchInChat = "Search in chat"
    override val closeSearch = "Close search"
    override val roomSettings = "Room settings"
    override val inviteUser = "Invite user"
    override val loadEarlier = "Load earlier"
    override val newPoll = "New poll"
    override val pollQuestion = "Question"
    override fun pollOption(index: Int) = "Option $index"
    override val addOption = "Add option"
    override val needQuestionAndOptions = "A question and at least 2 options are required"
    override val whatToShare = "What to share?"
    override fun screenN(id: Long) = "Screen $id"
    override val editMessage = "Edit message"
    override val deleteMessageTitle = "Delete message?"
    override val deleteMessageDesc = "This deletes the message for room members if the server allows redaction."
    override val leaveRoomTitle = "Delete chat?"
    override val leaveRoomBody = "You will leave the room. It will disappear from the chat list."
    override val stickerPacksNotFound = "No sticker packs found. Packs come from rooms with im.ponies.room_emotes (MSC2545)."
    override val addPackEllipsis = "Add pack…"
    override val managePacks = "Manage packs"
    override val sendFileAsSticker = "Send file as sticker"
    override val addPackTitle = "Add pack"
    override val addPackLabel = "matrix.to link, #alias:server or !roomId:server"
    override val addAction = "Add"
    override val packsNotSubscribed = "You are not subscribed to any room packs"
    override val deletePack = "Delete pack"
    override val reportMessageTitle = "Report message"
    override val reportReasonLabel = "Reason (optional)"
    override val forwardTo = "Forward to…"
    override val deleteMessagesTitle = "Delete messages?"
    override fun deleteMessagesBody(count: Int) =
        "Messages to delete: $count. This deletes them for room members if the server allows redaction."
    override val liveLocationTitle = "Live location"
    override val liveLocationPrompt = "Your location will be broadcast to the room in real time. Choose a duration:"
    override val duration15m = "15 minutes"
    override val duration1h = "1 hour"
    override val duration8h = "8 hours"
    override val verifyDeviceTitle = "Device verification"
    override val verifyCompareEmoji = "Compare the emoji with the other device. They must match:"
    override fun verifyCode(code: String) = "Code: $code"
    override val verifyWaiting = "Waiting for the other device… It must confirm the verification request."
    override val verifyMatch = "They match"
    override val verifyNoMatch = "They do not match"
    override val verifiedTitle = "Device verified"
    override val verifiedDesc = "Sessions are confirmed. Encrypted chat keys will be available to both devices."
    override val done = "Done"
    override val editedShort = "(edited)"
    override val messageDeleted = "Message deleted"
    override val pollUnavailable = "Poll is unavailable"
    override val keyVerificationRequest = "Key verification request"
    override val deviceUnknown = "unknown"
    override val elementVerificationHint = "Element cancels verification requests from chat — verify this session via Settings → Sessions in Element"
    override val playVideo = "Play video"
    override fun audioUnavailable(body: String) = "Audio: $body · playback is unavailable"
    override fun threadReply(count: Int) = "💬 In thread: $count"
    override val select = "Select"
    override val forward = "Forward"
    override val reply = "Reply"
    override val openThread = "Open thread"
    override val replyInThread = "Reply in thread"
    override val pin = "Pin"
    override val unpin = "Unpin"
    override val edit = "Edit"
    override val endPoll = "End poll"
    override val report = "Report"
    override val selected = "Selected"
    override val notSelected = "Not selected"
    override val noAttachmentsInHistory = "No attachments in the loaded history"
    override fun roomCallOngoing(participants: Int) = "A call is in progress in this room ($participants)"
    override val join = "Join"
    override val joinAction = "Join"
    override val unknownReason = "unknown reason"
    override fun pinnedCount(count: Int) = "Pinned: $count"
    override fun selectedCount(count: Int) = "Selected: $count"
    override val chatListLoading = "Loading chat list…"
    override fun replyLabel(name: String) = "Reply: $name"
    override fun voiceMessageDraft(seconds: Int) =
        "● Voice ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    override val cancelRecording = "Cancel recording"
    override val sendVoice = "Send voice message"
    override val emoji = "Emoji"
    override val messagePlaceholder = "Message..."
    override val attach = "Attach"
    override val file = "File"
    override val location = "Location"
    override val liveLocation = "Live location"
    override val activeBroadcasts = "Active broadcasts"
    override val voiceBroadcast = "Voice broadcast"
    override val video = "Video"
    override val sticker = "Sticker"
    override val poll = "Poll"
    override val voiceMessage = "Voice message"
    override val newMessages = "New messages"
    override val map = "Map"
    override val broadcastEnded = "Ended"
    override val broadcastStopped = "Broadcast stopped"
    override fun broadcastRemaining(time: String) = "Remaining: $time"
    override val broadcastActive = "Broadcast is live"
    override val stop = "Stop"
    override val sendLocationTitle = "Send location"
    override val gpsUnavailable = "GPS is unavailable — enter coordinates manually"
    override fun accuracyLabel(meters: Int) = " (±$meters m)"
    override val latitudeLabel = "Latitude (-90…90)"
    override val longitudeLabel = "Longitude (-180…180)"
    override val whoBroadcasting = "Who is broadcasting now"
    override val noActiveBroadcasts = "No active broadcasts"
    override val broadcastActiveLower = "broadcast is live"
    override fun remainingHoursMinutes(hours: Long, minutes: Long) = "${hours}h ${minutes}m remaining"
    override fun remainingMinutes(minutes: Long) = "$minutes min remaining"
    override val remainingLessMinute = "less than a minute remaining"
    override val botChip = "BOT"
    override val pause = "Pause"
    override val play = "Play"
    override fun chunkCount(count: Int): String = if (count == 1) "1 chunk" else "$count chunks"
    override val broadcastFinished = "Broadcast ended"
    override fun loadingChunk(index: Int, total: Int) = "Loading chunk $index/$total…"
    override fun chunkLabel(index: Int, total: Int) = "Chunk $index/$total"
    override val waitingAudio = "Waiting for audio…"
    override val noRecordings = "No recordings"
    override val recordingInProgress = "Broadcast is being recorded"
    override fun broadcastOngoing(countLabel: String) = "Broadcasting · $countLabel"

    override val selectChatPlaceholder = "Select a chat on the left"
    override val callWidgetSessionError = "Failed to load session data"
    override val callWidgetLoginRequired = "You need to sign in to start a call"
    override val widgets = "Widgets"
    override val noWidgets = "This room has no widgets"
    override val widgetsLoadFailed = "Failed to load the room widgets"
    override val deepLinkJoinTitle = "Join room?"
    override val deepLinkOpenTitle = "Open Matrix link?"
    override val deepLinkOpen = "Open"
    override val deepLinkJoin = "Join"
    override val deepLinkResolving = "Processing link…"
    override val deepLinkError = "Failed to process the link"
    override fun deepLinkJoinMessage(target: String) = "Join room $target?"
    override fun deepLinkOpenMessage(target: String) = "Open $target in MatrixTalk?"
    override fun deepLinkUserMessage(userId: String) = "Open a direct chat with $userId?"

    override val channelCalls = "Calls"
    override val channelCallsDesc = "Incoming call notifications"
    override val channelMessages = "Messages"
    override val channelMessagesDesc = "New message notifications"
    override val channelSync = "Synchronization"
    override val channelSyncDesc = "Matrix background sync"
    override val actionReply = "Reply"
    override val actionMarkRead = "Mark as read"
    override val trayOpen = "Open MatrixTalk"
    override val trayExit = "Exit"
    override val trayTooltip = "MatrixTalk"
    override val desktopNotificationReplyHint = "Open the app to reply"

    override val authRegisterTitle = "Create account"
    override val authRegisterSubmit = "Create account"
    override val authRegisterExternal = "Open registration in the browser"
    override val authConfirmPasswordLabel = "Repeat password"
    override val authPasswordsDoNotMatch = "Passwords do not match"
    override val authUsernameTaken = "This username is taken"
    override val authUsernameAvailable = "Username is available"
    override val authEmailLabel = "Email"
    override val authEmailOptionalLabel = "Email (if the server requires verification)"
    override val authUiaTitle = "The server requires an extra confirmation"
    override val authTermsTitle = "Server terms"
    override val authTermsAccept = "I accept the terms"
    override val authTermsContinue = "Accept and continue"
    override val authRegistrationTokenLabel = "Registration token"
    override val authRegistrationTokenSubmit = "Submit token"
    override val authEmailSentHint = "The email was sent. Follow the link in it, then press the button below."
    override val authEmailConfirmDone = "I confirmed my email"
    override val authEmailResend = "Send the email again"
    override val authRecaptchaHint = "The server requires reCAPTCHA. Open the page in the browser, complete it and press \"Check again\"."
    override val authOpenInBrowser = "Open in browser"
    override val authCheckAgain = "Check again"
    override val authContinueInBrowser = "Continue in browser"
    override val authFallbackHint = "This step cannot be done in the app yet. You can open the server page in a browser and come back here."
    override val authForgotPassword = "Forgot password?"
    override val authResetTitle = "Reset password"
    override val authResetEmailHint = "Enter the email linked to the account"
    override val authSendResetEmail = "Send email"
    override val authResetEmailSent = "The email was sent. Follow the link in it and set a new password below."
    override val authNewPasswordLabel = "New password"
    override val authResetSubmit = "Reset password"
    override val authResetSuccess = "The password was changed. Sign in with the new one."
    override val authResetEmailNotVerified = "The email is not verified yet. Follow the link in the email and try again."
    override val authSsoLogin = "Sign in with SSO"
    override val authSsoChooseProvider = "Choose a provider"
    override val authSsoUnavailable = "The server does not support SSO"
    override val authSsoError = "SSO sign-in could not be completed"
    override val authSsoWaitingBrowser = "Sign in in the browser, then return to the app"
    override val authRegisterDisabled = "The server has disabled registration"
    override val authBackToLogin = "Back to sign-in"
    override val authStepDummyHint = "Confirming with the server…"
    override val authEmailRequired = "Enter an email"
    override val loginFieldsRequired = "Enter username and password"
    override val urlPreviewsSetting = "Link previews"
    override val urlPreviewsSettingDesc = "Links from messages are sent to your homeserver to fetch their title and image. When off, links never leave the device."
    override fun authUnknownStage(stage: String) = "The server requires an unsupported step: $stage"

    override val errorUnknown = "unknown error"
    override val refresh = "Refresh"
    override val gotIt = "Got it"
    override val copy = "Copy"
    override val copied = "Copied"
    override val loadingShort = "Loading…"
    override val settingUp = "Setting up…"
    override val confirm = "Confirm"
    override val enableAction = "Enable"
    override val today = "Today"
    override val yesterday = "Yesterday"
    override fun monthName(monthNumber: Int) = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    ).getOrElse(monthNumber - 1) { "" }
    override fun weekdayName(isoDayNumber: Int) = listOf(
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    ).getOrElse(isoDayNumber - 1) { "" }

    override val reactionSearchPlaceholder = "Search reactions"
    override val reactionFrequent = "Frequently used"
    override val reactionCustomEmoji = "Custom emoji"
    override val nothingFound = "Nothing found"

    override val devicesTitle = "Devices"
    override val renameDeviceTitle = "Rename device"
    override val deviceNameLabel = "Device name"
    override val deleteDeviceTitle = "Delete device?"
    override fun deleteDeviceBody(deviceName: String) =
        "Session “$deviceName” will be ended and its encryption keys will be unavailable."
    override val confirmationTitle = "Confirmation"
    override val accountPasswordLabel = "Account password"
    override val backupEnabledTitle = "Key backup enabled"
    override val backupRecoveryKeyWarning =
        "Save the recovery key — without it you cannot restore encrypted chat history on a new device. The key will not be shown again."
    override val savedAction = "Saved"
    override val verificationCancelledTitle = "Verification cancelled"
    override val verificationCancelledFallback = "Verification was not completed"
    override val thisSession = "This session"
    override val trustVerifiedCrossSigned = "Verified (cross-signed)"
    override val trustUnverifiedRecovery = "Not verified — confirm it with the recovery key"
    override val trustUnknown = "Trust status unknown"
    override val recoveryKeyLabel = "Recovery key"
    override val keysExportImportTitle = "Export and import keys"
    override val keysExportImportDesc = "A file with history decryption keys (Element format). Keep it in a safe place."
    override val passphraseLabel = "Passphrase"
    override val exportAction = "Export"
    override val importAction = "Import"
    override val keyBackupSectionTitle = "Key backup"
    override fun keyBackupActive(version: String) = "Active (version $version)"
    override val keyBackupNotConfigured = "Not configured — chat history is unavailable on new devices"
    override val thisDeviceLower = "this device"
    override val renameAction = "Rename"
    override val verifyAction = "Verify"
    override val inactiveMoreMonth = "inactive for over a month"
    override fun activeDaysAgo(days: Int) = "active $days days ago"
    override fun activeToday(time: String) = "active today, $time"
    override val sessionVerified = "Session verified"
    override val verificationErrorPrefix = "Verification error"
    override val failedToLoadDevices = "Failed to load devices"
    override val tokenInvalid = "The session is invalid (the server revoked the token). Sign out and sign in again."
    override val failedToSetupBackup = "Failed to set up key backup"
    override val keysExported = "Keys exported. Keep the file in a safe place."
    override val exportErrorPrefix = "Export error"
    override fun importedSessions(count: Int) = "Sessions imported: $count"
    override val importErrorPrefix = "Import error"
    override val failedToReadFile = "Failed to read the file"
    override val failedToStartVerification = "Failed to start verification"
    override val renameErrorPrefix = "Rename error"
    override val failedToDeleteDevice = "Failed to delete the device"

    override val roomSettingsTitle = "Room settings"
    override val reportReasonHint = "Reason (optional)"
    override val encryptionOff = "Unencrypted"
    override val membersShort = "members"
    override val roomNameLabel = "Name"
    override val roomTopicLabel = "Topic"
    override val addTopicHint = "Add a topic"
    override val notificationAllMessages = "All messages"
    override val notificationMentionsOnly = "Mentions only"
    override val notificationMute = "Muted"
    override val roomLinkLabel = "Room link"
    override val copyMatrixTo = "Copy matrix.to"
    override val filesAndMedia = "Files and media"
    override val filesAndMediaDesc = "Media and files in this room"
    override val mediaTab = "Media"
    override val filesTab = "Files"
    override val noAttachmentsYet = "No attachments yet"
    override val fileDownloadComingSoon = "File downloads in this panel are coming soon"
    override val failedToLoadAttachments = "Failed to load attachments"
    override val failedToLoadMoreAttachments = "Failed to load more attachments"
    override val proxySavedRestart = "Proxy saved — will apply after restarting the app"
    override val failedToLoadNotificationSettings = "Failed to load notification settings"
    override val failedToLoadProxySettings = "Failed to load proxy settings"
    override val failedToLoadLinkPreviewSetting = "Failed to load link preview setting"
    override val failedToSaveAudioInput = "Failed to save audio input device"
    override val failedToSaveCamera = "Failed to save camera"
    override val failedToSaveTheme = "Failed to save theme"
    override val failedToSavePalette = "Failed to save palette"
    override val failedToSaveLanguage = "Failed to save language"
    override val failedToSaveFlag = "Failed to save flag"
    override val failedToSaveProxy = "Failed to save proxy"
    override val failedToLoadPushRules = "Failed to load notification rules"
    override val failedToChangeNotificationSettings = "Failed to change notification settings"
    override val failedToLogoutTryAgain = "Failed to log out. Please try again"
    override val failedToDeactivateTryAgain = "Failed to deactivate account. Please try again"
    override val failedToChangePasswordTryAgain = "Failed to change password. Please try again"
    override val passwordChanged = "Password changed"
    override val failedToLoadLinkedAddresses = "Failed to load linked addresses"
    override val failedToUnlinkAddress = "Failed to unlink address"
    override val failedToSaveNotificationSettings = "Failed to save notification settings"
    override val failedToSaveLinkPreviewSetting = "Failed to save link preview setting"
    override val failedToSaveName = "Failed to save name"
    override val statusUpdated = "Status updated"
    override val failedToSaveStatusPrefix = "Failed to save status"
    override val exportChatLabel = "Export chat history"
    override val exportChatDesc = "Save the room history to a file"
    override fun participantsWithCount(count: Int) = "Participants ($count)"
    override val searchMembersPlaceholder = "Search members"
    override val noMembersFound = "No one found"
    override val leaveRoomAction = "Leave room"
    override val roomNameDialog = "Room name"
    override val reportUserTitle = "Report user"
    override val exportHistoryHint = "All available room history will be exported"
    override val leaveRoomConfirmText = "You will leave the room and remove it from the chat list."
    override val leaveAction = "Leave"
    override fun editFieldDesc(label: String) = "Edit $label"
    override fun youWithId(id: String) = "You · $id"
    override val roleAdmin = "Admin"
    override val roleModerator = "Moderator"
    override val roleMember = "Member"
    override fun powerLevelLabel(level: Int) = "Power level: $level"
    override val unbanAction = "Unban"
    override val banAction = "Ban"
    override val kickAction = "Kick from room"
    override val unignoreAction = "Unignore"
    override val ignoreAction = "Ignore"
    override val changePowerLevel = "Change power level"
    override val failedToIgnoreUser = "Failed to ignore the user"
    override val userIgnored = "User ignored"
    override val failedToUnignoreUser = "Failed to unignore the user"
    override val userUnignored = "User unignored"
    override val failedToSendReport = "Failed to send the report"
    override val reportSent = "Report sent"
    override val failedToEndPoll = "Failed to end the poll"
    override val pollEnded = "Poll ended"
    override val linkCopied = "Link copied"
    override val failedToRenameRoom = "Failed to rename the room"
    override val roomNameSaved = "Name saved"
    override val failedToSaveTopic = "Failed to save the topic"
    override val topicSaved = "Topic saved"
    override val failedToUploadAvatar = "Failed to upload the avatar"
    override val avatarUpdated = "Avatar updated"
    override val failedToChangeNotifications = "Failed to change notifications"
    override val failedToInviteUser = "Failed to invite the user"
    override val invitationSent = "Invitation sent"
    override val failedToKickMember = "Failed to kick the member"
    override val memberKicked = "Member kicked"
    override val failedToBanMember = "Failed to ban the member"
    override val memberBanned = "Member banned"
    override val failedToUnbanMember = "Failed to unban the member"
    override val memberUnbanned = "Member unbanned"
    override val failedToChangePermissions = "Failed to change permissions"
    override val permissionsUpdated = "Permissions updated"
    override val failedToLeaveRoom = "Failed to leave the room"
    override val failedToExportChat = "Failed to export the chat"
    override val exportReady = "Export ready"

    override val bridgesRunningTitle = "Running bridges"
    override val bridgesTitle = "Bridges"
    override val bridgesNoneRunning = "No bridges found in your account. Set them up below — rooms will appear here automatically."
    override fun bridgeRunningLine(network: String, count: Int, configured: Boolean) =
        "• $network — $count rooms${if (configured) "  ✓ configured" else ""}"
    override val bridgesConnectTitle = "Connect external messengers"
    override val bridgesConnectDesc = "Bridges run on your Matrix homeserver. The app shows setup instructions and status."
    override fun bridgeSetupTitle(name: String) = "Set up $name"
    override fun bridgeImageHint(image: String) = "Ready image: ghcr.io/sergej19882906/matrixtalk-$image"
    override val bridgesConfigureAction = "Set up"
    override fun bridgeCategory(id: String) = when (id) {
        "messengers" -> "Messengers"
        "networks" -> "Networks and protocols"
        "integrations" -> "Integrations and automation"
        else -> id
    }
    override fun bridgeSummary(id: String) = when (id) {
        "telegram" -> "Personal chats, groups and Telegram channels via Matrix."
        "whatsapp" -> "Sync WhatsApp with Matrix rooms."
        "signal" -> "Connect Signal as a linked device."
        "meta" -> "Facebook Messenger and Instagram Direct in Matrix."
        "gmessages" -> "SMS/RCS from an Android device as a second device."
        "discord" -> "Discord channels and servers: two-way messages."
        "slack" -> "Slack workspaces and direct messages."
        "irc" -> "IRC channels and private chats: every channel becomes a room."
        "xmpp" -> "Jabber/XMPP conferences and contacts."
        "email" -> "Email conversations as Matrix chats."
        "hookshot" -> "Commit, issue, PR and webhook notifications in rooms."
        "rss" -> "Feed news arrives as room messages."
        else -> ""
    }
    override fun bridgeSetup(id: String) = when (id) {
        "telegram" -> "Run mautrix-telegram on your homeserver and open the login link in its bridge room."
        "whatsapp" -> "Run mautrix-whatsapp, then scan the QR code in the bridge room."
        "signal" -> "Run mautrix-signal and finish linking the device following the bridge service instructions."
        "meta" -> "Run mautrix-meta and sign in to your Meta account through the bridge room."
        "gmessages" -> "Run mautrix-gmessages and link the phone via the QR code in the bridge room."
        "discord" -> "Run mautrix-discord, add the bot to your Discord server and link channels in rooms."
        "slack" -> "Run mautrix-slack and complete OAuth sign-in in the bridge room."
        "irc" -> "Run heisenbridge, then message its bot with the command to connect to an IRC network."
        "xmpp" -> "Run biboumi (or matrix-xmpp-bridge) on your homeserver and add a JID in the bridge room."
        "email" -> "Run mautrix-email and enter your mail account in the bridge room."
        "hookshot" -> "Run matrix-hookshot and connect repositories via its room commands (help — !hookshot)."
        "rss" -> "Run mautrix-rss and add the feed URL with the bot command in the room."
        else -> ""
    }

    override val spaceFallback = "Space"
    override val copyLinkDesc = "Copy link"
    override val manageAction = "Manage"
    override val retryLoad = "Retry loading"
    override fun spaceSummary(members: Int, loadedRooms: Int) =
        "$members members · rooms loaded: $loadedRooms"
    override fun subspacesCount(count: Int) = "Subspaces ($count)"
    override fun roomsCount(count: Int) = "Rooms ($count)"
    override val noRoomsInSpace = "This space has no rooms yet"
    override val addRoomAction = "Add room"
    override val leaveSpaceAction = "Leave space"
    override val spaceLinkUnavailable = "Link unavailable: the space has no public address."
    override val spaceLinkCopiedHint = "The link was copied to the clipboard when you tapped the icon above"
    override val noTopic = "No topic"
    override fun roomMembersRule(members: Int, rule: String) = "$members members · $rule"
    override val roomTypeUnknown = "The server did not determine the room type."
    override val joiningAction = "Joining…"
    override fun leaveSpaceConfirm(name: String) = "Leave “$name”?"
    override fun leaveSpaceBody(name: String) =
        "Leave “$name”? The space's rooms will stay in the chat list."
    override val noSuitableRooms = "No suitable rooms — all are already added"
    override val recommendedLabel = "recommended"
    override val moveUpDesc = "Move up"
    override val moveDownDesc = "Move down"
    override val removeRecommendationDesc = "Remove recommendation"
    override val recommendDesc = "Recommend"
    override val removeLinkDesc = "Remove link"
    override val spaceChildrenTitle = "Space"
    override val spaceNoRooms = "This space has no rooms yet"
    override fun membersCount(count: Int) = "$count members"
    override val roomCatalogSearchPlaceholder = "Search the server directory…"
    override val roomsNotFound = "No rooms found"
    override val spacesEmpty = "No spaces"
    override val spacesEmptyHint = "Spaces are created in Element and appear here automatically."
    override fun spacesLoaded(count: Int) = "Loaded: $count"
    override val failedToLoadRooms = "Failed to load rooms"
    override val failedToLoadSpaces = "Failed to load spaces"
    override val failedToLeave = "Failed to leave"
    override val failedToLoadSpace = "Failed to load the space"
    override val failedToJoin = "Failed to join"
    override val failedToChangeOrder = "Failed to change the order"
    override val failedToChangeStatus = "Failed to change the status"
    override val failedToRemoveLink = "Failed to remove the link"
    override val failedToAddRoom = "Failed to add the room"
    override val failedToLoadCatalog = "Failed to load the room directory"

    override val threadTitle = "Thread"
    override val threadReplyPlaceholder = "Reply in thread..."
    override val originalMessage = "Original message"
    override val loadingOriginalMessage = "Loading the original message…"
    override val originalMessageUnavailable = "The original message is unavailable"
    override fun threadLoadedReplies(count: Int) =
        "Replies loaded: $count. Earlier replies may be missing."
    override val deleteMessageConfirm = "The message will be deleted for room members if the server allows it."
    override val failedToLoadReplies = "Failed to load replies"
    override val failedToLoadPinnedMessages = "Failed to load pinned messages"
    override val failedToLoadReadReceipts = "Failed to load read receipts"
    override val failedToLoadOriginal = "Failed to load the original message"
    override val failedToSendReply = "Failed to send the reply"
    override val reactionError = "Reaction error"
    override val failedToChangePin = "Failed to change the pin"
    override val editError = "Edit error"
    override val deleteError = "Delete error"
    override val voteError = "Vote error"
    override val failedToOpenAttachment = "Failed to open the attachment"
    override val fileUnavailable = "File unavailable"
    override val failedToPlayAudio = "Failed to play the audio"

    override val callIncomingVideo = "Incoming video call"
    override val callIncomingAudio = "Incoming audio call"
    override val callOutgoing = "Calling..."
    override fun screenShareWithDuration(duration: String) = "Screen sharing · $duration"
    override val callSwitchCamera = "Switch camera"
    override val callSpeaker = "Speaker"
    override val callEnd = "End call"
    override val callEndDesc = "End call"
    override val groupCallConnecting = "Connecting..."
    override val groupCallReconnecting = "Reconnecting..."
    override val groupCallInterrupted = "Call interrupted"
    override val groupCallTitle = "Group call"
    override val groupCallEmpty = "No one is in the call yet"
    override val incomingGroupCallTitle = "Incoming group call"
    override val outgoingVideoCall = "Outgoing video call"
    override val outgoingVoiceCall = "Outgoing voice call"
    override val incomingVoiceCall = "Incoming voice call"
    override val callErrorPrefix = "Error"
    override val callConnectionFailed = "Connection failed"
    override val groupCallConnectionLost = "Connection to the call server was lost"
    override val callYou = "You"
    override val screenCaptureNoPermission = "No screen capture permission"
    override val failedToStartScreenShare = "Failed to start screen sharing"
    override val failedToInitAudio = "Failed to initialize audio"
    override val elementCallWebClient = "Element Call — web client"
    override val cameraFrontSuffix = " (front)"
    override val cameraBackSuffix = " (rear)"

    override val pushStatusActive = "Push registered with the server (ntfy)"
    override val pushStatusPending = "Push registration is awaiting server confirmation"
    override fun pushStatusFailed(reason: String) = "Push registration error: $reason"
    override val pushStatusDisabled = "Notifications disabled"
    override val pushStatusUnavailable = "Instant push is not configured; background check with Android restrictions"
    override val keyExportChooser = "Export keys"
    override val voiceBroadcastChannel = "Voice broadcast"
    override val voiceBroadcastOngoingTitle = "Voice broadcast in progress"
    override val voiceBroadcastOngoingText = "Your broadcast is being recorded and sent to participants"
    override val liveLocationChannel = "Live location"
    override val liveLocationOngoingText = "Your location is being shared with room members"
    override val liveLocationActiveTitle = "Live location active"
    override val groupCallsChannel = "Group calls"
    override val groupCallOngoingTitle = "Group call in progress"
    override val screenShareChannel = "Screen sharing"
    override val screenShareOngoingTitle = "Screen sharing in progress"
    override val personalCall = "Direct call"
    override val filePickerTitle = "Choose file"
    override val fileFilterName = "Allowed files"
    override val saveFileTitle = "Save file"

    override val pollEndedShort = "ended"
    override fun pollVotes(voters: Int) = "Votes: $voters"
    override val pollResultsHidden = " · results are hidden until the poll ends"
    override val pollFallbackVoted = "[FALLBACK] Voted in a poll"
    override val pollEndedMessage = "Poll ended"
    override val pollFallbackEnded = "[FALLBACK] Poll ended"

    override val lockLoading = "Loading lock settings…"
    override fun lockRetryIn(seconds: Long) = "Try again in $seconds s"
    override val lockCheckingPin = "Checking PIN…"
    override val lockEnterPin = "Enter PIN"
    override val backspaceDesc = "Backspace"
    override val pinMust4Digits = "PIN must contain 4 digits"
    override val enterCurrentPin = "Enter the current PIN"
    override val tooManyAttempts = "Too many attempts. Wait before trying again"
    override val wrongPin = "Wrong PIN"
    override val lockSettingsSaveFailed = "Failed to read or save lock settings. Please try again"
    override val searchAllChatsPlaceholder = "Search all chats…"
    override val searching = "Searching…"
    override val searchFailed = "Search failed"
    override val downloadDesc = "Download"
    override fun avatarDesc(name: String) = "Avatar of $name"

    override fun eventDisplayNameChanged(subject: String, newDisplayName: String?): String =
        if (newDisplayName.isNullOrBlank()) "$subject removed their display name"
        else "$subject changed their display name to “$newDisplayName”"
    override fun eventProfileUpdated(subject: String) = "$subject updated the member profile"
    override fun eventMemberInfoUpdated(sender: String, subject: String) =
        "$sender updated $subject's member info"
    override fun eventJoined(sender: String) = "$sender joined the chat"
    override fun eventAdded(sender: String, subject: String) = "$sender added $subject to the chat"
    override fun eventInvited(sender: String, subject: String) = "$sender invited $subject"
    override fun eventBanned(sender: String, subject: String) = "$sender banned $subject"
    override fun eventLeft(sender: String) = "$sender left the chat"
    override fun eventKicked(sender: String, subject: String) = "$sender kicked $subject"
    override fun eventKnocking(subject: String) = "$subject asks to join the chat"
    override fun eventMembershipChanged(sender: String, subject: String, membership: String) =
        "$sender changed $subject's membership status ($membership)"
    override fun eventTopicChanged(sender: String, topic: String?): String =
        if (topic.isNullOrBlank()) "$sender removed the room topic"
        else "$sender changed the topic: $topic"
    override fun eventNameChanged(sender: String, name: String?): String =
        if (name.isNullOrBlank()) "$sender removed the room name"
        else "$sender changed the name to “$name”"
    override fun eventAvatarChanged(sender: String) = "$sender changed the room avatar"

    override val verificationError = "Verification error"
    override val cancelVerificationError = "Verification cancel error"
    override val failedToLoadMessages = "Failed to load messages"
    override val failedToLoadRoomInfo = "Failed to load room details"
    override val failedToLoadRoomTrust = "Failed to load room trust"
    override val failedToLoadTyping = "Failed to load typing status"
    override val failedToLoadTypingStatus = "Failed to load typing status"
    override val failedToSendTyping = "Failed to send typing status"
    override val specifyUserId = "Enter @user:server"
    override val specifyAliasOrRoomId = "Enter #alias:server or roomId"
    override fun joinedTarget(target: String) = "Joined $target"
    override val leftRoom = "You left the room"
    override val helpCommands = "/me /join #alias /leave /invite @user /kick @user /ban @user [reason] /unban @user"
    override fun unknownCommand(command: String) = "Unknown command: /$command. /help for the list"
    override val fileSendError = "File upload error"
    override val videoSendError = "Video upload error"
    override val stickerSendError = "Sticker send error"
    override val failedToLoadStickerPacks = "Failed to load sticker packs"
    override val failedToLoadPacks = "Failed to load packs"
    override val failedToAddPack = "Failed to add the pack"
    override val packAdded = "Pack added"
    override val failedToRemovePack = "Failed to remove the pack"
    override val packRemoved = "Pack removed"
    override fun deletedCount(count: Int) = "Deleted: $count"
    override val forwardError = "Forward error"
    override fun forwardedCount(count: Int) = "Forwarded: $count"
    override fun attachmentPrefix(body: String) = "[attachment: $body]"
    override val forwarded = "Forwarded"
    override val failedToLoadChatList = "Failed to load the chat list"
    override val failedToStartLiveLocation = "Failed to start live location sharing"
    override val liveLocationStarted = "Live location sharing started"
    override val failedToStopLiveLocation = "Failed to stop live location sharing"
    override val locationSendError = "Location send error"
    override val voiceRecordingStartFailed = "Could not start recording — check the microphone"
    override val recordingNotSaved = "The recording was not saved"
    override val voiceSendError = "Voice message send error"
    override val failedToOpenAudio = "Failed to open audio"
    override val playbackError = "Playback error"
    override val failedToLoadBroadcastChunk = "Failed to load a broadcast chunk"
    override val failedToStartBroadcast = "Failed to start the broadcast"
    override val failedToStopBroadcast = "Failed to stop the broadcast"
    override val failedToOpenFile = "Failed to open the file"
    override val fileOpenError = "File open error"
    override val leaveRoomError = "Error leaving the room"
    override val inviteUserIdPrompt = "Enter a user ID like @user:server"
    override val failedToInvite = "Failed to invite"
    override val failedToCreatePoll = "Failed to create the poll"
    override val failedToVote = "Failed to vote"
    override val failedToSwitchAccount = "Failed to switch account"
    override val failedToDeleteAccount = "Failed to delete the account"
    override val failedToAcceptInvite = "Failed to accept the invitation"
    override val failedToDeclineInvite = "Failed to decline the invitation"
    override val createChatError = "Chat creation error"
    override val joinRoomError = "Error joining the room"
    override val profileNameUpdated = "Profile name updated"
    override val profileNameUpdateError = "Error updating the name"
    override val avatarUploadError = "Avatar upload error"
    override val chatRemoved = "Chat removed from the list"
    override val chatDeleteError = "Error deleting the chat"
    override val failedToChangeFavorite = "Failed to change favorites"
    override val authEnterToken = "Enter user ID and access token"
    override val authTimeout = "The server did not respond within 60 seconds. Check the server address and network connection."
    override val authClientComponentFailed = "Failed to load the Matrix client component. Reinstall the app."
    override val authLoginFailed = "Sign-in failed"

    override val actionErrorPrefix = "Error"
    override fun restoreSessionFailed(detail: String) = "Failed to restore the session: $detail"
    override val loginErrorTitle = "Sign-in error"
    override val loginTokenErrorTitle = "Token sign-in error"
    override val loginSsoErrorTitle = "SSO sign-in error"
    override val syncError = "Sync error"
    override val syncStopped = "Synchronization stopped"
    override val accountNotFound = "Account not found"
    override val accountSessionExpiredLong = "The account session has expired — sign in to it again"
    override val accountActiveUseLogout = "This account is active — use “Sign out”"
    override fun serverDidNotEndSession(code: Int) = "The server did not end the session ($code)"
    override fun sessionExpiredForUser(userId: String) =
        "The session of account $userId has expired. Sign in to it again via “Add account”."
    override val selectedFileEmpty = "The selected file is empty"
    override val invalidStickerUrl = "Invalid sticker URL"
    override val failedToLoadSticker = "Failed to load the sticker"
    override val myStickers = "My stickers"
    override val roomPack = "Room pack"
    override fun packName(stateKey: String) = if (stateKey.isBlank()) roomPack else "Pack $stateKey"
    override val invalidRoomReference = "Enter a matrix.to link, #alias:server or !roomId:server"
    override val notRoomLink = "Not a room reference: expected #alias:server or !roomId:server"
    override val noStickerPacksInRoom = "This room has no sticker packs (im.ponies.room_emotes)"
    override val failedToDetermineHistoryStart = "Failed to determine the start of history"
    override val serverNoHistoryToken = "The server did not return a history token"
    override fun locationPrefix(body: String) = "[location: $body]"
    override fun stickerPrefix(body: String) = "[sticker: $body]"
    override val voiceMessagePrefix = "[voice message]"
    override val pollPrefix = "[poll]"
    override val liveLocationPrefix = "[live location]"
    override fun exportHtmlTitle(roomId: String) = "MatrixTalk — export $roomId"
    override val exportHtmlHeading = "MatrixTalk — chat export"
    override fun exportHtmlRoomLine(roomId: String) = "Room: $roomId"
    override val broadcastAlreadyRunning = "A broadcast is already running in another room"
    override val attachmentFallback = "Attachment"
    override val crossSigningNotConfigured = "Cross-signing is not configured"
    override val verificationMethodUnavailable = "Verification method unavailable"
    override val encryptionKeysUnavailable = "Encryption keys are unavailable in this session"
    override val roomForEventNotFound = "Room for the event not found"
    override val redactionReason = "Removed"
    override val chooseImageFile = "Choose an image file"
    override val tooManyConfirmAttempts = "Too many confirmation attempts"
    override val unsupportedAuthType = "The server requires an unsupported authentication type"
    override val notSignedIn = "Not signed in"
    override val wrongPasswordOrServerRefusal = "Wrong password or server refusal"
    override val sessionExpiredTokenRejected = "Session expired — the server rejected the token (M_UNKNOWN_TOKEN). Sign in again."
    override val failedToRestoreSessionPrefix = "Failed to restore session"
    override val sendErrorPrefix = "Send error"
    override val reactionSendError = "Reaction send error"
    override val loadErrorPrefix = "Load error"
    override val pollTooFewOptions = "At least 2 answer options are required"
    override val voiceBroadcastStarted = "Started a voice broadcast"
    override val voiceBroadcastEnded = "Ended a voice broadcast"
    override val roomUpdatedNewVersion = "Room upgraded — the new room version is open"
    override val encryptionEnabledInRoom = "Encryption is enabled in this room"
    override val replyFallbackMessage = "Message"
    override val localAccountReadFailed = "Failed to read local account data. It is preserved — share the logs (“About”) and restart the app."
    override val localStoreUnreadable = "The local account store cannot be read; migration will be retried on the next launch"
    override val failedToMoveLocalAccount = "Failed to move the local account data"
    override val invalidPassphraseOrFile = "Invalid passphrase or corrupted file"
    override val sessionExpiredFragment = "Session expired"
}

/** Belarusian UI strings (machine-assisted translation of the Russian locale). */
object ByStrings : AppStrings {
    override val languageName = "Беларуская"
    override val back = "Назад"
    override val cancel = "Отмена"
    override val save = "Захаваць"
    override val delete = "Выдаліць"
    override val close = "Закрыць"
    override val retry = "Паўтарыць"
    override val open = "Адкрыць"
    override val send = "Адправіць"
    override val create = "Стварыць"
    override val invite = "Запрасіць"
    override val accept = "Прыняць"
    override val decline = "Отклоныть"
    override val remove = "Выдаліць"
    override val search = "Пошўк"

    override val loginSubtitleAdd = "Войдыте в іншай аккаунт — бягўчы останется в спыске"
    override val loginSubtitle = "Войдыте в свой аккаунт"
    override val serverLabel = "Сэрвер"
    override val serverPlaceholder = "matrix.org ці ваш сэрвер"
    override val usernameLabel = "Імя карыстальніка"
    override val usernameLabelToken = "Matrix user ID"
    override val usernamePlaceholder = "@username:matrix.org"
    override val passwordLabel = "Пароль"
    override val accessTokenLabel = "Access token"
    override val loginMethodPassword = "Вход по паролю"
    override val loginMethodToken = "Вход по access token"
    override val createAccountViaElement = "Няма аккаунта? Стварыць праз Element Web"
    override val createAccountOnMatrixOrg = "Няма аккаунта? Зарегыстрырўйтесь на matrix.org"
    override val actionAddAccount = "Добавыть аккаунт"
    override val actionLogin = "Войты"

    override val chats = "Чаты"
    override val contacts = "Контакты"
    override val searchMessages = "Пошўк паведамленняў"
    override val searchChats = "Пошўк чатов..."
    override val searchContactsPlaceholder = "Імя ці Matrix ID"
    override val newChat = "Новый чат"
    override val settings = "Налады"
    override val addAccount = "Добавыть аккаунт"
    override val createChat = "Стварыць чат"
    override val spaces = "Пространства"
    override val roomCatalog = "Каталог комнат"
    override val bridges = "Мосты"
    override val logout = "Выйты"
    override val filterAll = "Все"
    override val filterDirect = "Лычные"
    override val filterGroups = "Грўппы"
    override val filterFavorites = "Ызбранные"
    override val filterUnread = "Непрочытанные"
    override val noChats = "Няма чатов"
    override val noChatsInCategory = "В этой категорыы пўсто"
    override val chatsNotFound = "Чаты не найдены"
    override val enterAtLeast2Chars = "Введыте не менее 2 сімвалаў для пошўкў"
    override val contactsNotFound = "Контакты не найдены"
    override val contactSearchFailed = "Не удалось выполныть пошўк"
    override val profile = "Профіль"
    override val displayName = "Display name"
    override val uploadAvatar = "Запампаваць аватар"
    override val leaveChatTitle = "Выдаліць чат?"
    override val leaveAndDelete = "Выйты ы выдаліць"
    override val deleteAccountTitle = "Выдаліць аккаунт?"
    override val createChatTitle = "Стварыць чат"
    override val chatNameOptional = "Названые (необязательно)"
    override val participants = "Участныкы"
    override val participantsPlaceholder = "@user1:server, @user2:server"
    override val enableE2ee = "Включыть сквозное шыфрованые"
    override val needParticipant = "Укажыте мінімўм одного участныка (@user:server)"
    override val accountSessionExpired = "Сессыя ыстекла — войдыте заново"
    override val deleteAccountDescription = "Выдаліць аккаунт"
    override val titleUntitled = "Без названыя"
    override val noMessagesYet = "Няма паведамленняў"
    override val unknownSender = "Неызвестно"
    override val notificationsMuted = "Уведомленыя отключены"
    override val chatActions = "Действыя с чатом"
    override val addToFavorites = "В ызбранное"
    override val removeFromFavorites = "Убрать ыз ызбранного"
    override val markAsRead = "Отметыть прочытанной"
    override val markAsUnread = "Отметыть як непрочытаннўю"
    override val leaveAndDeleteChat = "Выйты ы выдаліць чат"
    override val deleteAccount = "Выдаліць аккаунт"
    override val searchMessagesAction = "Пошўк паведамленняў"
    override val contactsTab = "Контакты"
    override fun bridgeLabel(bridge: String) = "Мост: $bridge"
    override fun invitesCount(count: Int) = "Приглашения: $count"
    override fun leaveChatBody(roomName: String) =
        "Вы выйдете из комнаты «$roomName». Она исчезнет из списка чатов."
    override fun deleteAccountBody(userId: String) =
        "Локальные данные аккаунта $userId — история, ключи шифрования и настройки — будут удалены с этого устройства."

    override val settingsTitle = "Налады"
    override val sectionProfile = "Профіль"
    override val sectionAppearance = "Внешный выд"
    override val sectionNotifications = "Уведомленыя"
    override val sectionSecurity = "Бяспека ы сессыы"
    override val sectionAudioVideo = "Звўк ы выдео"
    override val sectionProxy = "Проксы"
    override val sectionAbout = "О прыложеныы"
    override val sectionAccount = "Аккаунт"
    override val sectionLanguage = "Мова"
    override val sectionExperimental = "Эксперыментальные фўнкцыі"
    override val languageLabel = "Мова ынтерфейса"
    override val languageRussian = "Рўсскый"
    override val languageEnglish = "English"
    override val languageBelarusian = "Беларуская"
    override val displayNameLabel = "Отображаемое імя"
    override val statusLabel = "Статўс (выден іншым)"
    override val themeModeLabel = "Тема оформленыя"
    override val themeSystem = "Як в сыстеме"
    override val themeLight = "Светлая"
    override val themeDark = "Тёмная"
    override val paletteLabel = "Палытра колераў (element-themes)"
    override val notificationsMessages = "Уведомленыя о сообщеныях"
    override val notificationsHintAndroid = "Фоновая праверка новых паведамленняў каждые 15 мынўт (Android)"
    override val notificationsForNewRooms = "Для новых комнат:"
    override val allMessages = "Все"
    override val mentionsOnly = "Упомынаныя"
    override val experimentalNote = "Флагы рыска: отключайте фўнкцыі, калі яны нестабыльны на вашем сэрверы."
    override val flagE2eeCalls = "E2EE-звонкы"
    override val flagE2eeCallsDesc = "Лычные ы грўпповые зашыфрованные звонкы"
    override val flagWidgets = "Выджеты ы Element Call"
    override val flagWidgetsDesc = "Веб-выджеты звонков (включая Element Call)"
    override val flagSso = "SSO / OIDC вход"
    override val flagSsoDesc = "Вход праз едыный провайдер (эксперыментально)"
    override val changeAvatar = "Сменыть аватар"
    override val logoutAccount = "Выйты ыз аккаунта"

    override val deactivateConfirmTitle = "Деактывыровать аккаунт?"
    override val deactivateConfirmBody = "Аккаунт бўдет удалён навсегда. Вы потеряете достўп ко усім комнатах ы не сможете войты пад этым же пользователем. Гэта дзеянне необратымо."
    override val deactivateEraseMessages = "Таксама стереть моы паведамленні"
    override val continueLabel = "Продолжыть"
    override val deactivatePasswordTitle = "Подтвердыте паролем"
    override val deactivatePasswordDesc = "Для выдалення аккаунта введыте пароль."
    override val deactivatePasswordLabel = "Пароль"
    override val deactivateConfirmButton = "Деактывыровать"
    override val changePasswordTitle = "Сменыть пароль"
    override val changePasswordRowTitle = "Сменыть пароль"
    override val changePasswordRowDesc = "Обновыть пароль аккаунта"
    override val newPasswordLabel = "Новый пароль"
    override val currentPasswordLabel = "Текўщый пароль"
    override val logoutAllDevices = "Выйты на усіх устройствах"
    override val identifiersTitle = "Email ы телефон"
    override val identifiersRowTitle = "Email ы телефон"
    override val identifiersRowDesc = "Прывязанные адреса аккаунта"
    override val identifiersNotBound = "Не прывязано"
    override val identifierEmail = "email"
    override val identifierPhone = "телефон"
    override val removeIdentifier = "Выдаліць"
    override val identifiersHint = "Добавленые нового email — праз веб-кліент Element ці запрашэнне адмыныстратора"
    override val pinLock = "Блокыровка прыложеныя PIN"
    override val pinEnabledState = "Включена · змяніць ці отключыть"
    override val pinDisabledState = "Выключена · задать PIN"
    override val changePinTitle = "Змяніць PIN"
    override val setPinTitle = "Задать PIN"
    override val currentPinLabel = "Текўщый PIN"
    override val pinDigitsLabel = "PIN (4 цыфры)"
    override val repeatPinLabel = "Повторыте PIN"
    override val changePinButton = "Змяніць"
    override val enablePinButton = "Включыть"
    override val disablePinButton = "Отключыть"
    override val sessionsTitle = "Сессыы ы ключы"
    override val sessionsDesc = "Верыфыкацыя, выход с прылад, экспарт ы ымпорт ключоў"
    override val keyBackupEnabled = "Резервное копырованые ключоў включено"
    override val keyBackupDisabled = "Резервное копырованые ключоў не актывно"
    override val keyBackupNotActive = "Включыте резервное копырованые в Element, каб переносыть гісторыю."
    override fun keyBackupVersion(version: String) = "Версия: $version. История расшифровывается автоматически."
    override val micLabel = "Мыкрофон"
    override val cameraLabel = "Камера"
    override val devicesNotFound = "Устройства не найдены"
    override val proxyNoneLabel = "Няма"
    override val proxyTypeHttp = "HTTP"
    override val proxyTypeSocks = "SOCKS5"
    override val proxyHost = "Хост"
    override val proxyPort = "Порт"
    override val proxyLogin = "Логын (опцыонально)"
    override val proxyPassword = "Пароль (опцыонально)"
    override val proxyHint = "Весь трафык Matrix (включая фоновўю сынхронызацыю) пойдёт праз проксы. Прыменяется пасля перезапўска прыложеныя."
    override val proxySaveWithoutChanges = "Захаваць (без ызмененый)"
    override val accountModeLabel = "Режым аккаунта (сэрвер)"
    override val accountModeOff = "Выкл."
    override val keywordsTitle = "Ключевые слова"
    override val removeKeywordContentDesc = "Выдаліць ключевое слово"
    override val newKeywordPlaceholder = "Новое ключевое слово"
    override val addKeyword = "Добавыть"
    override val keywordNotifyHint = "Сообщеныя с ключевым словом уведомляют даже в комнатах без звўка."
    override val pushRulesServerTitle = "Правыла уведомленый (сэрвер)"
    override val pushRulesToggleHide = "скрыть"
    override val pushRulesToggleShow = "паказаць"
    override val pushRulesToggleHint = "Правыла (тўмблер = включено):"
    override val pushersHint = "Пўшеры (кўда доставляются уведомленыя):"
    override val ruleNoNotifySuffix = " (без уведомленыя)"
    override val defaultDeviceLabel = "По умолчаныю"
    override val deviceLabel = "Прылада"
    override fun deviceLabel(id: String) = "Устройство $id"
    override val logsPrepared = "Жўрналы подготовлены"
    override val shareLogs = "Поделыться жўрналамы (для баг-репорта)"
    override val clientDesc = "Кліент Matrix на Kotlin Multiplatform"
    override val deactivateAction = "Деактывыровать аккаунт"
    override val deactivateDesc = "Безвозвратно удаляет аккаунт на сэрверы."

    override val chatTitleFallback = "Чат"
    override val peerFallback = "Собеседнык"
    override val micNoAccessRecording = "Няма достўпў к мыкрофонў — запысь невозможна"
    override val micNoAccessBroadcast = "Няма достўпў к мыкрофонў — трансляцыя невозможна"
    override val micNoAccessCall = "Няма достўпў к мыкрофонў — звонок невозможен"
    override val locationFailed = "Не удалось определыть местоположеные"
    override val liveLocationUnavailable = "Live-геолокацыя недостўпна на этом прыладзе"
    override val sendVideoTitle = "Адправіць выдео?"
    override val videoRecordedHint = "Выдео запысано. Просмотрыте яго перад отправкой."
    override val preview = "Просмотреть"
    override fun callStartFailed(message: String) = "Не удалось начать звонок: $message"
    override val allParticipantsVerified = "Все участныкы верыфыцырованы"
    override val someParticipantsUnverified = "Ёсць неверыфыцырованные участныкы"
    override val encryptionEnabled = "Шыфрованые включено"
    override val typingOne = "печатает…"
    override val typingMany = "печатают…"
    override val presenceOnline = "в сеткі"
    override val presenceJustNow = "был(а) толькі што"
    override fun presenceMinutesAgo(minutes: Long) = "был(а) $minutes мин назад"
    override fun presenceHoursAgo(hours: Long) = "был(а) $hours ч назад"
    override val presenceOffline = "не в сеткі"
    override val audioCall = "Аудыо звонок"
    override val videoCall = "Выдео звонок"
    override val more = "Яшчэ"
    override val attachments = "Вложеныя"
    override val pinned = "Закреплённые"
    override val hidePinned = "Скрыть закреплённые"
    override val screenShare = "Демонстрацыя экрана"
    override val screenShareUnavailable = "Демонстрацыя экрана недостўпна на этом прыладзе"
    override val screenShareDenied = "Дазвол на захват экрана не выдано"
    override val groupCallElementCall = "Грўпповой звонок (Element Call)"
    override val groupCallNative = "Грўпповой звонок (натывный)"
    override val searchInChat = "Пошўк в чате"
    override val closeSearch = "Закрыць пошўк"
    override val roomSettings = "Налады комнаты"
    override val inviteUser = "Запрасіць карыстальніка"
    override val loadEarlier = "Запампаваць ранее"
    override val newPoll = "Новый апытанне"
    override val pollQuestion = "Вопрос"
    override fun pollOption(index: Int) = "Вариант $index"
    override val addOption = "Добавыть варыант"
    override val needQuestionAndOptions = "Нўжен вопрос ы мінімўм 2 варыанта"
    override val whatToShare = "Што паказаць?"
    override fun screenN(id: Long) = "Экран $id"
    override val editMessage = "Рэдагаваць паведамленне"
    override val deleteMessageTitle = "Выдаліць паведамленне?"
    override val deleteMessageDesc = "Гэта удалыт паведамленне для участныков комнаты, калі сэрвер разрешает удаленые."
    override val leaveRoomTitle = "Выдаліць чат?"
    override val leaveRoomBody = "Вы выйдете ыз комнаты. Яна ысчезнет ыз спыска чатов."
    override val stickerPacksNotFound = "Стыкер-пакы не найдены. Пакы берўтся ыз комнат с im.ponies.room_emotes (MSC2545)."
    override val addPackEllipsis = "Добавыть пак…"
    override val managePacks = "Управленые пакамы"
    override val sendFileAsSticker = "Адправіць файл як стыкер"
    override val addPackTitle = "Добавыть пак"
    override val addPackLabel = "Спасылка matrix.to, #алыас:сэрвер ці !roomId:сэрвер"
    override val addAction = "Добавыть"
    override val packsNotSubscribed = "Вы не подпысаны на пакы комнат"
    override val deletePack = "Выдаліць пак"
    override val reportMessageTitle = "Пожаловаться на паведамленне"
    override val reportReasonLabel = "Прычына (необязательно)"
    override val forwardTo = "Переслать в…"
    override val deleteMessagesTitle = "Выдаліць паведамленні?"
    override fun deleteMessagesBody(count: Int) =
        "Будет удалено сообщений: $count. Это удалит их для участников комнаты, если сервер разрешает удаление."
    override val liveLocationTitle = "Live-геолокацыя"
    override val liveLocationPrompt = "Ваша геолокацыя бўдет транслыроваться в комнате в реальном времены. Выберыте длытельность:"
    override val duration15m = "15 мынўт"
    override val duration1h = "1 час"
    override val duration8h = "8 часов"
    override val verifyDeviceTitle = "Верыфыкацыя прылады"
    override val verifyCompareEmoji = "Сравныте эмодзі с іншым устройством. Яны должны совпадать:"
    override fun verifyCode(code: String) = "Код: $code"
    override val verifyWaiting = "Чаканне дрўгого прылады… Оно должно подтвердыть запрос на верыфыкацыю."
    override val verifyMatch = "Совпадают"
    override val verifyNoMatch = "Не сўпадаюць"
    override val verifiedTitle = "Прылада верыфыцыровано"
    override val verifiedDesc = "Сессыы подтверждены. Ключы зашыфрованных чатов бўдўт дастўпныя обоым устройствам."
    override val done = "Готово"
    override val editedShort = "(ред.)"
    override val messageDeleted = "Паведамленне выдалена"
    override val pollUnavailable = "Голосованые недостўпно"
    override val keyVerificationRequest = "Запрос верыфыкацыы ключа"
    override val deviceUnknown = "неызвестно"
    override val elementVerificationHint = "Element отменяет запросы верыфыкацыы ыз чата — верыфыцырўйте этў сессыю праз Налады → Сессыы в Element"
    override val playVideo = "Воспроызвесты выдео"
    override fun audioUnavailable(body: String) = "Аудио: $body · воспроизведение недоступно"
    override fun threadReply(count: Int) = "💬 В ветке: $count"
    override val select = "Выбрать"
    override val forward = "Переслать"
    override val reply = "Ответыть"
    override val openThread = "Адкрыць веткў"
    override val replyInThread = "Ответыть в ветке"
    override val pin = "Закрепыть"
    override val unpin = "Открепыть"
    override val edit = "Рэдагаваць"
    override val endPoll = "Завершыть апытанне"
    override val report = "Пожаловаться"
    override val selected = "Выбрано"
    override val notSelected = "Не выбрано"
    override val noAttachmentsInHistory = "В загрўженной гісторыі няма вложеный"
    override fun roomCallOngoing(participants: Int) = "В комнате идёт звонок ($participants)"
    override val join = "Прысоедыныться"
    override val joinAction = "Встўпыть"
    override val unknownReason = "неызвестная прычына"
    override fun pinnedCount(count: Int) = "Закреплённые: $count"
    override fun selectedCount(count: Int) = "Выбрано: $count"
    override val chatListLoading = "Спысок чатов загрўжаецца…"
    override fun replyLabel(name: String) = "Ответ: $name"
    override fun voiceMessageDraft(seconds: Int) =
        "● Голосовое ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    override val cancelRecording = "Отменыть запысь"
    override val sendVoice = "Адправіць голосовое"
    override val emoji = "Эмодзы"
    override val messagePlaceholder = "Паведамленне..."
    override val attach = "Прыкрепыть"
    override val file = "Файл"
    override val location = "Геолокацыя"
    override val liveLocation = "Live-геолокацыя"
    override val activeBroadcasts = "Актывные трансляцыы"
    override val voiceBroadcast = "Голосовая трансляцыя"
    override val video = "Выдео"
    override val sticker = "Стыкер"
    override val poll = "Апытанне"
    override val voiceMessage = "Голосовое паведамленне"
    override val newMessages = "Новые паведамленні"
    override val map = "Карта"
    override val broadcastEnded = "Завершена"
    override val broadcastStopped = "Трансляцыя остановлена"
    override fun broadcastRemaining(time: String) = "Осталось: $time"
    override val broadcastActive = "Трансляцыя актывна"
    override val stop = "Остановыть"
    override val sendLocationTitle = "Адправіць геолокацыю"
    override val gpsUnavailable = "GPS недостўпен — введыте коордынаты врўчнўю"
    override fun accuracyLabel(meters: Int) = " (±$meters м)"
    override val latitudeLabel = "Шырота (-90…90)"
    override val longitudeLabel = "Долгота (-180…180)"
    override val whoBroadcasting = "Кто зараз транслырўет"
    override val noActiveBroadcasts = "Няма актывных трансляцый"
    override val broadcastActiveLower = "трансляцыя актывна"
    override fun remainingHoursMinutes(hours: Long, minutes: Long) = "осталось $hours ч $minutes мин"
    override fun remainingMinutes(minutes: Long) = "осталось $minutes мин"
    override val remainingLessMinute = "осталось меньше мынўты"
    override val botChip = "БОТ"
    override val pause = "Пауза"
    override val play = "Воспроызвесты"
    override fun chunkCount(count: Int): String = when {
        count % 10 == 1 && count % 100 != 11 -> "$count чанк"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "$count чанка"
        else -> "$count чанков"
    }
    override val broadcastFinished = "Трансляцыя завершена"
    override fun loadingChunk(index: Int, total: Int) = "Загрузка чанка $index/$total…"
    override fun chunkLabel(index: Int, total: Int) = "Чанк $index/$total"
    override val waitingAudio = "Чаканне аудыо…"
    override val noRecordings = "Запысей няма"
    override val recordingInProgress = "Ыдёт запысь трансляцыы"
    override fun broadcastOngoing(countLabel: String) = "Трансляция идёт · $countLabel"

    override val selectChatPlaceholder = "Выберыте чат слева"
    override val callWidgetSessionError = "Не удалось запампаваць дадзеныя сессыы"
    override val callWidgetLoginRequired = "Для звонка неабходна войты в аккаунт"
    override val widgets = "Выджеты"
    override val noWidgets = "В этой комнате няма выджетов"
    override val widgetsLoadFailed = "Не удалось запампаваць выджеты комнаты"
    override val deepLinkJoinTitle = "Прысоедыныться к комнате?"
    override val deepLinkOpenTitle = "Адкрыць спасылкў Matrix?"
    override val deepLinkOpen = "Адкрыць"
    override val deepLinkJoin = "Прысоедыныться"
    override val deepLinkResolving = "Апрацоўка спасылкі…"
    override val deepLinkError = "Не удалось апрацаваць спасылкў"
    override fun deepLinkJoinMessage(target: String) = "Присоединиться к комнате $target?"
    override fun deepLinkOpenMessage(target: String) = "Открыть $target в MatrixTalk?"
    override fun deepLinkUserMessage(userId: String) = "Открыть личный чат с $userId?"

    override val channelCalls = "Звонкы"
    override val channelCallsDesc = "Уведомленыя о входящых звонках"
    override val channelMessages = "Сообщеныя"
    override val channelMessagesDesc = "Уведомленыя о новых сообщеныях"
    override val channelSync = "Сінхранізацыя"
    override val channelSyncDesc = "Фоновая сінхранізацыя Matrix"
    override val actionReply = "Ответыть"
    override val actionMarkRead = "Прочытано"
    override val trayOpen = "Адкрыць MatrixTalk"
    override val trayExit = "Выход"
    override val trayTooltip = "MatrixTalk"
    override val desktopNotificationReplyHint = "Откройте прыложеные, каб ответыть"

    override val authRegisterTitle = "Регыстрацыя"
    override val authRegisterSubmit = "Зарегыстрыроваться"
    override val authRegisterExternal = "Адкрыць регыстрацыю в браузере"
    override val authConfirmPasswordLabel = "Повторыте пароль"
    override val authPasswordsDoNotMatch = "Паролы не сўпадаюць"
    override val authUsernameTaken = "Гэта імя ужо занято"
    override val authUsernameAvailable = "Імя свободно"
    override val authEmailLabel = "Email"
    override val authEmailOptionalLabel = "Email (калі сэрвер требўет подтвержденые)"
    override val authUiaTitle = "Сэрвер требўет дополнытельного подтвержденыя"
    override val authTermsTitle = "Условыя сэрвера"
    override val authTermsAccept = "Я прынымаю условыя"
    override val authTermsContinue = "Прыняць ы продолжыть"
    override val authRegistrationTokenLabel = "Такен регыстрацыы"
    override val authRegistrationTokenSubmit = "Адправіць такен"
    override val authEmailSentHint = "Пысьмо адпраўлена. Перейдыте по ссылке ыз пысьма, затем нажмыте кнопкў ныже."
    override val authEmailConfirmDone = "Я подтвердыл(а) email"
    override val authEmailResend = "Адправіць пысьмо яшчэ раз"
    override val authRecaptchaHint = "Сэрвер требўет reCAPTCHA. Откройте страныцў в браузере, подтвердыте яе ы нажмыте «Праверыць снова»."
    override val authOpenInBrowser = "Адкрыць в браузере"
    override val authCheckAgain = "Праверыць снова"
    override val authContinueInBrowser = "Продолжыть в браузере"
    override val authFallbackHint = "Гэты шаг пакўль нельга пройты в прыложеныы. Можна адкрыць страныцў сэрвера в браузере ы вернўться сюда."
    override val authForgotPassword = "Забылы пароль?"
    override val authResetTitle = "Сброс пароля"
    override val authResetEmailHint = "Укажыте email, прывязанный к аккаунтў"
    override val authSendResetEmail = "Адправіць пысьмо"
    override val authResetEmailSent = "Пысьмо адпраўлена. Перейдыте по ссылке ыз пысьма ы задайте новый пароль ныже."
    override val authNewPasswordLabel = "Новый пароль"
    override val authResetSubmit = "Сбросыть пароль"
    override val authResetSuccess = "Пароль ызменён. Войдыте с новым паролем."
    override val authResetEmailNotVerified = "Email яшчэ не подтверждён. Перейдыте по ссылке ыз пысьма ы попробўйте снова."
    override val authSsoLogin = "Войты праз SSO"
    override val authSsoChooseProvider = "Выберыте провайдера"
    override val authSsoUnavailable = "Сэрвер не поддержывает SSO"
    override val authSsoError = "Не удалось завершыть вход праз SSO"
    override val authSsoWaitingBrowser = "Войдыте в браузере, затем вернытесь в прыложеные"
    override val authRegisterDisabled = "Сэрвер закрыл регыстрацыю"
    override val authBackToLogin = "К входў"
    override val authStepDummyHint = "Подтвержденые у сэрвера…"
    override val authEmailRequired = "Укажыте email"
    override val loginFieldsRequired = "Введыте логын ы пароль"
    override val urlPreviewsSetting = "Предпросмотр спасылак"
    override val urlPreviewsSettingDesc = "Ссылкы ыз паведамленняў отправляются на ваш homeserver, каб атрымаць заголовок ы картынкў. Выключено — спасылкі не покыдают прылада."
    override fun authUnknownStage(stage: String) = "Сервер требует неподдерживаемый шаг: $stage"

    override val errorUnknown = "неызвестная ошыбка"
    override val refresh = "Обновыть"
    override val gotIt = "Зразўмела"
    override val copy = "Копыровать"
    override val copied = "Скопыровано"
    override val loadingShort = "Загрўзка…"
    override val settingUp = "Налада…"
    override val confirm = "Пацвердзіць"
    override val enableAction = "Включыть"
    override val today = "Сёння"
    override val yesterday = "Вчера"
    override fun monthName(monthNumber: Int) = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    ).getOrElse(monthNumber - 1) { "" }
    override fun weekdayName(isoDayNumber: Int) = listOf(
        "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    ).getOrElse(isoDayNumber - 1) { "" }

    override val reactionSearchPlaceholder = "Пошўк реакцыы"
    override val reactionFrequent = "Часто ыспользўемые"
    override val reactionCustomEmoji = "Кастомные эмодзі"
    override val nothingFound = "Нычего не найдено"

    override val devicesTitle = "Устройства"
    override val renameDeviceTitle = "Переыменовать прылада"
    override val deviceNameLabel = "Імя прылады"
    override val deleteDeviceTitle = "Выдаліць прылада?"
    override fun deleteDeviceBody(deviceName: String) =
        "Сессия «$deviceName» будет завершена и её ключи шифрования недоступны."
    override val confirmationTitle = "Подтвержденые"
    override val accountPasswordLabel = "Пароль аккаунта"
    override val backupEnabledTitle = "Резервное копырованые включено"
    override val backupRecoveryKeyWarning =
        "Сохраните ключ восстановления — без него нельзя восстановить историю зашифрованных чатов на новом устройстве. Ключ больше не будет показан."
    override val savedAction = "Сохраныл"
    override val verificationCancelledTitle = "Верыфыкацыя отменена"
    override val verificationCancelledFallback = "Верыфыкацыя не была завершена"
    override val thisSession = "Эта сессыя"
    override val trustVerifiedCrossSigned = "Верыфыцырована (кросс-подпысана)"
    override val trustUnverifiedRecovery = "Не верыфыцырована — подтвердыте яе ключом восстановленыя"
    override val trustUnknown = "Статўс доверыя неызвестен"
    override val recoveryKeyLabel = "Ключ восстановленыя"
    override val keysExportImportTitle = "Экспарт ы ымпорт ключоў"
    override val keysExportImportDesc = "Файл с ключамы расшыфровкы гісторыі (формат Element). Храныте в надёжном месцы."
    override val passphraseLabel = "Парольная фраза"
    override val exportAction = "Экспортыровать"
    override val importAction = "Ымпортыровать"
    override val keyBackupSectionTitle = "Резервное копырованые ключоў"
    override fun keyBackupActive(version: String) = "Активно (версия $version)"
    override val keyBackupNotConfigured = "Не настроено — гісторыя чатов недостўпна на новых устройствах"
    override val thisDeviceLower = "гэта прылада"
    override val renameAction = "Переыменовать"
    override val verifyAction = "Верыфыцыровать"
    override val inactiveMoreMonth = "неактывно более месяца"
    override fun activeDaysAgo(days: Int) = "активно $days дн. назад"
    override fun activeToday(time: String) = "активно сегодня, $time"
    override val sessionVerified = "Сессыя верыфыцырована"
    override val verificationErrorPrefix = "Ошыбка верыфыкацыы"
    override val failedToLoadDevices = "Не удалось запампаваць прылады"
    override val tokenInvalid = "Сессыя недействытельна (такен отозван сервером). Выйдыте ыз прыложеныя ы войдыте заново."
    override val failedToSetupBackup = "Не удалось настроыть резервное копырованые"
    override val keysExported = "Ключы экспортырованы. Храныте файл в надёжном месцы."
    override val exportErrorPrefix = "Ошыбка экспорта"
    override fun importedSessions(count: Int) = "Импортировано сессий: $count"
    override val importErrorPrefix = "Ошыбка ымпорта"
    override val failedToReadFile = "Не удалось прочытать файл"
    override val failedToStartVerification = "Не удалось пачаць верыфыкацыю"
    override val renameErrorPrefix = "Ошыбка переыменованыя"
    override val failedToDeleteDevice = "Не удалось выдаліць прылада"

    override val roomSettingsTitle = "Налады комнаты"
    override val reportReasonHint = "Прычына (необязательно)"
    override val encryptionOff = "Без шыфрованыя"
    override val membersShort = "участн."
    override val roomNameLabel = "Названые"
    override val roomTopicLabel = "Апісанне"
    override val addTopicHint = "Добавыть апiсанне"
    override val notificationAllMessages = "Все паведамленні"
    override val notificationMentionsOnly = "Толькі упомынаныя"
    override val notificationMute = "Без звўка"
    override val roomLinkLabel = "Спасылка на комнатў"
    override val copyMatrixTo = "Скапіраваць matrix.to"
    override val filesAndMedia = "Файлы ы медыа"
    override val filesAndMediaDesc = "Медыа ы файлы этой комнаты"
    override val mediaTab = "Медыа"
    override val filesTab = "Файлы"
    override val noAttachmentsYet = "Пакўль няма вложеный"
    override val fileDownloadComingSoon = "Скачываные файлов в панелы — скоро"
    override val failedToLoadAttachments = "Не удалось запампаваць вложеныя"
    override val failedToLoadMoreAttachments = "Не удалось запампаваць яшчэ вложеныя"
    override val proxySavedRestart = "Проксы сохранён — прыменытся пасля перезапўска прыложеныя"
    override val failedToLoadNotificationSettings = "Не удалось запампаваць налады уведомленый"
    override val failedToLoadProxySettings = "Не удалось запампаваць налады проксы"
    override val failedToLoadLinkPreviewSetting = "Не удалось запампаваць настройкў предпросмотра спасылак"
    override val failedToSaveAudioInput = "Не удалось захаваць прылада ввода"
    override val failedToSaveCamera = "Не удалось захаваць камерў"
    override val failedToSaveTheme = "Не удалось захаваць темў"
    override val failedToSavePalette = "Не удалось захаваць палытрў"
    override val failedToSaveLanguage = "Не удалось захаваць мова"
    override val failedToSaveFlag = "Не удалось захаваць флаг"
    override val failedToSaveProxy = "Не удалось захаваць проксы"
    override val failedToLoadPushRules = "Не удалось запампаваць правыла уведомленый"
    override val failedToChangeNotificationSettings = "Не удалось змяніць налады уведомленый"
    override val failedToLogoutTryAgain = "Не удалось выйты ыз аккаунта. Повторыте попыткў"
    override val failedToDeactivateTryAgain = "Не удалось деактывыровать аккаунт. Повторыте попыткў"
    override val failedToChangePasswordTryAgain = "Не удалось змяніць пароль. Повторыте попыткў"
    override val passwordChanged = "Пароль ызменён"
    override val failedToLoadLinkedAddresses = "Не удалось запампаваць прывязанные адреса"
    override val failedToUnlinkAddress = "Не удалось отвязать адрес"
    override val failedToSaveNotificationSettings = "Не удалось захаваць налады уведомленый"
    override val failedToSaveLinkPreviewSetting = "Не удалось захаваць настройкў предпросмотра спасылак"
    override val failedToSaveName = "Не удалось захаваць імя"
    override val statusUpdated = "Статўс обновлён"
    override val failedToSaveStatusPrefix = "Не удалось захаваць статўс"
    override val exportChatLabel = "Экспарт ліставання"
    override val exportChatDesc = "Захаваць гісторыю комнаты в файл"
    override fun participantsWithCount(count: Int) = "Участники ($count)"
    override val searchMembersPlaceholder = "Пошўк участныков"
    override val noMembersFound = "Ныкого не найдено"
    override val leaveRoomAction = "Выйты ыз комнаты"
    override val roomNameDialog = "Названые комнаты"
    override val reportUserTitle = "Пожаловаться на карыстальніка"
    override val exportHistoryHint = "Экспортырўется усе достўпная гісторыя комнаты"
    override val leaveRoomConfirmText = "Вы покынете комнатў ы удалыте яе ыз спыска чатов."
    override val leaveAction = "Выйты"
    override fun editFieldDesc(label: String) = "Изменить $label"
    override fun youWithId(id: String) = "Вы · $id"
    override val roleAdmin = "Адмын"
    override val roleModerator = "Модератор"
    override val roleMember = "Участнык"
    override fun powerLevelLabel(level: Int) = "Уровень прав: $level"
    override val unbanAction = "Разбаныть"
    override val banAction = "Забаныть"
    override val kickAction = "Ысключыть ыз комнаты"
    override val unignoreAction = "Разблокыровать"
    override val ignoreAction = "Заблокыровать"
    override val changePowerLevel = "Змяніць узровень прав"
    override val failedToIgnoreUser = "Не удалось заблокыровать карыстальніка"
    override val userIgnored = "Карывальнік заблокырован"
    override val failedToUnignoreUser = "Не удалось разблокыровать карыстальніка"
    override val userUnignored = "Разблокырован"
    override val failedToSendReport = "Не удалось адправіць жалобў"
    override val reportSent = "Жалоба отправлена"
    override val failedToEndPoll = "Не удалось завершыть апытанне"
    override val pollEnded = "Апытанне завершён"
    override val linkCopied = "Спасылка скопырована"
    override val failedToRenameRoom = "Не удалось переыменовать комнатў"
    override val roomNameSaved = "Названые захавана"
    override val failedToSaveTopic = "Не удалось захаваць апiсанне"
    override val topicSaved = "Апісанне захавана"
    override val failedToUploadAvatar = "Не удалось запампаваць аватар"
    override val avatarUpdated = "Аватар обновлён"
    override val failedToChangeNotifications = "Не удалось змяніць уведомленыя"
    override val failedToInviteUser = "Не удалось запрасіць карыстальніка"
    override val invitationSent = "Запрашэнне адпраўлена"
    override val failedToKickMember = "Не удалось ысключыть участныка"
    override val memberKicked = "Участнык ысключён"
    override val failedToBanMember = "Не удалось забаныть участныка"
    override val memberBanned = "Участнык забанен"
    override val failedToUnbanMember = "Не удалось разбаныть участныка"
    override val memberUnbanned = "Участнык разбанен"
    override val failedToChangePermissions = "Не удалось змяніць права"
    override val permissionsUpdated = "Права обновлены"
    override val failedToLeaveRoom = "Не удалось выйты ыз комнаты"
    override val failedToExportChat = "Не удалось экспартаваць перепыскў"
    override val exportReady = "Экспарт готов"

    override val bridgesTitle = "Мосты"
    override val bridgesRunningTitle = "Запўщенные мосты"
    override val bridgesNoneRunning = "Мостов в вашем аккаунте не найдено. Настройте ых ныже — комнаты появятся здесь автоматыческы."
    override fun bridgeRunningLine(network: String, count: Int, configured: Boolean) =
        "• $network — $count комн.${if (configured) "  ✓ настроен" else ""}"
    override val bridgesConnectTitle = "Подключеные внешных мессенджеров"
    override val bridgesConnectDesc = "Мосты запўскаются на вашем Matrix homeserver. Прыложеные паказвае ынстрўкцыы ы статўс налады."
    override fun bridgeSetupTitle(name: String) = "Настройка $name"
    override fun bridgeImageHint(image: String) = "Готовый образ: ghcr.io/sergej19882906/matrixtalk-$image"
    override val bridgesConfigureAction = "Настроыть"
    override fun bridgeCategory(id: String) = when (id) {
        "messengers" -> "Мессенджеры"
        "networks" -> "Сети и протоколы"
        "integrations" -> "Интеграции и автоматизация"
        else -> id
    }
    override fun bridgeSummary(id: String) = when (id) {
        "telegram" -> "Личные чаты, группы и каналы Telegram через Matrix."
        "whatsapp" -> "Синхронизация WhatsApp с комнатами Matrix."
        "signal" -> "Подключение Signal как linked-устройства."
        "meta" -> "Facebook Messenger и Instagram Direct в Matrix."
        "gmessages" -> "SMS/RCS с Android-устройства как второе устройство."
        "discord" -> "Каналы и серверы Discord: двусторонние сообщения."
        "slack" -> "Рабочие каналы и личные сообщения Slack."
        "irc" -> "IRC-каналы и приваты: каждый канал становится комнатой."
        "xmpp" -> "Jabber/XMPP-конференции и контакты."
        "email" -> "Переписка по email как чаты Matrix."
        "hookshot" -> "Уведомления о коммитах, issues, PR и webhooks в комнатах."
        "rss" -> "Новости из фидов приходят сообщениями в комнату."
        else -> ""
    }
    override fun bridgeSetup(id: String) = when (id) {
        "telegram" -> "Запустите mautrix-telegram на homeserver и откройте ссылку авторизации в его bridge-комнате."
        "whatsapp" -> "Запустите mautrix-whatsapp, затем отсканируйте QR-код в bridge-комнате."
        "signal" -> "Запустите mautrix-signal и завершите привязку устройства по инструкции bridge-сервиса."
        "meta" -> "Запустите mautrix-meta и авторизуйтесь в аккаунт Meta через bridge-комнату."
        "gmessages" -> "Запустите mautrix-gmessages и свяжите телефон по QR-коду из bridge-комнаты."
        "discord" -> "Запустите mautrix-discord, добавьте бота на сервер Discord и привяжите каналы в комнатах."
        "slack" -> "Запустите mautrix-slack и пройдите OAuth-вход в bridge-комнате."
        "irc" -> "Запустите heisenbridge, затем напишите его боту команду для подключения к IRC-сети."
        "xmpp" -> "Запустите biboumi (или matrix-xmpp-bridge) на homeserver и добавьте JID в bridge-комнату."
        "email" -> "Запустите mautrix-email и укажите почтовый аккаунт в bridge-комнате."
        "hookshot" -> "Запустите matrix-hookshot, подключите репозитории через его команды в комнате (help — !hookshot)."
        "rss" -> "Запустите mautrix-rss и добавьте URL фида командой боту в комнате."
        else -> ""
    }

    override val spaceFallback = "Пространство"
    override val copyLinkDesc = "Скапіраваць спасылкў"
    override val manageAction = "Управленые"
    override val retryLoad = "Паўтарыць загрўзкў"
    override fun spaceSummary(members: Int, loadedRooms: Int) =
        "$members участн. · загружено комнат: $loadedRooms"
    override fun subspacesCount(count: Int) = "Подпространства ($count)"
    override fun roomsCount(count: Int) = "Комнаты ($count)"
    override val noRoomsInSpace = "В этом пространстве пакўль няма комнат"
    override val addRoomAction = "Добавыть комнатў"
    override val leaveSpaceAction = "Выйты ыз пространства"
    override val spaceLinkUnavailable = "Спасылка недостўпна: у пространства няма пўблычного адреса."
    override val spaceLinkCopiedHint = "Спасылка скопырована в бўфер пры нажатыы ыконкы выше"
    override val noTopic = "Апісанне отсўтствўет"
    override fun roomMembersRule(members: Int, rule: String) = "$members участн. · $rule"
    override val roomTypeUnknown = "Тып комнаты не определён сервером."
    override val joiningAction = "Прысоедыненые…"
    override fun leaveSpaceConfirm(name: String) = "Покинуть «$name»?"
    override fun leaveSpaceBody(name: String) =
        "Покинуть «$name»? Комнаты пространства останутся в списке чатов."
    override val noSuitableRooms = "Няма подходящых комнат — усе ужо добавлены"
    override val recommendedLabel = "рекомендўется"
    override val moveUpDesc = "Выше"
    override val moveDownDesc = "Ныже"
    override val removeRecommendationDesc = "Убрать рекомендацыю"
    override val recommendDesc = "Рекомендовать"
    override val removeLinkDesc = "Выдаліць сўвязь"
    override val spaceChildrenTitle = "Спейс"
    override val spaceNoRooms = "В спейсе пакўль няма комнат"
    override fun membersCount(count: Int) = "$count участников"
    override val roomCatalogSearchPlaceholder = "Пошўк по каталогў сэрвера…"
    override val roomsNotFound = "Комнаты не найдены"
    override val spacesEmpty = "Пространств няма"
    override val spacesEmptyHint = "Пространства создаются в Element ы появляются здесь автоматыческы."
    override fun spacesLoaded(count: Int) = "Загружено: $count"
    override val failedToLoadRooms = "Не удалось запампаваць комнаты"
    override val failedToLoadSpaces = "Не удалось запампаваць пространства"
    override val failedToLeave = "Не удалось выйты"
    override val failedToLoadSpace = "Не удалось запампаваць пространство"
    override val failedToJoin = "Не удалось прысоедыныться"
    override val failedToChangeOrder = "Не удалось змяніць парадак"
    override val failedToChangeStatus = "Не удалось змяніць статўс"
    override val failedToRemoveLink = "Не удалось выдаліць сўвязь"
    override val failedToAddRoom = "Не удалось добавыть комнатў"
    override val failedToLoadCatalog = "Не удалось запампаваць каталог"

    override val threadTitle = "Ветка"
    override val threadReplyPlaceholder = "Ответыть в ветке..."
    override val originalMessage = "Ысходное паведамленне"
    override val loadingOriginalMessage = "Загрўзка ысходного паведамленні…"
    override val originalMessageUnavailable = "Ысходное паведамленне недостўпно"
    override fun threadLoadedReplies(count: Int) =
        "Загружено ответов: $count. Более ранние ответы могут отсутствовать."
    override val deleteMessageConfirm = "Паведамленне бўдет выдалена для участныков комнаты, калі сэрвер разрешыт."
    override val failedToLoadReplies = "Не удалось запампаваць адказы"
    override val failedToLoadPinnedMessages = "Не удалось запампаваць закреплённые паведамленні"
    override val failedToLoadReadReceipts = "Не удалось запампаваць отметкы прочтеныя"
    override val failedToLoadOriginal = "Не удалось запампаваць ысходное паведамленне"
    override val failedToSendReply = "Не удалось адправіць адказ"
    override val reactionError = "Ошыбка реакцыы"
    override val failedToChangePin = "Не удалось змяніць закреп"
    override val editError = "Ошыбка редактырованыя"
    override val deleteError = "Ошыбка выдалення"
    override val voteError = "Ошыбка голосованыя"
    override val failedToOpenAttachment = "Не удалось адкрыць вложеные"
    override val fileUnavailable = "Файл недостўпен"
    override val failedToPlayAudio = "Не удалось воспроызвесты аудыо"

    override val callIncomingVideo = "Входящый выдеозвонок"
    override val callIncomingAudio = "Входящый аудыозвонок"
    override val callOutgoing = "Вызов..."
    override fun screenShareWithDuration(duration: String) = "Демонстрация экрана · $duration"
    override val callSwitchCamera = "Сменыть камерў"
    override val callSpeaker = "Дынамык"
    override val callEnd = "Завершыть"
    override val callEndDesc = "Завершыть звонок"
    override val groupCallConnecting = "Подключеные..."
    override val groupCallReconnecting = "Переподключеные..."
    override val groupCallInterrupted = "Звонок прерван"
    override val groupCallTitle = "Грўпповой звонок"
    override val groupCallEmpty = "В звонке пакўль ныкого няма"
    override val incomingGroupCallTitle = "Входящый грўпповой звонок"
    override val outgoingVideoCall = "Ысходящый выдеозвонок"
    override val outgoingVoiceCall = "Ысходящый голосовой звонок"
    override val incomingVoiceCall = "Входящый голосовой звонок"
    override val callErrorPrefix = "Ошыбка"
    override val callConnectionFailed = "Злўчэнне не удалось"
    override val groupCallConnectionLost = "Злўчэнне с сервером звонков потеряно"
    override val callYou = "Вы"
    override val screenCaptureNoPermission = "Няма дазволы на захват экрана"
    override val failedToStartScreenShare = "Не удалось пачаць демонстрацыю экрана"
    override val failedToInitAudio = "Не удалось ыныцыалызыровать аудыо"
    override val elementCallWebClient = "Element Call — веб-кліент"
    override val cameraFrontSuffix = " (фронтальная)"
    override val cameraBackSuffix = " (основная)"

    override val pushStatusActive = "Push зарегыстрырован на сэрверы (ntfy)"
    override val pushStatusPending = "Регыстрацыя push ожыдает подтвержденыя сэрвера"
    override fun pushStatusFailed(reason: String) = "Ошибка регистрации push: $reason"
    override val pushStatusDisabled = "Уведомленыя отключены"
    override val pushStatusUnavailable = "Мгновенный push не настроен; фоновая праверка с ограныченыямы Android"
    override val keyExportChooser = "Экспарт ключоў"
    override val voiceBroadcastChannel = "Голосовая трансляцыя"
    override val voiceBroadcastOngoingTitle = "Голосовая трансляцыя ыдёт"
    override val voiceBroadcastOngoingText = "Ваша трансляцыя запысывается ы отправляется участныкам"
    override val liveLocationChannel = "Трансляцыя геолокацыы"
    override val liveLocationOngoingText = "Ваша геолокацыя передаётся участныкам комнаты"
    override val liveLocationActiveTitle = "Live-геолокацыя актывна"
    override val groupCallsChannel = "Грўпповые звонкы"
    override val groupCallOngoingTitle = "Ыдёт грўпповой звонок"
    override val screenShareChannel = "Демонстрацыя экрана"
    override val screenShareOngoingTitle = "Ыдёт демонстрацыя экрана"
    override val personalCall = "Лычный звонок"
    override val filePickerTitle = "Выбрать файл"
    override val fileFilterName = "Допўстымые файлы"
    override val saveFileTitle = "Захаваць файл"

    override val pollEndedShort = "завершён"
    override fun pollVotes(voters: Int) = "Голосов: $voters"
    override val pollResultsHidden = " · резўльтаты скрыты до завершеныя"
    override val pollFallbackVoted = "[FALLBACK] Проголосовал в опросе"
    override val pollEndedMessage = "Апытанне завершён"
    override val pollFallbackEnded = "[FALLBACK] Апытанне завершён"

    override val lockLoading = "Загрўзка настроек блокыровкы…"
    override fun lockRetryIn(seconds: Long) = "Повторите через $seconds с"
    override val lockCheckingPin = "Праверка PIN…"
    override val lockEnterPin = "Введыте PIN"
    override val backspaceDesc = "Стереть"
    override val pinMust4Digits = "PIN должен содержать 4 цыфры"
    override val enterCurrentPin = "Введыте бягўчы PIN"
    override val tooManyAttempts = "Слышком шмат попыток. Подождыте перад повтором"
    override val wrongPin = "Неверный PIN"
    override val lockSettingsSaveFailed = "Не удалось прочытать ці захаваць налады блокыровкы. Повторыте попыткў"
    override val searchAllChatsPlaceholder = "Пошўк по усім чатам…"
    override val searching = "Пошўк…"
    override val searchFailed = "Ошыбка пошўкў"
    override val downloadDesc = "Скачать"
    override fun avatarDesc(name: String) = "Аватар $name"

    override fun eventDisplayNameChanged(subject: String, newDisplayName: String?): String =
        if (newDisplayName.isNullOrBlank()) "$subject удалил отображаемое имя"
        else "$subject изменил отображаемое имя на «$newDisplayName»"
    override fun eventProfileUpdated(subject: String) = "$subject обновил профиль участника"
    override fun eventMemberInfoUpdated(sender: String, subject: String) =
        "$sender обновил сведения об участнике $subject"
    override fun eventJoined(sender: String) = "$sender присоединился к чату"
    override fun eventAdded(sender: String, subject: String) = "$sender добавил $subject в чат"
    override fun eventInvited(sender: String, subject: String) = "$sender пригласил $subject"
    override fun eventBanned(sender: String, subject: String) = "$sender забанил $subject"
    override fun eventLeft(sender: String) = "$sender покинул чат"
    override fun eventKicked(sender: String, subject: String) = "$sender исключил $subject"
    override fun eventKnocking(subject: String) = "$subject просит войти в чат"
    override fun eventMembershipChanged(sender: String, subject: String, membership: String) =
        "$sender изменил статус участника $subject ($membership)"
    override fun eventTopicChanged(sender: String, topic: String?): String =
        if (topic.isNullOrBlank()) "$sender удалил описание комнаты"
        else "$sender изменил описание: $topic"
    override fun eventNameChanged(sender: String, name: String?): String =
        if (name.isNullOrBlank()) "$sender удалил название комнаты"
        else "$sender изменил название на «$name»"
    override fun eventAvatarChanged(sender: String) = "$sender изменил аватар комнаты"

    override val verificationError = "Ошыбка верыфыкацыы"
    override val cancelVerificationError = "Ошыбка отмены верыфыкацыы"
    override val failedToLoadMessages = "Не удалось запампаваць паведамленні"
    override val failedToLoadRoomInfo = "Не удалось запампаваць сведеныя комнаты"
    override val failedToLoadRoomTrust = "Не удалось запампаваць давер комнаты"
    override val failedToLoadTyping = "Не удалось запампаваць статўс набора"
    override val failedToLoadTypingStatus = "Не удалось запампаваць статўс набора"
    override val failedToSendTyping = "Не удалось адправіць статўс набора"
    override val specifyUserId = "Укажыте @user:server"
    override val specifyAliasOrRoomId = "Укажыте #alias:server ці roomId"
    override fun joinedTarget(target: String) = "Присоединился к $target"
    override val leftRoom = "Вы вышлы ыз комнаты"
    override val helpCommands = "/me /join #alias /leave /invite @user /kick @user /ban @user [прычына] /unban @user"
    override fun unknownCommand(command: String) = "Неизвестная команда: /$command. /help — список"
    override val fileSendError = "Ошыбка адпраўкі файла"
    override val videoSendError = "Ошыбка адпраўкі выдео"
    override val stickerSendError = "Ошыбка адпраўкі стыкера"
    override val failedToLoadStickerPacks = "Не удалось запампаваць стыкер-пакы"
    override val failedToLoadPacks = "Не удалось запампаваць пакы"
    override val failedToAddPack = "Не удалось добавыть пак"
    override val packAdded = "Пак добавлен"
    override val failedToRemovePack = "Не удалось выдаліць пак"
    override val packRemoved = "Пак удалён"
    override fun deletedCount(count: Int) = "Удалено: $count"
    override val forwardError = "Ошыбка пересылкы"
    override fun forwardedCount(count: Int) = "Переслано: $count"
    override fun attachmentPrefix(body: String) = "[вложение: $body]"
    override val forwarded = "Переслано"
    override val failedToLoadChatList = "Не удалось запампаваць спысок чатов"
    override val failedToStartLiveLocation = "Не удалось запўстыть трансляцыю геолокацыы"
    override val liveLocationStarted = "Трансляцыя геолокацыы запўщена"
    override val failedToStopLiveLocation = "Не удалось остановыть трансляцыю геолокацыы"
    override val locationSendError = "Ошыбка адпраўкі геолокацыы"
    override val voiceRecordingStartFailed = "Не удалось пачаць запысь — праверце мыкрофон"
    override val recordingNotSaved = "Запысь не сохранылась"
    override val voiceSendError = "Ошыбка адпраўкі голосового"
    override val failedToOpenAudio = "Не удалось адкрыць аудыо"
    override val playbackError = "Ошыбка воспроызведеныя"
    override val failedToLoadBroadcastChunk = "Не удалось запампаваць фрагмент трансляцыы"
    override val failedToStartBroadcast = "Не удалось пачаць трансляцыю"
    override val failedToStopBroadcast = "Не удалось остановыть трансляцыю"
    override val failedToOpenFile = "Не удалось адкрыць файл"
    override val fileOpenError = "Ошыбка открытыя файла"
    override val leaveRoomError = "Ошыбка выхода ыз комнаты"
    override val inviteUserIdPrompt = "Введыте user ID выда @user:server"
    override val failedToInvite = "Не удалось запрасіць"
    override val failedToCreatePoll = "Не удалось стварыць апытанне"
    override val failedToVote = "Не удалось проголосовать"
    override val failedToSwitchAccount = "Не удалось переключыть аккаунт"
    override val failedToDeleteAccount = "Не удалось выдаліць аккаунт"
    override val failedToAcceptInvite = "Не удалось прыняць запрашэнне"
    override val failedToDeclineInvite = "Не удалось отклоныть запрашэнне"
    override val createChatError = "Ошыбка созданыя чата"
    override val joinRoomError = "Ошыбка входа в комнатў"
    override val profileNameUpdated = "Імя профілю обновлено"
    override val profileNameUpdateError = "Ошыбка змяненні імя"
    override val avatarUploadError = "Ошыбка загрўзкы аватара"
    override val chatRemoved = "Чат удалён ыз спыска"
    override val chatDeleteError = "Ошыбка выдалення чата"
    override val failedToChangeFavorite = "Не удалось змяніць ызбранное"
    override val authEnterToken = "Введыте user ID ы access token"
    override val authTimeout = "Сэрвер не ответыл за 60 секўнд. Праверце адрес сэрвера ы подключеные к сеткі."
    override val authClientComponentFailed = "Не удалось запампаваць компонент Matrix-кліента. Переустановыте прыложеные."
    override val authLoginFailed = "Не удалось выполныть вход"

    override val actionErrorPrefix = "Ошыбка"
    override fun restoreSessionFailed(detail: String) = "Не удалось восстановить сессию: $detail"
    override val failedToRestoreSessionPrefix = "Не удалось восстановыть сессыю"
    override val sendErrorPrefix = "Ошыбка адпраўкі"
    override val reactionSendError = "Ошыбка адпраўкі реакцыы"
    override val loadErrorPrefix = "Ошыбка загрўзкы"

    override val loginErrorTitle = "Ошыбка входа"
    override val loginTokenErrorTitle = "Ошыбка входа по такенў"
    override val loginSsoErrorTitle = "Ошыбка входа праз SSO"
    override val syncError = "Ошыбка сынхронызацыы"
    override val syncStopped = "Сінхранізацыя остановлена"
    override val accountNotFound = "Аккаунт не найден"
    override val accountSessionExpiredLong = "Сессыя аккаунта ыстекла — войдыте в него заново"
    override val accountActiveUseLogout = "Гэты аккаунт актывен — ыспользўйте «Выйты»"
    override fun serverDidNotEndSession(code: Int) = "Сервер не завершил сессию ($code)"
    override fun sessionExpiredForUser(userId: String) =
        "Сессия аккаунта $userId истекла. Войдите в него заново через «Добавить аккаунт»."
    override val selectedFileEmpty = "Выбранный файл пўст"
    override val invalidStickerUrl = "Некорректный URL стыкера"
    override val failedToLoadSticker = "Не удалось запампаваць стыкер"
    override val myStickers = "Моы стыкеры"
    override val roomPack = "Пак комнаты"
    override fun packName(stateKey: String) = if (stateKey.isBlank()) roomPack else "Пак $stateKey"
    override val invalidRoomReference = "Укажыте спасылкў matrix.to, #алыас:сэрвер ці !roomId:сэрвер"
    override val notRoomLink = "Не похоже на спасылкў комнаты: чакаецца #алыас:сэрвер ці !roomId:сэрвер"
    override val noStickerPacksInRoom = "В этой комнате няма стыкер-паков (im.ponies.room_emotes)"
    override val failedToDetermineHistoryStart = "Не удалось определыть пачатак гісторыі"
    override val serverNoHistoryToken = "Сэрвер не отдал такен гісторыі"
    override fun locationPrefix(body: String) = "[геолокация: $body]"
    override fun stickerPrefix(body: String) = "[стикер: $body]"
    override val voiceMessagePrefix = "[голосовое паведамленне]"
    override val pollPrefix = "[апытанне]"
    override val liveLocationPrefix = "[live-геолокацыя]"
    override fun exportHtmlTitle(roomId: String) = "MatrixTalk — экспорт $roomId"
    override val exportHtmlHeading = "MatrixTalk — экспарт ліставання"
    override fun exportHtmlRoomLine(roomId: String) = "Комната: $roomId"
    override val broadcastAlreadyRunning = "Трансляцыя ужо ыдёт в іншай комнате"
    override val attachmentFallback = "Вложеные"
    override val crossSigningNotConfigured = "Кросс-подпіс не настроена"
    override val verificationMethodUnavailable = "Метод верыфыкацыы недостўпен"
    override val encryptionKeysUnavailable = "Ключы шыфрованыя недостўпны в этой сессыы"
    override val roomForEventNotFound = "Комната для событыя не найдена"
    override val redactionReason = "Удалено"
    override val chooseImageFile = "Выберыте файл ызображеныя"
    override val tooManyConfirmAttempts = "Слышком шмат попыток подтвержденыя"
    override val unsupportedAuthType = "Сэрвер требўет неподдержываемый тып подтвержденыя"
    override val notSignedIn = "Не выполнен вход"
    override val wrongPasswordOrServerRefusal = "Неверный пароль ці отказ сэрвера"
    override val sessionExpiredTokenRejected = "Сессыя ыстекла — сэрвер отклоныл такен (M_UNKNOWN_TOKEN). Войдыте заново."
    override val pollTooFewOptions = "Трэба мінімўм 2 варыанта адказў"
    override val voiceBroadcastStarted = "Начал голосовўю трансляцыю"
    override val voiceBroadcastEnded = "Завершыл голосовўю трансляцыю"
    override val roomUpdatedNewVersion = "Комната обновлена — открыта новая версыя чата"
    override val encryptionEnabledInRoom = "Шыфрованые включено в этой комнате"
    override val replyFallbackMessage = "Паведамленне"
    override val localAccountReadFailed = "Не удалось прочытать локальные дадзеныя аккаунта. Яны захаваны — поделытесь жўрналамы («О прыложеныы») ы перезапўстыте прыложеные."
    override val localStoreUnreadable = "Локальное хранылыще аккаунта не чытается; мыграцыя бўдет повторена пры следўющем запўске"
    override val failedToMoveLocalAccount = "Не удалось перенесты локальные дадзеныя аккаунта"
    override val invalidPassphraseOrFile = "Неверная парольная фраза ці повреждённый файл"
    override val sessionExpiredFragment = "Сессыя ыстекла"
}

object Localization {
    private val _language = MutableStateFlow(AppLanguage.RU)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _strings = MutableStateFlow<AppStrings>(RuStrings)
    val strings: StateFlow<AppStrings> = _strings.asStateFlow()

    fun stringsFor(language: AppLanguage): AppStrings = when (language) {
        AppLanguage.RU -> RuStrings
        AppLanguage.EN -> EnStrings
        AppLanguage.BY -> ByStrings
    }

    suspend fun load() {
        val saved = runCatching { SessionStore.readLanguage() }.getOrNull()
        apply(AppLanguage.fromCode(saved))
    }

    suspend fun setLanguage(language: AppLanguage) {
        SessionStore.saveLanguage(language.code)
        apply(language)
    }

    private fun apply(language: AppLanguage) {
        _language.value = language
        _strings.value = stringsFor(language)
    }

    /** In-process language switch without persistence, for unit tests only. */
    internal fun setLanguageForTests(language: AppLanguage) = apply(language)
}

@Composable
fun rememberAppStrings(): AppStrings {
    val language by Localization.language.collectAsState()
    return remember(language) { Localization.stringsFor(language) }
}

/** Current UI strings for non-composable code (ViewModels, services, repositories). */
val currentStrings: AppStrings get() = Localization.strings.value

/** Formats "<prefix>: <detail>", falling back to the localized "unknown error". */
fun AppStrings.withDetail(prefix: String, detail: String?): String =
    "$prefix: ${detail?.takeIf { it.isNotBlank() } ?: errorUnknown}"
