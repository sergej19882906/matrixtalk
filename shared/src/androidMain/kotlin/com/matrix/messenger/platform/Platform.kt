package com.matrix.messenger.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.matrix.messenger.i18n.currentStrings
import de.connect2x.trixnity.client.RepositoriesModule
import de.connect2x.trixnity.client.store.repository.inMemory
import de.connect2x.trixnity.client.store.repository.room.room
import com.matrix.messenger.service.enqueueMessageNotifications
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

actual class PlatformContext(val context: Context)

@Composable
actual fun rememberFilePicker(
    allowedTypes: List<String>,
    onFilePicked: (FileResult) -> Unit
): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { resolveFileInfo(context, it) }?.let(onFilePicked)
    }
    val mimeType = allowedTypes.singleOrNull() ?: "*/*"
    return { launcher.launch(mimeType) }
}

actual suspend fun pushServiceStatusText(): String? {
    val status = com.matrix.messenger.platform.observePushRegistration().first()
    return when (status.status) {
        com.matrix.messenger.data.push.PushRegistrationStatus.ACTIVE -> currentStrings.pushStatusActive
        com.matrix.messenger.data.push.PushRegistrationStatus.PENDING -> currentStrings.pushStatusPending
        com.matrix.messenger.data.push.PushRegistrationStatus.FAILED -> currentStrings.pushStatusFailed(status.reason ?: currentStrings.unknownReason)
        com.matrix.messenger.data.push.PushRegistrationStatus.DISABLED -> currentStrings.pushStatusDisabled
        com.matrix.messenger.data.push.PushRegistrationStatus.UNAVAILABLE -> currentStrings.pushStatusUnavailable
    }
}

actual fun platformLabel(): String =
    "Android · ${android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${android.os.Build.MODEL}".trim()

actual fun openUrl(url: String) {
    val context = appContext ?: error("Application context is not initialized")
    openUrlWith(context, url)
}

actual fun openLocalFile(path: String) {
    val context = appContext ?: return
    runCatching {
        val file = java.io.File(path)
        // targetSdk 30+ forbids file:// URIs across app boundaries: share through
        // FileProvider (cache-path covers the attachments dir).
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        context.startActivity(intent)
    }.onFailure {
        logError("Platform", "openLocalFile failed ($path)", it)
    }
}

var appContext: Context? = null

actual fun exportFile(fileName: String, bytes: ByteArray) {
    val context = appContext ?: return
    runCatching {
        val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
        val file = java.io.File(dir, fileName)
        file.writeBytes(bytes)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )
        val sendIntent = Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(sendIntent, currentStrings.keyExportChooser).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.onFailure {
        logError("Platform", "exportFile failed ($fileName)", it)
    }
}

actual fun readFileBytes(path: String): ByteArray {
    val context = appContext ?: error("Application context not initialized")
    return if (path.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(path))?.use { it.readBytes() }
            ?: error(currentStrings.failedToReadFile)
    } else {
        java.io.File(path.removePrefix("file://")).readBytes()
    }
}

actual fun writeFileBytes(path: String, bytes: ByteArray) {
    java.io.File(path).writeBytes(bytes)
}

actual fun attachmentsDir(): String {
    val context = appContext ?: error("Application context not initialized")
    return java.io.File(context.cacheDir, "attachments").apply { mkdirs() }.absolutePath
}

actual fun sessionStorePath(): String {
    val context = appContext ?: error("Application context not initialized")
    return java.io.File(context.filesDir, "session.preferences_pb").absolutePath
}

actual fun openTrixnityRepositoriesModule(directory: String): de.connect2x.trixnity.client.RepositoriesModule {
    val context = appContext ?: error("Application context is not initialized")
    val dir = java.io.File(directory).apply { mkdirs() }
    val builder = androidx.room3.Room.databaseBuilder<
        de.connect2x.trixnity.client.store.repository.room.TrixnityRoomDatabase
    >(
        context = context,
        name = java.io.File(dir, "trixnity.db").absolutePath,
        factory = {
            de.connect2x.trixnity.client.store.repository.room.TrixnityRoomDatabaseConstructor.initialize()
        },
    ).setDriver(androidx.sqlite.driver.bundled.BundledSQLiteDriver())
    return de.connect2x.trixnity.client.RepositoriesModule.room(builder)
}

