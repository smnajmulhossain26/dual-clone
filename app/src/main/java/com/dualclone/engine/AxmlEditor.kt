package com.dualclone.engine

import java.io.ByteArrayOutputStream

/**
 * Minimal editor for binary AndroidManifest.xml (AXML).
 *
 * What it does for a clone:
 *  - Changes the `package` attribute of the <manifest> element to the new
 *    package name (e.g. com.facebook.katana -> com.facebook.katana.clone1).
 *  - Removes `sharedUserId` / `sharedUserLabel`: a clone is signed with a
 *    different key than the original, so a shared user id would make the
 *    install fail.
 *  - Rewrites `android:authorities` values that start with the old package
 *    name (content providers must have unique authorities per app).
 *  - Changes the application label when it is a literal string in the
 *    manifest. When the label is a resource reference instead, its resource
 *    id is returned so [ArscLabelPatcher] can patch the string in
 *    resources.arsc.
 *
 * The file is parsed into chunks, edited, and fully re-serialized. Unknown
 * chunks are preserved byte-for-byte. New strings are appended to the string
 * pool, so existing string indices never shift.
 */
object AxmlEditor {

    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val TYPE_STRING = 0x03
    private const val TYPE_REFERENCE = 0x01
    private const val NO_NAMESPACE = -1

    data class Attribute(
        var ns: Int,
        var name: Int,
        var rawValue: Int,
        var size: Int,
        var res0: Int,
        var dataType: Int,
        var data: Int
    )

    private data class StartElement(
        var lineNumber: Int,
        var comment: Int,
        var ns: Int,
        var name: Int,
        var idIndex: Int,
        var classIndex: Int,
        var styleIndex: Int,
        val attributes: MutableList<Attribute>
    )

    private sealed class Chunk {
        class Raw(val bytes: ByteArray) : Chunk()
        class Start(val element: StartElement) : Chunk()
    }

    data class EditOutcome(
        val bytes: ByteArray,
        /** True when the app label text was changed (literal label or arsc patch possible). */
        val labelChanged: Boolean,
        /** Resource id of the application label, when it is a @string reference. */
        val labelResId: Int?
    )

    /**
     * Returns a patched copy of [manifest] plus information about the label.
     * [newLabel] is applied when the label is a literal string; when it is a
     * resource reference, [EditOutcome.labelResId] lets the caller patch
     * resources.arsc instead.
     */
    fun editManifest(
        manifest: ByteArray,
        oldPackage: String,
        newPackage: String,
        newLabel: String?
    ): EditOutcome {
        require(Le.readU16(manifest, 0) == RES_XML_TYPE) { "Not a binary AndroidManifest.xml" }

        val (pool, poolSize) = ResStringPool.parse(manifest, 8)
        val chunks = ArrayList<Chunk>()
        var pos = 8 + poolSize
        while (pos < manifest.size) {
            val type = Le.readU16(manifest, pos)
            val size = Le.readU32(manifest, pos + 4)
            require(size >= 8 && pos + size <= manifest.size) { "Corrupt AXML chunk at offset $pos" }
            if (type == RES_XML_START_ELEMENT_TYPE) {
                chunks.add(Chunk.Start(parseStartElement(manifest, pos)))
            } else {
                chunks.add(Chunk.Raw(manifest.copyOfRange(pos, pos + size)))
            }
            pos += size
        }

        val packageNameIdx = pool.indexOf("package")
        val newPackageIdx = pool.addString(newPackage)
        var labelChanged = false
        var labelResId: Int? = null

        val startElements = chunks.filterIsInstance<Chunk.Start>().map { it.element }

        // 1. The <manifest> element: change the package, drop sharedUserId.
        val manifestElement = startElements.firstOrNull()
        if (manifestElement != null) {
            val removedIndices = ArrayList<Int>()
            val iterator = manifestElement.attributes.iterator()
            var index = 0
            while (iterator.hasNext()) {
                val attr = iterator.next()
                val attrName = pool.strings.getOrNull(attr.name)
                if (attr.name == packageNameIdx && attr.ns == NO_NAMESPACE) {
                    attr.data = newPackageIdx
                    attr.dataType = TYPE_STRING
                    attr.rawValue = newPackageIdx
                } else if (attrName == "sharedUserId" || attrName == "sharedUserLabel") {
                    iterator.remove()
                    removedIndices.add(index)
                }
                index++
            }
            // Attribute indices used by id/class/style must stay in range.
            manifestElement.idIndex = fixAttrIndex(manifestElement.idIndex, removedIndices, manifestElement.attributes.size)
            manifestElement.classIndex = fixAttrIndex(manifestElement.classIndex, removedIndices, manifestElement.attributes.size)
            manifestElement.styleIndex = fixAttrIndex(manifestElement.styleIndex, removedIndices, manifestElement.attributes.size)
        }

        // 2. Every element: rewrite authorities, handle the application label.
        for (element in startElements) {
            val elementName = pool.strings.getOrNull(element.name)
            for (attr in element.attributes) {
                val attrName = pool.strings.getOrNull(attr.name) ?: continue
                if (attrName == "authorities" && attr.dataType == TYPE_STRING) {
                    val value = pool.strings.getOrNull(attr.data) ?: continue
                    val replaced = value.split(";").joinToString(";") { segment ->
                        if (segment.startsWith(oldPackage)) {
                            newPackage + segment.substring(oldPackage.length)
                        } else {
                            segment
                        }
                    }
                    if (replaced != value) {
                        val idx = pool.addString(replaced)
                        attr.data = idx
                        attr.rawValue = idx
                    }
                }
                if (elementName == "application" && attrName == "label") {
                    val nsString = if (attr.ns == NO_NAMESPACE) null else pool.strings.getOrNull(attr.ns)
                    if (nsString == ANDROID_NS) {
                        when (attr.dataType) {
                            TYPE_STRING -> {
                                if (newLabel != null) {
                                    val idx = pool.addString(newLabel)
                                    attr.data = idx
                                    attr.rawValue = idx
                                    labelChanged = true
                                }
                            }
                            TYPE_REFERENCE -> labelResId = attr.data
                        }
                    }
                }
            }
        }

        // 3. Re-serialize the whole file.
        val poolBytes = pool.toBytes()
        val out = ByteArrayOutputStream()
        var totalSize = 8 + poolBytes.size
        val chunkBytes = chunks.map { chunk ->
            when (chunk) {
                is Chunk.Raw -> chunk.bytes
                is Chunk.Start -> serializeStartElement(chunk.element)
            }
        }
        for (bytes in chunkBytes) totalSize += bytes.size
        Le.writeU16(out, RES_XML_TYPE)
        Le.writeU16(out, 8)
        Le.writeU32(out, totalSize)
        out.write(poolBytes)
        for (bytes in chunkBytes) out.write(bytes)
        return EditOutcome(out.toByteArray(), labelChanged, labelResId)
    }

