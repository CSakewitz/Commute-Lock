package com.csakewitz.commutelock.net

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

object AppSignature {
    /** SHA-1 of this app's signing certificate, as uppercase hex with no colons. */
    fun sha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = sigs?.firstOrNull()?.toByteArray() ?: return null
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
    }.getOrNull()

    /** Same, formatted AA:BB:… the way Google Cloud Console shows it. */
    fun sha1Pretty(context: Context): String? = sha1(context)?.chunked(2)?.joinToString(":")

    fun routesApi(context: Context, apiKey: String) = RoutesApi(apiKey, context.packageName, sha1(context))
}
