package com.dualclone.engine

import java.io.ByteArrayOutputStream

/**
 * Patches the app label string inside resources.arsc.
 *
 * Most apps declare their label as a resource reference
 * (android:label="@string/app_name"). Changing only the manifest cannot
 * rename those apps, so this editor finds the resource entry for the label
 * id, follows it to the string value in the table's top-level string pool,
 * and replaces the text there (in every configuration where it appears).
 *
 * Returns the patched arsc bytes, or null when the label resource is not a
 * plain string (for example a reference to another resource or a complex
 * bag entry). In that case the clone keeps the original label — see the
 * README.
 */
object ArscLabelPatcher {

    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val TYPE_STRING = 0x03
    private const val FLAG_COMPLEX = 0x0001

    fun patchLabel(arsc: ByteArray, labelResId: Int, newLabel: String): ByteArray? {
        // 1. The first chunk after the 12-byte table header is the value
        //    string pool that all TYPE_STRING values index into.
        val (pool, poolSize) = try {
            ResStringPool.parse(arsc, 12)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val typeId = (labelResId ushr 16) and 0xFF
        val entryIndex = labelResId and 0xFFFF

        // 2. Walk the package chunks and collect every string-pool index used
        //    as the value of this resource entry (one per configuration).
        val stringIndices = HashSet<Int>()
        var pos = 12 + poolSize
        while (pos + 8 <= arsc.size) {
            val type = Le.readU16(arsc, pos)
            val chunkSize = Le.readU32(arsc, pos + 4)
            if (chunkSize < 8 || pos + chunkSize > arsc.size) break
            if (type == RES_TABLE_PACKAGE_TYPE) {
                collectLabelStrings(arsc, pos, chunkSize, typeId, entryIndex, stringIndices)
            }
            pos += chunkSize
        }
        if (stringIndices.isEmpty()) return null

        for (index in stringIndices) {
            if (index in pool.strings.indices) {
                pool.setString(index, newLabel)
            }
        }

        // 3. Rebuild: table header + new value pool + everything else raw.
        //    Chunks after the pool are sequential and only reference the pool
        //    by index, so shifting them is safe.
        val poolBytes = pool.toBytes()
        val out = ByteArrayOutputStream()
        out.write(arsc, 0, 12)
        out.write(poolBytes)
        out.write(arsc, 12 + poolSize, arsc.size - (12 + poolSize))
        val result = out.toByteArray()
        Le.putU32(result, 4, result.size) // fix the total size in the header
        return result
    }

    private fun collectLabelStrings(
        arsc: ByteArray,
        packageOffset: Int,
        packageSize: Int,
        typeId: Int,
        entryIndex: Int,
        out: MutableSet<Int>
    ) {
        val headerSize = Le.readU16(arsc, packageOffset + 2)
        val (typePool, typePoolSize) = try {
            ResStringPool.parse(arsc, packageOffset + headerSize)
        } catch (e: IllegalArgumentException) {
            return
        }
        val stringTypeId = typePool.strings.indexOf("string") + 1
        if (stringTypeId != typeId) return
        val keyPoolOffset = packageOffset + headerSize + typePoolSize
        val (_, keyPoolSize) = try {
            ResStringPool.parse(arsc, keyPoolOffset)
        } catch (e: IllegalArgumentException) {
            return
        }
        var inner = keyPoolOffset + keyPoolSize
        val packageEnd = packageOffset + packageSize
        while (inner + 8 <= packageEnd) {
            val chunkType = Le.readU16(arsc, inner)
            val chunkSize = Le.readU32(arsc, inner + 4)
            if (chunkSize < 8 || inner + chunkSize > packageEnd) break
            if (chunkType == RES_TABLE_TYPE_TYPE) {
                // ResTable_type: header(8) + id(1) + res0(1) + flags(2)
                //   + entryCount(4) + entriesStart(4) + config...
                val thisTypeId = arsc[inner + 8].toInt() and 0xFF
                if (thisTypeId == typeId) {
                    val entryCount = Le.readU32(arsc, inner + 12)
                    val entriesStart = Le.readU32(arsc, inner + 16)
                    if (entryIndex < entryCount) {
                        val entryOffset = Le.readU32(arsc, inner + entriesStart + entryIndex * 4)
                        if (entryOffset != -1) {
                            val entryPos = inner + entriesStart + entryOffset
                            val entrySize = Le.readU16(arsc, entryPos)
                            val entryFlags = Le.readU16(arsc, entryPos + 2)
                            if (entryFlags and FLAG_COMPLEX == 0) {
                                val valuePos = entryPos + entrySize
                                val dataType = arsc[valuePos + 3].toInt() and 0xFF
                                val data = Le.readU32(arsc, valuePos + 4)
                                if (dataType == TYPE_STRING) out.add(data)
                            }
                        }
                    }
                }
            }
            inner += chunkSize
        }
    }
}
