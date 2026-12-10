package com.juanresolve.ultra

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/** Huella del certificado de firma de un paquete (PLAN-ULTRA §17.4). */
object CallerCheck {

    @Suppress("DEPRECATION")
    fun certSha256(context: Context, pkg: String): String? {
        return try {
            val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            val signature = info.signatures?.firstOrNull() ?: return null
            val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
            val out = StringBuilder(digest.size * 2)
            for (b in digest) {
                val v = b.toInt() and 0xFF
                out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
            }
            out.toString()
        } catch (e: Exception) {
            null
        }
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
