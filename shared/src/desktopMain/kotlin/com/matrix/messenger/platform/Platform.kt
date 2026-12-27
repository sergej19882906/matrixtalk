package com.matrix.messenger.platform

import com.matrix.messenger.i18n.currentStrings
import de.connect2x.trixnity.client.RepositoriesModule
import de.connect2x.trixnity.client.store.repository.inMemory
import de.connect2x.trixnity.client.store.repository.room.room
import java.awt.Desktop
import com.matrix.messenger.data.call.CallSignalingCommand
import java.awt.FileDialog
import java.io.File
import javax.swing.filechooser.FileNameExtensionFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import javax.swing.JFrame
import javax.swing.JFileChooser

actual class PlatformContext

private fun pickFile(allowedTypes: List<String>): FileResult? {
    val chooser = JFileChooser().apply {
        dialogTitle = currentStrings.filePickerTitle
        isMultiSelectionEnabled = false
        val extensions = allowedTypes.flatMap { type ->
            when (type) {
                "image/*" -> listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "tif", "tiff")
                "video/*" -> listOf("mp4", "avi", "mkv", "webm")
                "audio/*" -> listOf("mp3", "ogg", "wav", "flac", "aac")
                else -> emptyList()
            }
        }.distinct()
        if (extensions.isNotEmpty()) {
            fileFilter = FileNameExtensionFilter(currentStrings.fileFilterName, *extensions.toTypedArray())
        }
    }

    val result = chooser.showOpenDialog(null)
    if (result != JFileChooser.APPROVE_OPTION) return null

    val file = chooser.selectedFile ?: return null
    val mimeType = when (file.extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png", "gif", "webp", "bmp", "tif", "tiff" -> "image/${file.extension.lowercase()}"
        "mp4", "avi", "mkv", "webm" -> "video/${file.extension.lowercase()}"
        "mp3", "ogg", "wav", "flac", "aac" -> "audio/${file.extension.lowercase()}"
        else -> "application/octet-stream"
    }

    return FileResult(
        path = file.absolutePath,
        name = file.name,
        size = file.length(),
        mimeType = mimeType
    )
}

@Composable
actual fun rememberFilePicker(
    allowedTypes: List<String>,
    onFilePicked: (FileResult) -> Unit
): () -> Unit = remember(allowedTypes, onFilePicked) {
    {
        pickFile(allowedTypes)?.let(onFilePicked)
    }
}

actual suspend fun pushServiceStatusText(): String? = null

actual fun platformLabel(): String =
    "Desktop · ${System.getProperty("os.name")?.substringBefore(' ') ?: "Unknown OS"}"

actual fun openUrl(url: String) {
    if (Desktop.isDesktopSupported()) {
        Desktop.getDesktop().browse(java.net.URI(url))
    }
}

actual fun screenSharingSupported(): Boolean = true

@Composable
actual fun rememberScreenSharePermission(onResult: (Boolean) -> Unit): () -> Unit = {
    // Desktop picks the screen or window in the call UI itself, so there is
    // nothing to ask the system for.
    onResult(true)
}

actual fun screenShareUsesPicker(): Boolean = true

actual fun startCallScreenShareForeground(title: String?) = Unit

actual fun stopCallScreenShareForeground() = Unit

actual fun openLocalFile(path: String) {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    val file = java.io.File(path)
    if (desktop.isSupported(Desktop.Action.OPEN)) {
        try {
            // The system file association — what "open attachment" means. Unlike
            // browse(URI), open() accepts plain paths with spaces/Cyrillic safely.
            desktop.open(file)
        } catch (t: Throwable) {
            // Rare association gaps: fall back to the shell handler.
            desktop.browse(file.toURI())
        }
    } else {
        desktop.browse(file.toURI())
    }
}

actual fun exportFile(fileName: String, bytes: ByteArray) {
    val chooser = JFileChooser().apply {
        dialogTitle = currentStrings.saveFileTitle
        selectedFile = File(fileName)
    }
    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
        val file = chooser.selectedFile
        File(file.absolutePath.let { if (it.contains('.')) it else "$it.txt" }).writeBytes(bytes)
    }
}

actual fun readFileBytes(path: String): ByteArray = File(path).readBytes()

actual fun writeFileBytes(path: String, bytes: ByteArray) {
    File(path).writeBytes(bytes)
}

actual fun attachmentsDir(): String {
    val home = System.getProperty("user.home") ?: error("user.home is not set")
    return File(home, ".matrixtalk/attachments").apply { mkdirs() }.absolutePath
}

actual fun sessionStorePath(): String {
    val home = System.getProperty("user.home") ?: error("user.home is not set")
    val dir = File(home, ".matrixtalk").apply { mkdirs() }
    return File(dir, "session.preferences_pb").absolutePath
}

actual fun openTrixnityRepositoriesModule(directory: String): de.connect2x.trixnity.client.RepositoriesModule {
    val dir = File(directory).apply { mkdirs() }
    val builder = androidx.room3.Room.databaseBuilder<
        de.connect2x.trixnity.client.store.repository.room.TrixnityRoomDatabase
    >(
        name = File(dir, "trixnity.db").absolutePath,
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

actual fun readAppLogs(): ByteArray? {
    val dir = java.io.File(
        System.getProperty("user.home") ?: return null,
        ".matrixtalk/logs"
    )
    val text = dir.listFiles()
        ?.sortedBy { it.name }
        ?.joinToString("\n\n") { f ->
            "===== ${f.name} =====\n" + runCatching { f.readText() }.getOrDefault("(unreadable)")
        }.orEmpty()
    return text.ifBlank { null }?.encodeToByteArray()
}


actual fun logError(tag: String, message: String, throwable: Throwable?) {
    val logDir = File(
        System.getProperty("user.home") ?: error("user.home is not set"),
        ".matrixtalk/logs"
    ).apply { mkdirs() }
    val details = throwable?.let { "\n${it.stackTraceToString()}" }.orEmpty()
    val entry = "${java.time.LocalDateTime.now()} [$tag] $message$details\n"
    logDir.resolve("error.log").appendText(entry)
    System.err.print(entry)
}

/**
 * Synthesized two-tone ringback (440/480 Hz, classic call tone) played in a loop —
 * desktop builds ship no audio assets.
 */
actual fun startIncomingCallRingtone(): () -> Unit {
    val sampleRate = 8000
    val toneSeconds = 2
    val samples = sampleRate * toneSeconds
    val pcm = ByteArray(samples * 2) // 16-bit mono
    for (i in 0 until samples) {
        val t = i.toDouble() / sampleRate
        val freq = if (i < samples / 2) 440.0 else 480.0
        val value = (kotlin.math.sin(2 * kotlin.math.PI * freq * t) * 12000).toInt()
        pcm[i * 2] = (value and 0xFF).toByte()
        pcm[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
    }
    val format = javax.sound.sampled.AudioFormat(
        sampleRate.toFloat(), 16, 1, true, false
    )
    val audioIn = javax.sound.sampled.AudioInputStream(
        java.io.ByteArrayInputStream(pcm), format, samples.toLong()
    )
    val clip = runCatching {
        javax.sound.sampled.AudioSystem.getClip().apply {
            open(audioIn)
            loop(javax.sound.sampled.Clip.LOOP_CONTINUOUSLY)
        }
    }.getOrNull() ?: return {}
    return {
        runCatching {
            clip.stop()
            clip.close()
        }
    }
}

actual fun appVersionName(): String = com.matrix.messenger.build.BuildVersion.NAME

actual fun vibrateIncomingCall() {
    // Desktop has no vibration motor; the ringtone is the only signal.
    runCatching { java.awt.Toolkit.getDefaultToolkit().beep() }
}

actual suspend fun compressImage(path: String, maxDimension: Int, quality: Int): String? {
    return runCatching {
        val source = javax.imageio.ImageIO.read(File(path)) ?: return@runCatching null
        val longest = maxOf(source.width, source.height)
        val scale = if (longest > maxDimension) maxDimension.toDouble() / longest else 1.0
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = java.awt.image.BufferedImage(
            width,
            height,
            java.awt.image.BufferedImage.TYPE_INT_RGB
        )
        val graphics = scaled.createGraphics()
        try {
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        val out = File(System.getProperty("java.io.tmpdir"), "matrixtalk-image-${System.currentTimeMillis()}.jpg")
        javax.imageio.ImageIO.write(scaled, "jpg", out)
        out.absolutePath
    }.getOrNull()
}

actual suspend fun saveMediaToGallery(path: String, fileName: String, mimeType: String): Boolean {
    return runCatching {
        val home = System.getProperty("user.home") ?: error("user.home is not set")
        val dir = File(home, "Pictures/MatrixTalk").apply { mkdirs() }
        File(dir, fileName).writeBytes(readFileBytes(path))
        true
    }.getOrDefault(false)
}

actual fun botsDirectory(): String {
    val home = System.getProperty("user.home") ?: error("user.home is not set")
    return File(home, ".matrixtalk/bots").apply { mkdirs() }.absolutePath
}

actual fun saveBotTemplate(fileName: String, content: String): String? {
    return runCatching {
        val dir = botsDirectory()
        val file = File(dir, fileName)
        file.writeText(content)
        file.absolutePath
    }.getOrNull()
}

/** The desktop packages are installed by the user; the app only opens the page. */
actual val supportsDirectInstall: Boolean = false

actual suspend fun downloadReleaseAsset(
    url: String,
    fileName: String,
    onProgress: (Long, Long) -> Unit
): String? {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            connection.connect()
            if (connection.responseCode !in 200..299) {
                connection.disconnect()
                return@runCatching null
            }
            val total = connection.contentLength.toLong()
            val home = System.getProperty("user.home") ?: error("user.home is not set")
            val dir = File(home, ".matrixtalk/downloads").apply { mkdirs() }
            val target = File(dir, fileName)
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

actual fun openInstaller(path: String, mimeType: String): Boolean = false

actual fun setMessageNotificationsEnabled(enabled: Boolean) = Unit

actual suspend fun listScreenSources(): List<ScreenSource> = runCatching {
    val capturer = dev.onvoid.webrtc.media.video.desktop.ScreenCapturer()
    try {
        capturer.getDesktopSources().map { ScreenSource(id = it.id, title = it.title) }
    } finally {
        runCatching { capturer.dispose() }
    }
}.getOrDefault(emptyList())

// Desktop has no background service concept and cannot broadcast location anyway.
actual fun startLiveLocationForeground(durationMs: Long, description: String?, roomId: String?) = Unit

actual fun stopLiveLocationForeground() = Unit

// Desktop has no background service requirement for recording; broadcast runs while the app is open.
actual fun startVoiceBroadcastForeground(description: String?, roomId: String?) = Unit

actual fun stopVoiceBroadcastForeground() = Unit

// Desktop keeps the call while the window is open; there is no background service.
actual fun startGroupCallForeground(title: String?) = Unit

actual fun stopGroupCallForeground() = Unit
