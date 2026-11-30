package com.th3web.lean.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.math.BigInteger
import java.security.MessageDigest

object HwId {
    @Volatile private var cachedBase: String? = null

    @SuppressLint("HardwareIds")
    private fun base(context: Context): String {
        cachedBase?.let { return it }
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val raw = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
            androidId
        } else {
            Integer.toHexString((Build.FINGERPRINT + Build.MODEL + Build.ID).hashCode())
        }
        return raw.also { cachedBase = it }
    }

    private fun sha256(s: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))

    fun get(context: Context): String = base(context).uppercase()

    fun happHwid(context: Context): String =
        BigInteger(1, sha256(base(context) + ":happ-hwid")).toString(36).padStart(15, '0').take(15)

    fun happUaId(context: Context, digits: Int): String =
        BigInteger(1, sha256(base(context) + ":happ-ua"))
            .mod(BigInteger.TEN.pow(digits))
            .toString()
            .padStart(digits, '0')

    fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
}
