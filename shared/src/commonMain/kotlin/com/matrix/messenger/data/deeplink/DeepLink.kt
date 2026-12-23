package com.matrix.messenger.data.deeplink

/** Parsed Matrix link (matrix.to or matrix: URI). */
sealed interface DeepLink {
    /** Room by id (!...) or alias (#...); optional event to highlight. */
    data class Room(val target: String, val eventId: String? = null) : DeepLink

    /** User profile or direct-chat target (@...). */
    data class User(val userId: String) : DeepLink
}

private const val MAX_LINK_LENGTH = 2048

/**
 * Parses element-style links without network access:
 *  - https://matrix.to/#/!room:server/$event
 *  - https://matrix.to/#/#alias:server
 *  - https://matrix.to/#/@user:server
 *  - matrix:roomid/roomid:server/e/eventid
 *  - matrix:r/alias:server
 *  - matrix:u/user:server
 * Malformed or unsafe input returns null.
 */
fun parseDeepLink(raw: String?): DeepLink? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty() || value.length > MAX_LINK_LENGTH) return null
    val lower = value.lowercase()
    return when {
        lower.startsWith("https://matrix.to/#/") || lower.startsWith("http://matrix.to/#/") ->
            parseMatrixTo(value)
        lower.startsWith("matrix:") && !lower.startsWith("matrix://") ->
            parseMatrixUri(value.removePrefix("matrix:").substringBefore('?'))
        lower.startsWith("matrix://") ->
            parseMatrixUri(value.removePrefix("matrix://").substringBefore('?'))
        else -> null
    }
}

private fun parseMatrixTo(value: String): DeepLink? {
    val hashIndex = value.indexOf("#/")
    if (hashIndex < 0) return null
    val fragment = value.substring(hashIndex + 2).substringBefore('?').trim('/')
    if (fragment.isEmpty()) return null
    val segments = fragment.split('/').map { percentDecode(it) }
    val target = segments.firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
    val rest = segments.drop(1).filter { it.isNotEmpty() }
    if (rest.size > 1) return null
    val event = rest.firstOrNull()
    return when {
        target.startsWith("!") || target.startsWith("#") -> {
            if (!validRoomOrAlias(target)) return null
            if (event != null && !validEventId(event)) return null
            DeepLink.Room(target, event)
        }
        target.startsWith("@") -> if (validUserId(target)) DeepLink.User(target) else null
        else -> null
    }
}

private fun parseMatrixUri(rest: String): DeepLink? {
    val path = rest.trimStart('/').trim('/')
    if (path.isEmpty()) return null
    val segments = path.split('/').map { percentDecode(it) }.filter { it.isNotEmpty() }
    if (segments.isEmpty()) return null
    return when (segments[0].lowercase()) {
        "r" -> {
            val alias = segments.getOrNull(1) ?: return null
            val withSigil = if (alias.startsWith("#")) alias else "#$alias"
            if (!validRoomOrAlias(withSigil)) return null
            DeepLink.Room(withSigil)
        }
        "roomid" -> {
            val room = segments.getOrNull(1) ?: return null
            val withSigil = if (room.startsWith("!")) room else "!$room"
            if (!validRoomOrAlias(withSigil)) return null
            val event = segments.indexOfFirst { it.equals("e", ignoreCase = true) }
                .takeIf { it >= 0 }
                ?.let { segments.getOrNull(it + 1) }
                ?.let { if (it.startsWith("$")) it else "$$it" }
            if (event != null && !validEventId(event)) return null
            DeepLink.Room(withSigil, event)
        }
        "u" -> {
            val user = segments.getOrNull(1) ?: return null
            val withSigil = if (user.startsWith("@")) user else "@$user"
            if (validUserId(withSigil)) DeepLink.User(withSigil) else null
        }
        else -> null
    }
}

private fun validRoomOrAlias(value: String): Boolean =
    value.length in 3..512 &&
        (value.startsWith("!") || value.startsWith("#")) &&
        value.contains(':') &&
        value.none { it.isWhitespace() || it.code < 32 || it.code == 127 }

private fun validEventId(value: String): Boolean =
    value.length in 2..512 && value.startsWith("$") &&
        value.none { it.isWhitespace() || it.code < 32 || it.code == 127 }

private fun validUserId(value: String): Boolean =
    value.length in 4..512 && value.startsWith("@") &&
        value.drop(1).contains(':') &&
        value.none { it.isWhitespace() || it.code < 32 || it.code == 127 }

private fun percentDecode(input: String): String {
    if ('%' !in input) return input
    val bytes = mutableListOf<Byte>()
    var i = 0
    while (i < input.length) {
        val c = input[i]
        if (c == '%' && i + 2 < input.length) {
            val hi = hexDigit(input[i + 1])
            val lo = hexDigit(input[i + 2])
            if (hi >= 0 && lo >= 0) {
                bytes.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        c.toString().encodeToByteArray().forEach { bytes.add(it) }
        i++
    }
    return bytes.toByteArray().decodeToString()
}

private fun hexDigit(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}
