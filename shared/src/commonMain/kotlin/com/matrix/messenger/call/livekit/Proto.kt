package com.matrix.messenger.call.livekit

/**
 * Reader for the protobuf wire format (https://protobuf.dev/programming-guides/encoding/).
 *
 * Covers what the LiveKit signalling messages use: varints, fixed 32/64-bit values and
 * length-delimited data. Fields the reader does not know are skipped, so answers of a
 * newer server stay readable.
 */
internal class ProtoReader private constructor(
    private val bytes: ByteArray,
    private var position: Int,
    private val limit: Int,
) {
    constructor(bytes: ByteArray) : this(bytes, 0, bytes.size)

    /** Wire type of the field returned by the last [nextField]. */
    var wireType: Int = 0
        private set

    val exhausted: Boolean get() = position >= limit

    /** Reads the next tag and returns its field number, or -1 when the message is at its end. */
    fun nextField(): Int {
        if (exhausted) return -1
        val tag = readVarint()
        wireType = (tag and 0x7).toInt()
        return (tag ushr 3).toInt()
    }

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            check(position < limit) { "Truncated varint" }
            val byte = bytes[position++].toInt()
            result = result or ((byte and 0x7F).toLong() shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
            check(shift <= 63) { "Varint is longer than 64 bits" }
        }
    }

    fun readFixed32(): Int {
        check(position + 4 <= limit) { "Truncated fixed32" }
        val value = (bytes[position].toInt() and 0xFF) or
            ((bytes[position + 1].toInt() and 0xFF) shl 8) or
            ((bytes[position + 2].toInt() and 0xFF) shl 16) or
            ((bytes[position + 3].toInt() and 0xFF) shl 24)
        position += 4
        return value
    }

    fun readFixed64(): Long {
        check(position + 8 <= limit) { "Truncated fixed64" }
        var value = 0L
        for (index in 7 downTo 0) {
            value = (value shl 8) or (bytes[position + index].toLong() and 0xFF)
        }
        position += 8
        return value
    }

    /** Length of the next length-delimited value; the position moves to the start of the value. */
    fun readLength(): Int {
        val length = readVarint()
        check(length in 0..Int.MAX_VALUE.toLong() && position + length <= limit) { "Truncated bytes" }
        return length.toInt()
    }

    fun readBytes(): ByteArray {
        val length = readLength()
        return bytes.copyOfRange(position, position + length).also { position += length }
    }

    fun readString(): String = decodeUtf8(readBytes())

    /** Returns a reader limited to the bytes of a nested message. */
    fun readMessage(): ProtoReader {
        val length = readLength()
        val end = position + length
        val nested = ProtoReader(bytes, position, end)
        position = end
        return nested
    }

    /** Skips the value of the current field, whatever its type. */
    fun skip() {
        when (wireType) {
            WIRE_VARINT -> readVarint()
            WIRE_FIXED64 -> readFixed64()
            WIRE_LENGTH -> readBytes()
            WIRE_FIXED32 -> readFixed32()
            WIRE_START_GROUP -> {
                while (true) {
                    val field = nextField()
                    check(field != -1) { "Unterminated group" }
                    if (field == 0) break
                    skip()
                }
            }
            else -> error("Unknown wire type $wireType")
        }
    }

    companion object {
        const val WIRE_VARINT = 0
        const val WIRE_FIXED64 = 1
        const val WIRE_LENGTH = 2
        const val WIRE_START_GROUP = 3
        const val WIRE_END_GROUP = 4
        const val WIRE_FIXED32 = 5

        /** UTF-8 without depending on a JVM class, so the codec stays portable. */
        fun decodeUtf8(bytes: ByteArray): String {
            val out = StringBuilder(bytes.size)
            var index = 0
            while (index < bytes.size) {
                val first = bytes[index++].toInt() and 0xFF
                when {
                    first < 0x80 -> out.append(first.toChar())
                    first shr 5 == 0b110 && index < bytes.size -> {
                        out.append(((first and 0x1F) shl 6 or (bytes[index++].toInt() and 0x3F)).toChar())
                    }
                    first shr 4 == 0b1110 && index + 1 < bytes.size -> {
                        val code = (first and 0x0F) shl 12 or
                            (bytes[index++].toInt() and 0x3F shl 6) or
                            (bytes[index++].toInt() and 0x3F)
                        out.append(code.toChar())
                    }
                    first shr 3 == 0b11110 && index + 2 < bytes.size -> {
                        var code = (first and 0x07) shl 18 or
                            (bytes[index++].toInt() and 0x3F shl 12) or
                            (bytes[index++].toInt() and 0x3F shl 6) or
                            (bytes[index++].toInt() and 0x3F)
                        code -= 0x10000
                        out.append((0xD800 + (code shr 10)).toChar())
                        out.append((0xDC00 + (code and 0x3FF)).toChar())
                    }
                    else -> out.append('\uFFFD')
                }
            }
            return out.toString()
        }

        fun encodeUtf8(text: String): ByteArray {
            // Every character takes at most three bytes, a surrogate pair four for two.
            val out = ByteArray(text.length * 3 + 3)
            var size = 0
            var index = 0
            while (index < text.length) {
                var code = text[index++].code
                if (code in 0xD800..0xDBFF && index < text.length) {
                    val low = text[index].code
                    if (low in 0xDC00..0xDFFF) {
                        code = 0x10000 + ((code - 0xD800) shl 10) + (low - 0xDC00)
                        index++
                    }
                }
                when {
                    code < 0x80 -> out[size++] = code.toByte()
                    code < 0x800 -> {
                        out[size++] = (0xC0 or (code shr 6)).toByte()
                        out[size++] = (0x80 or (code and 0x3F)).toByte()
                    }
                    code < 0x10000 -> {
                        out[size++] = (0xE0 or (code shr 12)).toByte()
                        out[size++] = (0x80 or (code shr 6 and 0x3F)).toByte()
                        out[size++] = (0x80 or (code and 0x3F)).toByte()
                    }
                    else -> {
                        out[size++] = (0xF0 or (code shr 18)).toByte()
                        out[size++] = (0x80 or (code shr 12 and 0x3F)).toByte()
                        out[size++] = (0x80 or (code shr 6 and 0x3F)).toByte()
                        out[size++] = (0x80 or (code and 0x3F)).toByte()
                    }
                }
            }
            return out.copyOf(size)
        }
    }
}

