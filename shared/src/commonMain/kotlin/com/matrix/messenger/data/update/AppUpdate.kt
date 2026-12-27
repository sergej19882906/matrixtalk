package com.matrix.messenger.data.update

import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.data.repository.createProxyHttpClientFactory
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The repository of the releases of the app on GitHub. */
const val RELEASE_REPOSITORY = "sergej19882906/matrixtalk"

/** The API of GitHub for the releases of the repository. */
private const val RELEASE_API = "https://api.github.com/repos/$RELEASE_REPOSITORY/releases/latest"

/** One file of a release (the APK, the MSI, the DEB, the DMG, the AppImage). */
data class ReleaseAsset(
    /** The name of the file. */
    val name: String,
    /** The address the file is downloaded from. */
    val url: String,
    /** The size of the file in bytes. */
    val size: Long,
)

/** A release of the app on GitHub. */
data class AppRelease(
    /** The tag of the release ("v1.64.1"). */
    val tag: String,
    /** The version without the tag ("1.64.1"). */
    val version: String,
    /** The name of the release. */
    val title: String,
    /** The notes of the release (Markdown). */
    val notes: String,
    /** The page of the release. */
    val url: String,
    /** When the release was published (epoch millis). */
    val publishedAt: Long,
    /** The files of the release. */
    val assets: List<ReleaseAsset>,
) {
    /** The file of the release for the platform (null when there is none). */
    fun assetFor(suffixes: List<String>): ReleaseAsset? =
        assets.firstOrNull { asset -> suffixes.any { asset.name.endsWith(it, ignoreCase = true) } }
}

/**
 * The checker of the updates: it asks GitHub for the latest release of the app.
 *
 * The request goes through the proxy of the user, and the answer of GitHub is
 * the public release API (no token, so the limit of the API applies).
 */
class UpdateChecker(
    /** The version of the app that is running. */
    private val currentVersion: String,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** The latest release of the app; null when the check did not work. */
    suspend fun latestRelease(): AppRelease? {
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        // The client goes through the proxy of the user; it needs no token.
        val factory = createProxyHttpClientFactory(proxy)
        val client = factory { }
        try {
            val response = runCatching {
                client.get(RELEASE_API) {
                    header(HttpHeaders.UserAgent, "MatrixTalk")
                    header(HttpHeaders.Accept, "application/vnd.github+json")
                }
            }.getOrNull() ?: return null
            // GitHub answers 403 when the limit of the API is reached.
            if (response.status.value != 200) return null
            val body = runCatching { response.bodyAsText() }.getOrNull() ?: return null
            return parseRelease(body)
        } finally {
            client.close()
        }
    }

    /** The release of the answer of GitHub. */
    internal fun parseRelease(body: String): AppRelease? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val assets = root["assets"]?.jsonArray.orEmpty().mapNotNull { element ->
            val asset = element as? JsonObject ?: return@mapNotNull null
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            ReleaseAsset(
                name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                url = url,
                size = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }
        return AppRelease(
            tag = tag,
            version = tag.removePrefix("v"),
            title = root["name"]?.jsonPrimitive?.contentOrNull ?: tag,
            notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            url = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull
                ?.let { published -> runCatching { Instant.parse(published).toEpochMilliseconds() }.getOrNull() }
                ?: 0L,
            assets = assets,
        )
    }

    /** Whether the release of GitHub is newer than the running version. */
    fun isNewer(release: AppRelease): Boolean = isNewerVersion(release.version, currentVersion)
}

/**
 * Whether the candidate version is newer than the current one.
 *
 * The versions are three numbers ("1.64.1"); a pre-release suffix ("-beta1")
 * is ignored.
 */
fun isNewerVersion(candidate: String, current: String): Boolean {
    val left = versionParts(candidate)
    val right = versionParts(current)
    val length = maxOf(left.size, right.size)
    for (index in 0 until length) {
        val a = left.getOrElse(index) { 0 }
        val b = right.getOrElse(index) { 0 }
        if (a != b) return a > b
    }
    return false
}

/** The numbers of a version. */
private fun versionParts(version: String): List<Int> =
    version.removePrefix("v").substringBefore('-').split(".").map { part ->
        part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }
