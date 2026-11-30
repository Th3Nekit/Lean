package com.th3web.lean.core.plugin

import android.content.Context
import java.io.File

enum class NativePlugin(
    val soName: String,
    val displayName: String,
    val readyTimeoutMs: Long = DEFAULT_READY_TIMEOUT_MS,
) {
    Naive("libnaive.so", "NaiveProxy"),
    Mieru("libmieru.so", "Mieru"),
    Olcrtc("libolcrtc.so", "olcRTC", readyTimeoutMs = 30_000L),

    Xray("libxray.so", "Xray"),
    ;

    fun binary(context: Context): File? {
        val dir = context.applicationInfo.nativeLibraryDir ?: return null
        return File(dir, soName).takeIf { it.canExecute() }
    }

    fun isAvailable(context: Context): Boolean = binary(context) != null

    companion object {
        const val DEFAULT_READY_TIMEOUT_MS = 6_000L

        fun killOrphans() {
            val names = entries.map { it.soName }.toSet()
            val procs = File("/proc").listFiles { _, name -> name.all(Char::isDigit) } ?: return
            for (proc in procs) {
                val argv0 = runCatching {
                    File(proc, "cmdline").readText().substringBefore(Char.MIN_VALUE)
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                if (File(argv0).name !in names) continue
                val pid = proc.name.toIntOrNull() ?: continue
                runCatching { android.system.Os.kill(pid, android.system.OsConstants.SIGKILL) }
            }
        }
    }
}
