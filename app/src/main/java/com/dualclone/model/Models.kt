package com.dualclone.model

import android.content.pm.ApplicationInfo

/** One app installed on the phone that the user can pick to clone. */
data class InstalledApp(
    val appInfo: ApplicationInfo,
    val label: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val isSystem: Boolean,
    val sourceDir: String,
    /** Non-empty when the app was installed as an App Bundle (split APKs). */
    val splitSourceDirs: List<String>
)

/** One clone that DualClone created. The clone itself is a real installed
 *  app; this record is only DualClone's bookkeeping (which original app it
 *  came from, which clone number it is, when it was made). */
data class CloneInfo(
    val id: String,
    val originalPackage: String,
    val originalLabel: String,
    val clonePackage: String,
    val cloneNumber: Int,
    val label: String,
    /** False when the label text could not be changed (resource label that
     *  could not be patched) — the clone then keeps the original name. */
    val labelChanged: Boolean,
    val apkSizeBytes: Long,
    val createdAt: Long
)
