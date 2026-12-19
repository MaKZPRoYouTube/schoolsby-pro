package by.schoolbypro.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Reads the app's own [PackageInfo] without the deprecated `getPackageInfo(String, Int)`
 * signature (removed from the recommended API on Tiramisu+). Never throws: failures
 * (e.g. a vanishing package row) surface as `null` so diagnostics/update checks stay silent.
 */
fun Context.getPackageInfoCompat(): PackageInfo? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0)
    }
}.getOrNull()

/** Version code as a [Long] on every API level (28+ natively, legacy shift below). */
fun PackageInfo.versionCodeCompat(): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        longVersionCode
    } else {
        @Suppress("DEPRECATION")
        versionCode.toLong()
    }
