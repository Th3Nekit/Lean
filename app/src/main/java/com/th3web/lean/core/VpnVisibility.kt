package com.th3web.lean.core

import java.io.File

object VpnVisibility {
    val BANKING_PACKAGES: Set<String> = setOf(
        "ru.sberbankmobile",
        "ru.sberbankmobile_alpha",
        "ru.vtb24.mobilebanking.android",
        "ru.alfabank.mobile.android",
        "com.idamob.tinkoff.android",
        "ru.raiffeisennews",
        "ru.gazprombank.android.mobilebank.app",
        "ru.mkb.mobile",
        "ru.rshb.mbank",
        "ru.psbank.mobile",
        "ru.bspb.mobile",
        "ru.uralsib.mobile",
        "ru.otpbank.mobile",
        "ru.nspk.mirpay",
        "ru.nspk.sbpay",
        "ru.gosuslugi.pgu",
        "ru.mos.polis",
        "ru.fns.billing",
        "ru.nalog.lk",
    )

    fun installedCandidates(installed: Set<String>): Set<String> =
        BANKING_PACKAGES.intersect(installed)

    fun withExcluded(current: Set<String>, add: Set<String>): Set<String> =
        if (add.isEmpty() || current.containsAll(add)) current else current + add

    internal val SU_PATHS: List<String> = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/debug_ramdisk/su",
        "/system/sbin/su",
        "/vendor/bin/su",
    )

    internal val ROOT_MANAGERS: List<String> = listOf(
        "com.topjohnwu.magisk",
        "me.weishu.kernelsu",
        "me.bmax.apatch",
    )

    internal val HIDER_APPS: List<String> = listOf(
        "io.github.okhsunrog.vpnhide",
        "com.github.okhsunrog.vpnhide",
        "dev.okhsunrog.vpnhide",
    )

    fun rootLikely(
        installed: Set<String>,
        exists: (String) -> Boolean = { File(it).exists() },
    ): Boolean = SU_PATHS.any(exists) || ROOT_MANAGERS.any { it in installed }

    fun rootLikelyQuick(context: android.content.Context): Boolean {
        val installed = ROOT_MANAGERS.filterTo(HashSet()) { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        return rootLikely(installed)
    }

    fun hiderInstalled(installed: Set<String>): Boolean = HIDER_APPS.any { it in installed }
}
