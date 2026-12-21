package com.wa.beastclient.core.update

import android.content.Context
import com.wa.beastclient.BuildConfig

/**
 * What is actually installed on this phone.
 *
 * The About screen used to print BuildConfig.VERSION_NAME, which is the version the running code was
 * compiled with. That is the same thing most of the time and the wrong thing exactly when it
 * matters: after an update, or when a build was installed from somewhere else. Reading the
 * package manager means the number on screen always belongs to the APK the user has.
 */
object InstalledVersion {

    /** The build number the CI puts in the version code: 2,000,000 + commit count, times ten, plus an ABI slot. */
    private const val VERSION_CODE_BASE = 2_000_000

    data class Info(val versionName: String, val versionCode: Long) {
        /** The build number from the CI scheme, or null when this APK was not built that way. */
        val buildNumber: Int?
            get() = buildNumberFromVersionCode(versionCode)
    }

    @Volatile
    private var cached: Info? = null

    fun read(context: Context): Info {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: readFromPackageManager(context).also { cached = it }
        }
    }

    private fun readFromPackageManager(context: Context): Info {
        val packageName = context.packageName
        val info = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(
                    packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
        }.getOrNull()
        val name = info?.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        val code = info?.let { packageVersionCode(it) } ?: BuildConfig.VERSION_CODE.toLong()
        return Info(name, code)
    }

    private fun packageVersionCode(info: android.content.pm.PackageInfo): Long =
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

    /** One line for the UI: the version name, then the code in brackets so two builds never look alike. */
    fun label(context: Context): String = formatLabel(read(context).versionName, read(context).versionCode)

    fun formatLabel(versionName: String, versionCode: Long): String = "$versionName ($versionCode)"

    /**
     * Undoes the CI version-code scheme. versionCode = (2,000,000 + commitCount) * 10 + abiSlot,
     * so dividing by ten and subtracting the base gives the commit count the build was made from.
     */
    fun buildNumberFromVersionCode(versionCode: Long): Int? {
        if (versionCode < VERSION_CODE_BASE.toLong() * 10L) return null
        val withoutAbiSlot = versionCode / 10L
        val count = withoutAbiSlot - VERSION_CODE_BASE
        return if (count > 0) count.toInt() else null
    }

    /** The build number in a release tag like `build-43`, or null for any other tag. */
    fun buildNumberFromTag(tag: String): Int? =
        tag.trim().removePrefix("v").removePrefix("V").removePrefix("build-").toIntOrNull()
}