    private fun fixAttrIndex(index: Int, removed: List<Int>, newCount: Int): Int {
        if (index == 0xFFFF) return index
        var fixed = index
        for (removedIndex in removed) {
            if (removedIndex < fixed) fixed--
        }
        return if (fixed >= newCount) 0xFFFF else fixed
    }

    private fun parseStartElement(data: ByteArray, offset: Int): StartElement {
        val headerSize = Le.readU16(data, offset + 2)
        val lineNumber = Le.readU32(data, offset + 8)
        val comment = Le.readU32(data, offset + 12)
        val ns = Le.readU32(data, offset + 16)
        val name = Le.readU32(data, offset + 20)
        val attributeStart = Le.readU16(data, offset + 24)
        val attributeSize = Le.readU16(data, offset + 26)
        val attributeCount = Le.readU16(data, offset + 28)
        val idIndex = Le.readU16(data, offset + 30)
        val classIndex = Le.readU16(data, offset + 32)
        val styleIndex = Le.readU16(data, offset + 34)
        val attributes = ArrayList<Attribute>(attributeCount)
        // attributeStart is relative to offset 16 (start of the attr extension).
        val attrBase = offset + 16 + attributeStart
        for (i in 0 until attributeCount) {
            val p = attrBase + i * attributeSize
            attributes.add(
                Attribute(
                    ns = Le.readU32(data, p),
                    name = Le.readU32(data, p + 4),
                    rawValue = Le.readU32(data, p + 8),
                    size = Le.readU16(data, p + 12),
                    res0 = data[p + 14].toInt() and 0xFF,
                    dataType = data[p + 15].toInt() and 0xFF,
                    data = Le.readU32(data, p + 16)
                )
            )
        }
        // headerSize is kept implicitly: serialization always writes 36.
        return StartElement(lineNumber, comment, ns, name, idIndex, classIndex, styleIndex, attributes)
    }

    private fun serializeStartElement(element: StartElement): ByteArray {
        val out = ByteArrayOutputStream()
        val chunkSize = 36 + element.attributes.size * 20
        Le.writeU16(out, RES_XML_START_ELEMENT_TYPE)
        Le.writeU16(out, 36)
        Le.writeU32(out, chunkSize)
        Le.writeU32(out, element.lineNumber)
        Le.writeU32(out, element.comment)
        Le.writeU32(out, element.ns)
        Le.writeU32(out, element.name)
        Le.writeU16(out, 20) // attributeStart
        Le.writeU16(out, 20) // attributeSize
        Le.writeU16(out, element.attributes.size)
        Le.writeU16(out, element.idIndex)
        Le.writeU16(out, element.classIndex)
        Le.writeU16(out, element.styleIndex)
        for (attr in element.attributes) {
            Le.writeU32(out, attr.ns)
            Le.writeU32(out, attr.name)
            Le.writeU32(out, attr.rawValue)
            Le.writeU16(out, attr.size)
            out.write(attr.res0)
            out.write(attr.dataType)
            Le.writeU32(out, attr.data)
        }
        return out.toByteArray()
    }
}
