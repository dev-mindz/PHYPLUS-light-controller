package com.h4control.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

/**
 * Checks a downloaded APK before Android's installer gets it: the whole file, this app, signed with the
 * same key and really the version that was offered. (Android refuses another key too; this says why.)
 * @return null when it is good, else what is wrong.
 */
fun checkApk(context: Context, file: File, release: AppRelease): String? {
    if (release.sha256 != null && sha256(file) != release.sha256) return "The download is damaged. Try again."
    val pm = context.packageManager
    // GET_SIGNATURES as well: without it Android 9 and 10 leave out the signature of an APK file.
    @Suppress("DEPRECATION")
    val flags = PackageManager.GET_SIGNATURES or
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else 0
    @Suppress("DEPRECATION")
    val apk = pm.getPackageArchiveInfo(file.path, flags) ?: return "Android cannot read this version."
    @Suppress("DEPRECATION")
    val own = pm.getPackageInfo(context.packageName, flags)
    val minSdk = apk.applicationInfo?.minSdkVersion ?: 0
    return when {
        apk.packageName != context.packageName -> "This is not BeamCtl."
        signers(apk).isEmpty() || signers(apk) != signers(own) ->
            "This version is signed with another key, so it cannot update this app."
        PackageInfoCompat.getLongVersionCode(apk) != release.versionCode.toLong() ->
            "This is another version than the one offered."
        minSdk > Build.VERSION.SDK_INT -> "This version needs a newer Android."
        else -> null
    }
}

@Suppress("DEPRECATION")
private fun signers(info: PackageInfo): Set<String> {
    val certificates = (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else null) ?: info.signatures
    return certificates.orEmpty().map { it.toCharsString() }.toSet()
}

internal fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(32 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
