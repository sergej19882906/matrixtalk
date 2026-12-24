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
    EN("en");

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
    override fun deviceLabel(id: String) = "Устройство $id"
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
    override fun deviceLabel(id: String) = "Device $id"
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
}

object Localization {
    private val _language = MutableStateFlow(AppLanguage.RU)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _strings = MutableStateFlow<AppStrings>(RuStrings)
    val strings: StateFlow<AppStrings> = _strings.asStateFlow()

    fun stringsFor(language: AppLanguage): AppStrings = when (language) {
        AppLanguage.RU -> RuStrings
        AppLanguage.EN -> EnStrings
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
}

@Composable
fun rememberAppStrings(): AppStrings {
    val language by Localization.language.collectAsState()
    return remember(language) { Localization.stringsFor(language) }
}