/** Writer for the protobuf wire format, the counterpart of [ProtoReader]. */
internal class ProtoWriter {
    private var buffer = ByteArray(256)
    private var size = 0

    private fun ensure(extra: Int) {
        if (size + extra > buffer.size) {
            buffer = buffer.copyOf(maxOf(buffer.size * 2, size + extra))
        }
    }

    private fun emit(byte: Int) {
        ensure(1)
        buffer[size++] = byte.toByte()
    }

    fun writeVarint(value: Long) {
        var remaining = value
        while (true) {
            if (remaining and 0x7FL.inv() == 0L) {
                emit(remaining.toInt())
                return
            }
            emit(((remaining and 0x7F) or 0x80).toInt())
            remaining = remaining ushr 7
        }
    }

    private fun tag(field: Int, wireType: Int) = writeVarint(((field shl 3) or wireType).toLong())

    fun writeVarintField(field: Int, value: Long) {
        tag(field, ProtoReader.WIRE_VARINT)
        writeVarint(value)
    }

    fun writeBoolField(field: Int, value: Boolean) = writeVarintField(field, if (value) 1 else 0)

    fun writeFixed32Field(field: Int, value: Int) {
        tag(field, ProtoReader.WIRE_FIXED32)
        ensure(4)
        buffer[size++] = (value and 0xFF).toByte()
        buffer[size++] = (value shr 8 and 0xFF).toByte()
        buffer[size++] = (value shr 16 and 0xFF).toByte()
        buffer[size++] = (value shr 24 and 0xFF).toByte()
    }

    fun writeFixed64Field(field: Int, value: Long) {
        tag(field, ProtoReader.WIRE_FIXED64)
        ensure(8)
        for (shift in 0 until 64 step 8) {
            buffer[size++] = (value shr shift and 0xFF).toByte()
        }
    }

    fun writeBytesField(field: Int, value: ByteArray) {
        tag(field, ProtoReader.WIRE_LENGTH)
        writeVarint(value.size.toLong())
        ensure(value.size)
        value.copyInto(buffer, size)
        size += value.size
    }

    fun writeStringField(field: Int, value: String) = writeBytesField(field, ProtoReader.encodeUtf8(value))

    fun writeMessageField(field: Int, block: ProtoWriter.() -> Unit) {
        val nested = ProtoWriter().apply(block)
        tag(field, ProtoReader.WIRE_LENGTH)
        writeVarint(nested.size.toLong())
        ensure(nested.size)
        nested.buffer.copyInto(buffer, size, 0, nested.size)
        size += nested.size
    }

    fun toByteArray(): ByteArray = buffer.copyOf(size)
}
