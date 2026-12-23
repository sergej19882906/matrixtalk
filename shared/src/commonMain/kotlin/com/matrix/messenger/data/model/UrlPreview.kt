package com.matrix.messenger.data.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Metadata of a link, as the homeserver's preview endpoint returned it (OpenGraph). */
data class UrlPreview(
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val siteName: String? = null,
) {
    val site: String get() = siteName ?: url.substringAfter("://").substringBefore('/')
}

/** The first http(s) link of a message body, without trailing punctuation. */
fun firstHttpUrl(text: String): String? {
    val match = Regex("""https?://[^\s<>"']+""").find(text) ?: return null
    return match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}').
        takeIf { it.length > "https://".length }
}

/** Reads the OpenGraph fields of a preview response; null when it has nothing to show. */
fun parseUrlPreview(url: String, body: JsonObject): UrlPreview? {
    fun field(name: String): String? =
        (body[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    // og:image is a string in the spec, but some servers wrap it in an object.
    val image = when (val element = body["og:image"]) {
        is JsonPrimitive -> element.contentOrNull?.takeIf { it.isNotBlank() }
        is JsonObject -> (element["url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        else -> null
    }
    val preview = UrlPreview(
        url = url,
        title = field("og:title"),
        description = field("og:description"),
        imageUrl = image,
        siteName = field("og:site_name"),
    )
    return preview.takeIf { it.title != null || it.description != null || it.imageUrl != null }
}
