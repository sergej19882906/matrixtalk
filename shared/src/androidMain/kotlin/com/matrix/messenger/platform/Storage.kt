package com.matrix.messenger.platform

import java.io.File

actual fun pathExists(path: String): Boolean = File(path).exists()

actual fun ensureDirectory(path: String): Boolean =
    File(path).let { it.isDirectory || it.mkdirs() && it.isDirectory }

actual fun joinPath(parent: String, vararg children: String): String =
    File(parent, children.joinToString("/")).path

actual fun moveDirectory(source: String, target: String): Boolean {
    val from = File(source)
    val to = File(target)
    if (!from.exists()) return true
    to.parentFile?.mkdirs()
    // Same-volume rename is atomic: an interrupted migration leaves either the old or the new tree.
    if (!to.exists() && from.renameTo(to)) return true
    val copied = runCatching { from.copyRecursively(to, overwrite = true) }.getOrDefault(false)
    return copied && deleteDirectory(source)
}

actual fun deleteDirectory(path: String): Boolean = File(path).let { !it.exists() || it.deleteRecursively() }

actual fun accountsRootDirectory(): String {
    val context = appContext ?: error("Application context not initialized")
    return File(context.filesDir, "accounts").apply { mkdirs() }.absolutePath
}

actual fun legacyRealmDirectory(): String {
    val context = appContext ?: error("Application context not initialized")
    return File(context.filesDir, "realm").absolutePath
}
