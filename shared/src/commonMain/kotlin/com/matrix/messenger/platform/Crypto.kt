package com.matrix.messenger.platform

/** [size] cryptographically secure random bytes (keys, IVs). */
expect fun randomBytes(size: Int): ByteArray

/** URL-safe unpadded base64 (Matrix crypto encoding). */
expect fun encodeUnpaddedBase64Url(bytes: ByteArray): String

/** The SHA-256 hash of [bytes], as the unpadded standard base64 the MatrixRTC identity uses. */
expect fun sha256UnpaddedBase64(bytes: ByteArray): String
