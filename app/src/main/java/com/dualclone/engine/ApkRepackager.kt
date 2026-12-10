package com.dualclone.engine

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Rebuilds an installed app's APK under a new package name.
 *
 * Steps:
 *  1. Read the original APK (base APK only — see [CloneManager] for the
 *     split-APK check).
 *  2. Patch AndroidManifest.xml with [AxmlEditor] (new package, new
 *     authorities, dropped sharedUserId, new label when possible).
 *  3. Patch resources.arsc with [ArscPatcher] (package name) and
 *     [ArscLabelPatcher] (label text when it is a @string reference).
 *  4. Re-zip everything except the old META-INF signatures, which must be
 *     removed before re-signing.
 *
 * The result is an unsigned APK; [SigningHelper] signs it afterwards.
 */
object ApkRepackager {

    data class RepackageOutcome(
        val unsignedApk: File,
        val newPackage: String,
        /** True when the clone's visible label text was changed. */
        val labelChanged: Boolean
    )

    fun repackage(
        sourceApk: File,
        oldPackage: String,
        originalLabel: String,
        cloneNumber: Int,
        workDir: File,
        onStep: (String) -> Unit
    ): RepackageOutcome {
        val newPackage = "$oldPackage.clone$cloneNumber"
        val newLabel = "$originalLabel Clone $cloneNumber"
        workDir.mkdirs()
        val outFile = File(workDir, "unsigned.apk")
        if (outFile.exists()) outFile.delete()

        ZipFile(sourceApk).use { zip ->
            val manifestEntry = zip.getEntry("AndroidManifest.xml")
                ?: error("AndroidManifest.xml not found in APK")
            onStep("Patching the manifest…")
            val manifestBytes = zip.getInputStream(manifestEntry).readBytes()
            val edited = AxmlEditor.editManifest(manifestBytes, oldPackage, newPackage, newLabel)
            var labelChanged = edited.labelChanged

            var newArsc: ByteArray? = null
            val arscEntry = zip.getEntry("resources.arsc")
            if (arscEntry != null) {
                onStep("Patching resources…")
                val arscBytes = zip.getInputStream(arscEntry).readBytes()
                var patched = ArscPatcher.patchPackageName(arscBytes, oldPackage, newPackage)
                if (!labelChanged && edited.labelResId != null) {
                    val relabeled = ArscLabelPatcher.patchLabel(patched, edited.labelResId, newLabel)
                    if (relabeled != null) {
                        patched = relabeled
                        labelChanged = true
                    }
                }
                newArsc = patched
            }

            onStep("Repacking the APK…")
            val seenNames = HashSet<String>()
            ZipOutputStream(outFile.outputStream().buffered()).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    // Drop the original signatures; the clone is signed with
                    // DualClone's own key afterwards.
                    if (entry.name.startsWith("META-INF/")) continue
                    if (!seenNames.add(entry.name)) continue
                    val replacement: ByteArray? = when (entry.name) {
                        "AndroidManifest.xml" -> edited.bytes
                        "resources.arsc" -> newArsc
                        else -> null
                    }
                    val newEntry = ZipEntry(entry.name).apply { time = entry.time }
                    if (replacement != null) {
                        newEntry.method = ZipEntry.DEFLATED
                        out.putNextEntry(newEntry)
                        out.write(replacement)
                    } else {
                        if (entry.method == ZipEntry.STORED) {
                            newEntry.method = ZipEntry.STORED
                            newEntry.size = entry.size
                            newEntry.crc = entry.crc
                        } else {
                            newEntry.method = ZipEntry.DEFLATED
                        }
                        out.putNextEntry(newEntry)
                        zip.getInputStream(entry).use { input -> input.copyTo(out) }
                    }
                    out.closeEntry()
                }
            }
        }
        return RepackageOutcome(outFile, newPackage, labelChanged)
    }
}
