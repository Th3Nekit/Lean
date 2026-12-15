package com.th3web.lean.core

import java.io.File

object VpnVisibility {
    val BANKING_PACKAGES: Set<String> = setOf(
        "ru.sberbankmobile",
        "ru.sberbankmobile_alpha",
        "ru.vtb24.mobilebanking.android",
        "ru.alfabank.mobile.android",
        "com.idamob.tinkoff.android",
        "com.tbank.tbank",
        "ru.raiffeisennews",
        "ru.gazprombank.android.mobilebank.app",
        "ru.mkb.mobile",
        "ru.rshb.mbank",
        "ru.psbank.mobile",
        "ru.bspb.mobile",
        "ru.uralsib.mobile",
        "ru.otpbank.mobile",
        "ru.sovcomcard.halva.v1",
        "ru.mts.bank",
        "ru.ozon.bank",
        "ru.yandex.bank",
        "ru.pochtabank.dbo",
        "ru.domrf.bank",
        "ru.nspk.mirpay",
        "ru.nspk.sbpay",
        "ru.gosuslugi.pgu",
        "ru.gosuslugi.pos",
        "ru.gosuslugi.auto",
        "ru.gosuslugi.culture",
        "ru.mos.polis",
        "ru.mos.app",
        "ru.fns.billing",
        "ru.nalog.lk",
    )

    val RU_SERVICES_PACKAGES: Set<String> = setOf(
        "ru.ozon.app.android",
        "com.wildberries.ru",
        "ru.yandex.taxi",
        "ru.yandex.yandexmaps",
        "ru.yandex.market",
        "ru.yandex.music",
        "com.yandex.browser",
        "ru.yandex.mail",
        "ru.yandex.disk",
        "ru.yandex.searchplugin",
        "com.avito.android",
        "com.vkontakte.android",
        "ru.oneme.app",
        "ru.kinopoisk",
        "ru.vk.store",
        "ru.mts.mymts",
        "ru.beeline.services",
        "ru.megafon.mlk",
        "ru.tele2.mytele2",
        "com.octopod.russianpost.client.android",
        "ru.tander.magnit",
        "ru.pyaterochka.app.browser",
        "com.lenta.mobile",
        "ru.dublgis.dgismobile",
    )

    fun installedCandidates(installed: Set<String>): Set<String> =
        BANKING_PACKAGES.intersect(installed)

    fun installedRuServices(installed: Set<String>): Set<String> =
        RU_SERVICES_PACKAGES.intersect(installed)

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
