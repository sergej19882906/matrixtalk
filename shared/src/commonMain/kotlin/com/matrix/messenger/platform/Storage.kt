package com.matrix.messenger.platform

/** True when a file or directory exists at [path]. */
expect fun pathExists(path: String): Boolean

/** Creates [path] with missing parents; false when no directory exists there afterwards. */
expect fun ensureDirectory(path: String): Boolean

/** Joins [children] to [parent] with the platform separator. */
expect fun joinPath(parent: String, vararg children: String): String

/**
 * Moves a directory tree: rename when the target is absent, otherwise copy + delete.
 * Returns false and keeps the source when its content could not be moved completely.
 */
expect fun moveDirectory(source: String, target: String): Boolean

/** Recursive best-effort delete; true when nothing is left at [path]. */
expect fun deleteDirectory(path: String): Boolean

/** Root of per-account data (accounts/ under the app data directory). */
expect fun accountsRootDirectory(): String

/** The Trixnity store shared by every session before multi-account (migration source only). */
expect fun legacyRealmDirectory(): String
