package com.th3web.lean.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.Subscription
import java.io.File
import java.io.FileOutputStream

data class LoadedStore(
    val data: StoreData,
    val degraded: Boolean,
    val absent: Boolean,
)

object StoreCodec {
    fun decodeStore(text: String?): LoadedStore {
        if (text == null) return LoadedStore(StoreData(), degraded = false, absent = true)
        runCatching { Serialization.json.decodeFromString<StoreData>(text) }
            .onSuccess { return LoadedStore(it, degraded = false, absent = false) }
        val resilient = runCatching { decodeResilient(text) }.getOrNull()
        return LoadedStore(resilient ?: StoreData(), degraded = true, absent = false)
    }

    private fun decodeResilient(text: String): StoreData {
        val root = Serialization.json.parseToJsonElement(text).jsonObject
        val profiles = (root["profiles"] as? JsonArray)?.mapNotNull { el ->
            runCatching { Serialization.json.decodeFromJsonElement<Profile>(el) }.getOrNull()
        } ?: emptyList()
        val subs = (root["subscriptions"] as? JsonArray)?.mapNotNull { el ->
            runCatching { Serialization.json.decodeFromJsonElement<Subscription>(el) }.getOrNull()
        } ?: emptyList()
        return StoreData(profiles, subs)
    }

    fun loadFrom(file: File, bak: File): LoadedStore {
        val mainText = runCatching { if (file.exists()) file.readText() else null }.getOrNull()
        if (mainText != null) {
            val main = decodeStore(mainText)
            if (!main.degraded) return main
            val bakText = runCatching { if (bak.exists()) bak.readText() else null }.getOrNull()
            if (bakText != null) {
                val recovered = decodeStore(bakText)
                if (!recovered.degraded) return recovered
            }
            return main
        }
        val bakText = runCatching { if (bak.exists()) bak.readText() else null }.getOrNull()
            ?: return LoadedStore(StoreData(), degraded = false, absent = true)
        return decodeStore(bakText)
    }

    fun shouldPersist(degraded: Boolean, everHadData: Boolean, data: StoreData): Boolean =
        !(degraded && !everHadData && data.profiles.isEmpty() && data.subscriptions.isEmpty())

    fun shouldSnapshotBak(degraded: Boolean): Boolean = !degraded

    fun writeStore(data: StoreData, file: File, bak: File, tmp: File, snapshotBak: Boolean) {
        writeDurably(tmp, Serialization.json.encodeToString(data))
        if (snapshotBak) runCatching { tmp.copyTo(bak, overwrite = true) }
        if (!tmp.renameTo(file)) {
            writeDurably(file, tmp.readText())
            tmp.delete()
        }
    }

    private fun writeDurably(target: File, text: String) {
        FileOutputStream(target).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
    }
}