actual fun createTrixnityRepositoriesModule(directory: String): de.connect2x.trixnity.client.RepositoriesModule =
    try {
        openTrixnityRepositoriesModule(directory)
    } catch (t: Throwable) {
        logError("Platform", "Could not open the Room store; using memory instead", t)
        de.connect2x.trixnity.client.RepositoriesModule.inMemory()
    }

fun openUrlWith(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Custom Tabs without the androidx.browser dependency: the protocol is a
        // plain intent contract. A browser that supports it shows the page in a
        // tab bound to the app; the rest just open a normal browser window.
        putExtra(
            "android.support.customtabs.extra.SESSION",
            android.os.Bundle().apply {
                putBinder("android.support.customtabs.extra.SESSION", null)
            }
        )
        putExtra("android.support.customtabs.extra.EXTRA_ENABLE_INSTANT_APPS", true)
    }
    context.startActivity(intent)
}

actual fun logError(tag: String, message: String, throwable: Throwable?) {
    android.util.Log.e(tag, message, throwable)
    runCatching {
        val dir = java.io.File(appContext?.filesDir ?: return, "logs").apply { mkdirs() }
        val stack = throwable?.stackTraceToString() ?: ""
        dir.resolve("error.log").appendText("${java.time.LocalDateTime.now()} [$tag] $message\n$stack\n\n")
    }
}

actual fun readAppLogs(): ByteArray? {
    val dir = java.io.File(appContext?.filesDir ?: return null, "logs")
    val text = dir.listFiles()
        ?.sortedBy { it.name }
        ?.joinToString("\n\n") { f ->
            "===== ${f.name} =====\n" + runCatching { f.readText() }.getOrDefault("(unreadable)")
        }.orEmpty()
    return text.ifBlank { null }?.encodeToByteArray()
}


actual fun startIncomingCallRingtone(): () -> Unit {
    val context = appContext ?: return {}
    val ringtone = runCatching {
        android.media.RingtoneManager.getRingtone(
            context,
            android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
        ).apply { isLooping = true }
    }.getOrNull() ?: return {}
    runCatching { ringtone.play() }
    return { runCatching { if (ringtone.isPlaying) ringtone.stop() } }
}

actual fun appVersionName(): String = runCatching {
    val context = appContext ?: return com.matrix.messenger.build.BuildVersion.NAME
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    @Suppress("DEPRECATION")
    info.versionName ?: com.matrix.messenger.build.BuildVersion.NAME
}.getOrDefault(com.matrix.messenger.build.BuildVersion.NAME)

actual fun vibrateIncomingCall() {
    val context = appContext ?: return
    runCatching {
        val vibrator = vibratorOf(context) ?: return
        if (!vibrator.hasVibrator()) return
        // The classic ringtone pattern of a phone (0.5 s / 0.5 s / 1 s).
        val pattern = longArrayOf(0, 500, 500, 1000)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, -1)
        }
    }
}

/** The vibrator of the device (the manager service since Android 12). */
private fun vibratorOf(context: Context): android.os.Vibrator? {
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        val manager = context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE)
            as? android.os.VibratorManager
        return manager?.defaultVibrator
    }
    @Suppress("DEPRECATION")
    return context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
}

actual suspend fun compressImage(path: String, maxDimension: Int, quality: Int): String? {
    val context = appContext ?: return null
    return runCatching {
        val bytes = readFileBytes(path)
        val source = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return@runCatching null
        val longest = maxOf(source.width, source.height)
        val scale = if (longest > maxDimension) maxDimension.toFloat() / longest else 1f
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = android.graphics.Bitmap.createScaledBitmap(source, width, height, true)
        val dir = java.io.File(context.cacheDir, "compressed").apply { mkdirs() }
        val out = java.io.File(dir, "image-${System.currentTimeMillis()}.jpg")
        java.io.FileOutputStream(out).use { stream ->
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, stream)
        }
        if (scaled != source) scaled.recycle()
        source.recycle()
        out.absolutePath
    }.getOrNull()
}

actual fun botsDirectory(): String {
    val context = appContext ?: error("Application context not initialized")
    return java.io.File(context.filesDir, "bots").apply { mkdirs() }.absolutePath
}

