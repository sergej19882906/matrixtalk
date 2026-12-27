package com.matrix.messenger.platform

import androidx.compose.runtime.Composable

data class FileResult(
    val path: String,
    val name: String,
    val size: Long,
    val mimeType: String
)

expect class PlatformContext

@Composable
expect fun rememberFilePicker(
    allowedTypes: List<String> = emptyList(),
    onFilePicked: (FileResult) -> Unit
): () -> Unit

expect fun openUrl(url: String)

/**
 * Whether this platform can capture the screen into a call: Android through
 * MediaProjection, desktop through the native screen capturer.
 */
expect fun screenSharingSupported(): Boolean

/**
 * Asks for the platform's consent to capture the screen. On Android this is the
 * system MediaProjection dialog; on desktop the source is picked in the call UI,
 * so the request succeeds immediately. [onResult] tells whether capture may start.
 */
@Composable
expect fun rememberScreenSharePermission(onResult: (Boolean) -> Unit): () -> Unit

/**
 * Whether a call started with screen sharing needs a screen/window picker first.
 * Desktop lists its windows; Android captures the whole screen after the
 * MediaProjection consent, so there is nothing to pick.
 */
expect fun screenShareUsesPicker(): Boolean

/** Keeps a 1:1 screen-share capture alive in the background (Android foreground service). */
expect fun startCallScreenShareForeground(title: String? = null)

/** Ends the 1:1 screen-share foreground state. */
expect fun stopCallScreenShareForeground()

/** Human-readable background-push status for settings; null on platforms without push. */
expect suspend fun pushServiceStatusText(): String?

/** Platform label for the device display name (Element session manager). */
expect fun platformLabel(): String

/** Opens a downloaded attachment with the OS default application for its type. */
expect fun openLocalFile(path: String)

/** Saves [bytes] as [fileName] via the platform save dialog / share sheet. */
expect fun exportFile(fileName: String, bytes: ByteArray)

expect fun readFileBytes(path: String): ByteArray

expect fun writeFileBytes(path: String, bytes: ByteArray)

expect fun attachmentsDir(): String

expect fun sessionStorePath(): String

/**
 * Opens the Trixnity store of [directory] on disk, or throws when that store cannot be
 * opened (damaged, locked, not a file). Never falls back to an in-memory store: callers
 * that must not mistake "unreadable" for "empty" depend on the failure.
 */
expect fun openTrixnityRepositoriesModule(directory: String): de.connect2x.trixnity.client.RepositoriesModule

/**
 * Trixnity store bound to [directory] (one directory per account); falls back to an
 * in-memory store when it cannot be opened, so the app stays usable without persistence.
 */
expect fun createTrixnityRepositoriesModule(directory: String): de.connect2x.trixnity.client.RepositoriesModule

/** Logs an error with optional stack trace (logcat on Android, file + stderr on Desktop). */
expect fun logError(tag: String, message: String, throwable: Throwable? = null)

/** Starts the incoming-call ringtone; returns a stop handle. No-op on platforms without audio. */
expect fun startIncomingCallRingtone(): () -> Unit

/**
 * Vibrates the device for an incoming call.
 * No-op on platforms without vibration (desktop).
 */
expect fun vibrateIncomingCall()

/**
 * Compresses an image for sending: the copy is written into the cache
 * directory and its path is returned. Null when the file is not an image
 * or cannot be decoded.
 */
expect suspend fun compressImage(
    path: String,
    maxDimension: Int = 1920,
    quality: Int = 80
): String?

/**
 * Saves a media file into the gallery (the Pictures folder) of the device.
 * False when the file could not be saved.
 */
expect suspend fun saveMediaToGallery(path: String, fileName: String, mimeType: String): Boolean

/**
 * Writes a bot program into the bot directory of the device and returns its
 * path; null when the file could not be written.
 */
expect fun saveBotTemplate(fileName: String, content: String): String?

/** The directory the bot programs of the device live in. */
expect fun botsDirectory(): String

/**
 * Downloads a file of a release into the cache of the device.
 *
 * [onProgress] gets the number of the bytes that are already there and the
 * total size of the file (-1 when the server does not say). The path of the
 * downloaded file is returned; null when the download failed.
 */
expect suspend fun downloadReleaseAsset(
    url: String,
    fileName: String,
    onProgress: (downloaded: Long, total: Long) -> Unit
): String?

/**
 * Opens the downloaded package for the installation.
 * False when the platform has no installer for it.
 */
expect fun openInstaller(path: String, mimeType: String): Boolean

/** Whether the platform can install a downloaded package itself. */
expect val supportsDirectInstall: Boolean

/** A shareable screen/window source (Desktop only; empty on Android). */
data class ScreenSource(val id: Long, val title: String)

/** Lists shareable screen/window sources. Empty on platforms without desktop capture. */
expect suspend fun listScreenSources(): List<ScreenSource>

/** Collected app logs (error.log / crash.log) for the bug-report share; null when empty. */
expect fun readAppLogs(): ByteArray?

/** Human-readable app version for the About section. */
expect fun appVersionName(): String

/** Enables/disables periodic background message notifications. No-op where unsupported. */
expect fun setMessageNotificationsEnabled(enabled: Boolean)

/**
 * Keeps MSC3488 live location beacons flowing while the app is backgrounded:
 * a type=location foreground service with a stop action on Android; no-op on desktop.
 */
expect fun startLiveLocationForeground(durationMs: Long, description: String?, roomId: String? = null)

/** Ends the live location foreground state (user stop or share expiry). */
expect fun stopLiveLocationForeground()

/**
 * Keeps an MSC3401 voice broadcast recording while the app is backgrounded:
 * a type=microphone foreground service with a stop action on Android; no-op on desktop.
 */
expect fun startVoiceBroadcastForeground(description: String? = null, roomId: String? = null)

/** Ends the voice broadcast foreground state. */
expect fun stopVoiceBroadcastForeground()

/**
 * Keeps the group call running while the app is backgrounded: a foreground service
 * with the call on Android; no-op on desktop.
 */
expect fun startGroupCallForeground(title: String? = null)

/** Ends the group call foreground state. */
expect fun stopGroupCallForeground()
