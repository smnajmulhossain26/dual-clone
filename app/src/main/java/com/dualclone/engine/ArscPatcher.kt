package com.dualclone.engine

/**
 * Patches the package name stored inside resources.arsc.
 *
 * An APK's resources table (ResTable_package chunk) stores the package name
 * as a fixed 128-character UTF-16 string in its header. Android uses this
 * name when resolving resources by package, so it must match the new package
 * name written into the manifest — otherwise calls like
 * getIdentifier(name, type, packageName) inside the clone would fail.
 */
object ArscPatcher {

    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val PACKAGE_NAME_CHARS = 128

    /** Returns a copy of [arsc] with the package name replaced. */
    fun patchPackageName(arsc: ByteArray, oldPackage: String, newPackage: String): ByteArray {
        require(newPackage.length < PACKAGE_NAME_CHARS) {
            "New package name is too long for resources.arsc"
        }
        val out = arsc.copyOf()
        // ResTable header is 12 bytes: type(2), headerSize(2), size(4), packageCount(4).
        var pos = 12
        while (pos + 8 <= out.size) {
            val type = Le.readU16(out, pos)
            val chunkSize = Le.readU32(out, pos + 4)
            if (chunkSize < 8 || pos + chunkSize > out.size) break
            if (type == RES_TABLE_PACKAGE_TYPE) {
                // ResTable_package: chunk header (8) + id (4) + name[128] UTF-16.
                val nameOffset = pos + 12
                if (readFixedUtf16(out, nameOffset) == oldPackage) {
                    writeFixedUtf16(out, nameOffset, newPackage)
                }
            }
            pos += chunkSize
        }
        return out
    }

    private fun readFixedUtf16(data: ByteArray, offset: Int): String {
        val chars = CharArray(PACKAGE_NAME_CHARS)
        var len = 0
        for (i in 0 until PACKAGE_NAME_CHARS) {
            val ch = Le.readU16(data, offset + i * 2)
            if (ch == 0) break
            chars[len++] = ch.toChar()
        }
        return String(chars, 0, len)
    }

    private fun writeFixedUtf16(data: ByteArray, offset: Int, value: String) {
        for (i in 0 until PACKAGE_NAME_CHARS) {
            val ch = if (i < value.length) value[i].code else 0
            data[offset + i * 2] = (ch and 0xFF).toByte()
            data[offset + i * 2 + 1] = ((ch shr 8) and 0xFF).toByte()
        }
    }
}