actual fun saveBotTemplate(fileName: String, content: String): String? {
    val context = appContext ?: return null
    return runCatching {
        val dir = java.io.File(context.filesDir, "bots").apply { mkdirs() }
        val file = java.io.File(dir, fileName)
        file.writeText(content)
        file.absolutePath
    }.getOrNull()
}

actual val supportsDirectInstall: Boolean = true

actual suspend fun downloadReleaseAsset(
    url: String,
    fileName: String,
    onProgress: (Long, Long) -> Unit
): String? {
    val context = appContext ?: return null
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            connection.connect()
            if (connection.responseCode !in 200..299) {
                connection.disconnect()
                return@runCatching null
            }
            val total = connection.contentLength.toLong()
            val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
            val target = java.io.File(dir, fileName)
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress(copied, total)
                    }
                }
            }
            connection.disconnect()
            target.absolutePath
        }.getOrNull()
    }
}

actual fun openInstaller(path: String, mimeType: String): Boolean {
    val context = appContext ?: return false
    return runCatching {
        val file = java.io.File(path)
        // The installer needs read access to the file: the provider of the app
        // gives it for one intent.
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.onFailure {
        logError("Platform", "The installer could not be opened", it)
    }.getOrDefault(false)
}

actual suspend fun saveMediaToGallery(path: String, fileName: String, mimeType: String): Boolean {    val context = appContext ?: return false
    return runCatching {
        val bytes = readFileBytes(path)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(
                    android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_PICTURES + "/MatrixTalk"
                )
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
            values.clear()
            values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            // Before Android 10 the gallery needs a runtime permission we do not
            // ask for: the file goes to the app-specific pictures folder.
            val dir = java.io.File(
                context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES),
                "MatrixTalk"
            ).apply { mkdirs() }
            java.io.File(dir, fileName).writeBytes(bytes)
        }
        true
    }.getOrDefault(false)
}

actual fun setMessageNotificationsEnabled(enabled: Boolean) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
        if (enabled) reconcilePushRegistration() else stopPushNotifications()
    }
}

actual suspend fun listScreenSources(): List<ScreenSource> = emptyList()

actual fun screenShareUsesPicker(): Boolean = false

actual fun startCallScreenShareForeground(title: String?) {
    val context = appContext ?: return
    com.matrix.messenger.service.CallScreenShareService.start(context, title)
}

actual fun stopCallScreenShareForeground() {
    val context = appContext ?: return
    com.matrix.messenger.service.CallScreenShareService.stop(context)
}

fun resolveFileInfo(context: Context, uri: Uri): FileResult? {
    var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    var size = -1L
    var mimeType = context.contentResolver.getType(uri).orEmpty()

    if (uri.scheme == "content") {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
    } else {
        val file = java.io.File(uri.path ?: return null)
        if (!file.exists()) return null
        name = file.name
        size = file.length()
    }
    if (mimeType.isBlank()) {
        val extension = name.substringAfterLast('.', "").lowercase()
        mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
    }

    return FileResult(path = uri.toString(), name = name, size = size, mimeType = mimeType)
}

actual fun startLiveLocationForeground(durationMs: Long, description: String?, roomId: String?) {
    val context = appContext ?: return
    com.matrix.messenger.service.LiveLocationService.start(context, durationMs, description, roomId)
}

actual fun startVoiceBroadcastForeground(description: String?, roomId: String?) {
    val context = appContext ?: return
    com.matrix.messenger.service.VoiceBroadcastService.start(context, description, roomId)
}

actual fun stopVoiceBroadcastForeground() {
    val context = appContext ?: return
    com.matrix.messenger.service.VoiceBroadcastService.stop(context)
}

actual fun stopLiveLocationForeground() {
    val context = appContext ?: return
    com.matrix.messenger.service.LiveLocationService.stop(context)
}

actual fun startGroupCallForeground(title: String?) {
    val context = appContext ?: return
    com.matrix.messenger.service.GroupCallService.start(context, title)
}

actual fun stopGroupCallForeground() {
    val context = appContext ?: return
    com.matrix.messenger.service.GroupCallService.stop(context)
}
