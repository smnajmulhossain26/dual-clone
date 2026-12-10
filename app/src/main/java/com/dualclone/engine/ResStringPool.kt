package com.dualclone.engine

import java.io.ByteArrayOutputStream

/**
 * Parser and serializer for Android's binary string pool format
 * (ResStringPool). The same format is used inside binary AndroidManifest.xml
 * (AXML) and inside resources.arsc, so both editors share this class.
 *
 * Supports UTF-8 and UTF-16 pools. Style data (rarely present in manifests)
 * is preserved verbatim. Adding or replacing a string rebuilds the pool;
 * existing string indices never change when appending, so chunks that
 * reference the pool by index stay valid.
 */
class ResStringPool private constructor(
    val strings: MutableList<String>,
    val utf8: Boolean,
    private val styles: ByteArray,
    private val styleCount: Int
) {

    /** Appends [s] to the pool and returns its new index. */
    fun addString(s: String): Int {
        strings.add(s)
        return strings.size - 1
    }

    /** Replaces the string at [index] with [s]. */
    fun setString(index: Int, s: String) {
        strings[index] = s
    }

    fun indexOf(s: String): Int = strings.indexOf(s)

    /** Serializes the pool back into a single string-pool chunk. */
    fun toBytes(): ByteArray {
        val encoded = strings.map { encodeString(it) }
        val stringsStart = HEADER_SIZE + 4 * strings.size
        var offset = 0
        val offsets = IntArray(strings.size)
        val body = ByteArrayOutputStream()
        for (i in strings.indices) {
            offsets[i] = offset
            body.write(encoded[i])
            offset += encoded[i].size
        }
        val stylesStart = stringsStart + offset
        val totalSize = stylesStart + styles.size
        val out = ByteArrayOutputStream()
        Le.writeU16(out, CHUNK_TYPE)
        Le.writeU16(out, HEADER_SIZE)
        Le.writeU32(out, totalSize)
        Le.writeU32(out, strings.size)
        Le.writeU32(out, styleCount)
        // Keep the UTF-8 flag, drop the "sorted" flag: we may have appended
        // strings, so the pool is no longer guaranteed to be sorted.
        Le.writeU32(out, if (utf8) FLAG_UTF8 else 0)
        Le.writeU32(out, stringsStart)
        Le.writeU32(out, stylesStart)
        for (o in offsets) Le.writeU32(out, o)
        out.write(body.toByteArray())
        out.write(styles)
        return out.toByteArray()
    }

    private fun encodeString(s: String): ByteArray {
        val out = ByteArrayOutputStream()
        if (utf8) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            writeUtf8Length(out, s.length) // UTF-16 character count
            writeUtf8Length(out, bytes.size) // UTF-8 byte count
            out.write(bytes)
            out.write(0)
        } else {
            writeUtf16Length(out, s.length)
            for (ch in s) Le.writeU16(out, ch.code)
            Le.writeU16(out, 0)
        }
        return out.toByteArray()
    }

    companion object {
        const val CHUNK_TYPE = 0x0001
        const val HEADER_SIZE = 28
        const val FLAG_UTF8 = 0x100

        /**
         * Parses the string-pool chunk starting at [offset] in [data].
         * Returns the pool plus the chunk's total size in bytes.
         */
        fun parse(data: ByteArray, offset: Int): Pair<ResStringPool, Int> {
            val type = Le.readU16(data, offset)
            require(type == CHUNK_TYPE) { "Not a string pool chunk (type=$type)" }
            val chunkSize = Le.readU32(data, offset + 4)
            val stringCount = Le.readU32(data, offset + 8)
            val styleCount = Le.readU32(data, offset + 12)
            val flags = Le.readU32(data, offset + 16)
            val stringsStart = Le.readU32(data, offset + 20)
            val stylesStart = Le.readU32(data, offset + 24)
            val utf8 = (flags and FLAG_UTF8) != 0
            val strings = ArrayList<String>(stringCount)
            for (i in 0 until stringCount) {
                val strOff = Le.readU32(data, offset + HEADER_SIZE + i * 4)
                val abs = offset + stringsStart + strOff
                strings.add(if (utf8) readUtf8String(data, abs) else readUtf16String(data, abs))
            }
            val styles = if (styleCount > 0 && stylesStart > 0 && offset + stylesStart < offset + chunkSize) {
                data.copyOfRange(offset + stylesStart, offset + chunkSize)
            } else {
                ByteArray(0)
            }
            return Pair(ResStringPool(strings, utf8, styles, styleCount), chunkSize)
        }

        private fun readUtf8Length(data: ByteArray, offset: Int): Pair<Int, Int> {
            val b1 = data[offset].toInt() and 0xFF
            return if (b1 and 0x80 != 0) {
                val b2 = data[offset + 1].toInt() and 0xFF
                Pair(((b1 and 0x7F) shl 8) or b2, 2)
            } else {
                Pair(b1, 1)
            }
        }

        private fun readUtf8String(data: ByteArray, offset: Int): String {
            var p = offset
            val (_, n1) = readUtf8Length(data, p)
            p += n1
            val (byteLen, n2) = readUtf8Length(data, p)
            p += n2
            return String(data, p, byteLen, Charsets.UTF_8)
        }

        private fun readUtf16String(data: ByteArray, offset: Int): String {
            var p = offset
            var len = Le.readU16(data, p)
            p += 2
            if (len and 0x8000 != 0) {
                val hi = Le.readU16(data, p)
                p += 2
                len = ((len and 0x7FFF) shl 16) or hi
            }
            val chars = CharArray(len)
            for (i in 0 until len) {
                chars[i] = Le.readU16(data, p).toChar()
                p += 2
            }
            return String(chars)
        }

        private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
            if (len < 0x80) {
                out.write(len)
            } else {
                out.write((len shr 8) or 0x80)
                out.write(len and 0xFF)
            }
        }

        private fun writeUtf16Length(out: ByteArrayOutputStream, len: Int) {
            if (len < 0x8000) {
                Le.writeU16(out, len)
            } else {
                Le.writeU16(out, (len shr 16) or 0x8000)
                Le.writeU16(out, len and 0xFFFF)
            }
        }
    }
}
