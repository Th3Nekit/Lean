package com.th3web.lean.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class SpeedTestHistoryStore(
    context: Context,
    preferencesName: String = PREFERENCES_NAME,
) {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    @Serializable
    data class Entry(
        val atMillis: Long,
        val serverName: String = "",
        val downloadMbps: Double? = null,
        val uploadMbps: Double? = null,
        val pingMs: Int? = null,
        val jitterMs: Int? = null,
        val directDownloadMbps: Double? = null,
        val directUploadMbps: Double? = null,
        val endpointId: String = "",
        val endpointLabel: String = "",
        val direct: Boolean = false,
    )

    fun load(): List<Entry> = runCatching {
        preferences.getString(VALUE_KEY, null)
            ?.let { Serialization.json.decodeFromString<List<Entry>>(it) }
            ?: emptyList()
    }.getOrDefault(emptyList())

    fun add(entry: Entry): List<Entry> {
        val updated = (listOf(entry) + load()).take(MAX_ENTRIES)
        runCatching {
            preferences.edit()
                .putString(VALUE_KEY, Serialization.json.encodeToString(updated))
                .apply()
        }
        return updated
    }

    fun clear() {
        runCatching { preferences.edit().remove(VALUE_KEY).apply() }
    }

    var selectedEndpointId: String?
        get() = runCatching { preferences.getString(ENDPOINT_KEY, null) }.getOrNull()
        set(value) {
            runCatching { preferences.edit().putString(ENDPOINT_KEY, value).apply() }
        }

    var scopeId: String?
        get() = runCatching { preferences.getString(SCOPE_KEY, null) }.getOrNull()
        set(value) {
            runCatching { preferences.edit().putString(SCOPE_KEY, value).apply() }
        }

    companion object {
        internal const val VALUE_KEY = "runs"
        internal const val ENDPOINT_KEY = "endpoint"
        internal const val SCOPE_KEY = "scope"
        private const val PREFERENCES_NAME = "lean_speedtest_history"

        const val MAX_ENTRIES = 20
    }
}
