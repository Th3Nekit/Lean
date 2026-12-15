package com.th3web.lean.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class NewFeature(val key: String) {
    ROUTING_MODE("routing_mode"),
    VPN_VISIBILITY("vpn_visibility"),
    ROOT_CAPTURE("root_capture"),
    SUBSCRIPTION_NOTES("subscription_notes"),
    SETTINGS_SEARCH("settings_search"),
    PROXY_AUTH("proxy_auth"),
    NEW_YEAR_THEME("new_year_theme"),
}

object NewFeatures {
    private const val PREFS = "lean_new_features"
    private const val KEY_SEEN = "seen"

    private var prefs: SharedPreferences? = null
    private var seen by mutableStateOf<Set<String>>(emptySet())
    private var ready by mutableStateOf(false)

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        if (!store.contains(KEY_SEEN)) {
            store.edit().putStringSet(KEY_SEEN, initialSeen(freshInstall(context))).apply()
        }
        seen = store.getStringSet(KEY_SEEN, emptySet()).orEmpty().toSet()
        ready = true
    }

    fun isNew(feature: NewFeature): Boolean = ready && feature.key !in seen

    fun anyNew(vararg features: NewFeature): Boolean = features.any(::isNew)

    fun markSeen(feature: NewFeature) {
        if (!isNew(feature)) return
        seen = seen + feature.key
        prefs?.edit()?.putStringSet(KEY_SEEN, seen)?.apply()
    }

    internal fun initialSeen(fresh: Boolean): Set<String> =
        if (fresh) NewFeature.entries.mapTo(HashSet()) { it.key } else emptySet()

    private fun freshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)
}

@Composable
fun rememberNew(feature: NewFeature): Boolean {
    val shown = remember(feature) { NewFeatures.isNew(feature) }
    DisposableEffect(feature) {
        onDispose { if (shown) NewFeatures.markSeen(feature) }
    }
    return shown
}
