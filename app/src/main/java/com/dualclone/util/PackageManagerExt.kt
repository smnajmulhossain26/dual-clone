package com.dualclone.util

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/** getPackageInfo() with the flag type Android 13+ requires, without warnings. */
fun PackageManager.getPackageInfoCompat(packageName: String, flags: Int = 0): PackageInfo? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageInfo(packageName, flags)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
