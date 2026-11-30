package com.th3web.lean.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.RequiresApi
import com.th3web.lean.ui.tr

internal class TunnelOutageLog(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val log: (String) -> Unit = CoreManager::appendLog,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun sessionStarted(profileName: String?) {
        prefs.edit()
            .putBoolean(KEY_WANTED, true)
            .putLong(KEY_SINCE, now())
            .putString(KEY_PROFILE, profileName.orEmpty())
            .apply()
    }

    fun sessionEndedCleanly() {
        prefs.edit()
            .putBoolean(KEY_WANTED, false)
            .remove(KEY_SINCE)
            .remove(KEY_PROFILE)
            .apply()
    }

    fun reportPreviousOutage() {
        val interrupted = prefs.getBoolean(KEY_WANTED, false)
        val exits = systemExitReasons()
        if (!interrupted && exits.isEmpty()) return
        if (interrupted) {
            val since = prefs.getLong(KEY_SINCE, 0L)
            val profile = prefs.getString(KEY_PROFILE, "").orEmpty()
            val uptime = if (since > 0) now() - since else 0L
            log(
                tr("⚠ прошлая сессия оборвалась не по команде: «%s», продержалась %s")
                    .format(profile.ifBlank { tr("сервер не записан") }, humanDuration(uptime)),
            )
        }
        exits.forEach(log)
        prefs.edit().putBoolean(KEY_WANTED, false).apply()
    }

    @Suppress("NewApi")
    private fun systemExitReasons(): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val seen = prefs.getLong(KEY_EXIT_SEEN, 0L)
        val infos = runCatching {
            context.getSystemService(ActivityManager::class.java)
                ?.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXIT_RECORDS)
        }.getOrNull().orEmpty()
        val fresh = infos.filter { it.timestamp > seen }
        if (fresh.isEmpty()) return emptyList()
        prefs.edit().putLong(KEY_EXIT_SEEN, fresh.maxOf { it.timestamp }).apply()
        return fresh
            .sortedByDescending { it.timestamp }
            .mapNotNull { info -> describeExit(info) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun describeExit(info: ApplicationExitInfo): String? {
        val reason = when (info.reason) {
            ApplicationExitInfo.REASON_EXIT_SELF, ApplicationExitInfo.REASON_USER_STOPPED -> return null
            ApplicationExitInfo.REASON_LOW_MEMORY ->
                tr("системе не хватило памяти — приложение выгружено")
            ApplicationExitInfo.REASON_CRASH -> tr("сбой приложения")
            ApplicationExitInfo.REASON_CRASH_NATIVE -> tr("сбой в нативном ядре")
            ApplicationExitInfo.REASON_ANR -> tr("приложение перестало отвечать (ANR)")
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE ->
                tr("система сочла расход ресурсов чрезмерным")
            ApplicationExitInfo.REASON_USER_REQUESTED ->
                tr("приложение закрыли вручную или его закрыл «оптимизатор» производителя")
            ApplicationExitInfo.REASON_SIGNALED ->
                tr("процесс завершён сигналом извне (часто — экономия батареи производителя)")
            ApplicationExitInfo.REASON_DEPENDENCY_DIED -> tr("завершился процесс, от которого мы зависели")
            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> tr("изменились разрешения приложения")
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> tr("приложение не смогло запуститься")
            ApplicationExitInfo.REASON_OTHER -> tr("прочая причина, названная системой")
            else -> tr("причина не распознана (код %d)").format(info.reason)
        }
        val wasForeground = info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        val detail = info.description?.takeIf { it.isNotBlank() }
        return buildString {
            append(tr("⚠ прошлый процесс завершён: %s").format(reason))
            if (wasForeground) append(tr(" (во время работы туннеля)"))
            if (detail != null) append(" · ").append(detail)
        }
    }

    private fun humanDuration(ms: Long): String {
        if (ms <= 0) return tr("неизвестно сколько")
        val minutes = ms / 60_000L
        return when {
            minutes < 1 -> tr("меньше минуты")
            minutes < 60 -> tr("%d мин").format(minutes)
            else -> tr("%d ч %d мин").format(minutes / 60, minutes % 60)
        }
    }

    private companion object {
        const val KEY_WANTED = "tunnel_wanted"
        const val KEY_SINCE = "tunnel_wanted_since"
        const val KEY_PROFILE = "tunnel_wanted_profile"
        const val KEY_EXIT_SEEN = "exit_reason_seen_at"

        const val MAX_EXIT_RECORDS = 8
    }
}
