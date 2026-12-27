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

    // Bots
    val botsTitle: String
    val botsDescription: String
    val botsShowMessages: String
    val botsEmpty: String
    val botsAddAction: String
    val botsAddTitle: String
    val botsAddHint: String
    val botsRemoveAction: String
    val botsIsBot: String
    val botsMute: String
    val botsBadge: String
    val botsCommands: String
    val botsCommandsHint: String
    val botsNetwork: String
    val botsManual: String
    val botsInvalidId: String
    fun hiddenBotMessages(count: Int): String
    val hideBotMessages: String
    val bridgeRoomTitle: String
    val bridgeRoomBot: String
    val bridgeRoomCommands: String
    val bridgeRoomSent: String
    val failedToSendBridgeCommand: String

    // The look of the chat (Element: the font size and the message layout)
    val messageFontSizeLabel: String
    val fontSizeSmall: String
    val fontSizeNormal: String
    val fontSizeLarge: String
    val messageBubblesLabel: String
    val messageBubblesDesc: String

    // Blocked users (Element: blocked users)
    val blockedUsersTitle: String
    val blockedUsersDesc: String
    val blockedUsersEmpty: String
    val unblockUserAction: String

    // The local Matrix API of the bot
    val botServiceTitle: String
    val botServiceDescription: String
    val botServiceEnabled: String
    val botServicePort: String
    val botServiceToken: String
    val botServiceNewToken: String
    val botServiceCopy: String
    val botServiceAddress: String

    // Signing in as a bot (application service)
    val loginAsBot: String
    val loginAsBotTitle: String
    val loginAsBotDescription: String
    val loginAsBotToken: String
    val loginAsBotFailed: String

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
    val accountDataDeleteFailed: String
    fun serverDidNotEndSession(code: Int): String
    fun sessionExpiredForUser(userId: String): String
    val selectedFileEmpty: String
    val invalidStickerUrl: String
    val failedToLoadSticker: String
    val mediaTooLarge: String
    val keyExportIncomplete: String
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

    // Security & privacy, calls and the chat list
    val securityPrivacyTitle: String
    val securityPrivacyDesc: String
    val callNotificationsLabel: String
    val callNotificationsDesc: String
    val sendReadReceiptsLabel: String
    val sendReadReceiptsDesc: String
    val showUnreadCountsLabel: String
    val showUnreadCountsDesc: String
    val compactChatListLabel: String
    val compactChatListDesc: String
    val failedToSaveDeviceSettings: String

    // Drafts, sharing, threads, chat list, search, media, calls, retention
    val draftLabel: String
    val shareTitle: String
    val shareChooseRoom: String
    val shareEmpty: String
    val shareSent: String
    val shareFailed: String
    val threadsTitle: String
    val threadsEmpty: String
    val archivedChats: String
    val archiveRoom: String
    val unarchiveRoom: String
    val pinRoom: String
    val unpinRoom: String
    val hideMutedChats: String
    val sortChats: String
    val sortByActivity: String
    val sortByUnread: String
    val sortByName: String
    val searchFilters: String
    val searchFilterSender: String
    val searchFilterRoom: String
    val searchFilterDate: String
    val searchDateAny: String
    val searchDateToday: String
    val searchDateWeek: String
    val searchDateMonth: String
    val searchFilterAllSenders: String
    val searchFilterAllRooms: String
    val searchClearFilters: String
    val compressImages: String
    val imageSaved: String
    val imageSaveFailed: String
    val failedUploads: String
    val retryUpload: String
    val uploadFailed: String
    val callHistoryTitle: String
    val callHistoryEmpty: String
    val callMissed: String
    val callIncomingCall: String
    val callOutgoingCall: String
    val callRingtoneLabel: String
    val callRingtoneDesc: String
    val callVibrationLabel: String
    val callVibrationDesc: String
    val noiseSuppressionLabel: String
    val noiseSuppressionDesc: String
    val callWaitingTitle: String
    val callIncomingWaiting: String
    val retentionTitle: String
    val retentionOff: String
    val retentionOneHour: String
    val retentionOneDay: String
    val retentionOneWeek: String
    val retentionOneMonth: String
    val retentionSaved: String
    val failedToSetRetention: String
    val enableEncryptionTitle: String
    val enableEncryptionWarning: String
    val enableEncryptionConfirm: String
    val failedToEnableEncryption: String
    val encryptionUnverifiedWarning: String
    fun shareFilesCount(count: Int): String
    fun threadRepliesCount(count: Int): String
    fun retentionBanner(period: String): String
    fun callDurationLabel(duration: String): String

    // Profile, account and bot features
    val accountNotificationsTitle: String
    val accountNotificationsEnabled: String
    val accountNotificationsEnabledDesc: String
    val accountNotificationsSound: String
    val accountNotificationsSoundDesc: String
    val quietHoursTitle: String
    val quietHoursDesc: String
    val quietHoursFrom: String
    val quietHoursTo: String
    val sectionDeviceSettings: String
    val deviceSettingsBackupDesc: String
    val exportDeviceSettings: String
    val importDeviceSettings: String
    val deviceSettingsExported: String
    val deviceSettingsImported: String
    val failedToExportDeviceSettings: String
    val failedToImportDeviceSettings: String
    val channelMessagesSilent: String
    val botTemplatesTitle: String
    val botTemplatesDesc: String
    val botTemplateCopy: String
    val botTemplateCopied: String
    val botTemplateSave: String
    val botTemplateSaved: String
    val botApiDocs: String
    val botApiDocsDesc: String
    val bridgeWizardTitle: String
    val bridgeWizardStepBridge: String
    val bridgeWizardStepRegistration: String
    val bridgeWizardStepRun: String
    val bridgeWizardHomeserver: String
    val bridgeWizardBotUser: String
    val bridgeWizardToken: String
    val bridgeWizardGenerate: String
    val bridgeWizardCopyYaml: String
    val bridgeWizardCopyCommand: String
    val bridgeWizardCopied: String

    // The updates of the app (GitHub)
    val sectionUpdates: String
    val appVersionLabel: String
    val checkForUpdates: String
    val checkingForUpdates: String
    val upToDate: String
    val updateAvailable: String
    val updateVersion: String
    val updateSize: String
    val downloadUpdate: String
    val downloadingUpdate: String
    val installUpdate: String
    val openReleasePage: String
    val updateCheckFailed: String
    val updateDownloadFailed: String
}


