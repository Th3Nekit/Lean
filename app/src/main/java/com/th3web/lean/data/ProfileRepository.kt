package com.th3web.lean.data

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Folder
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.Subscription
import com.th3web.lean.data.net.Http
import com.th3web.lean.data.net.Pinger
import com.th3web.lean.data.net.SubscriptionHwidRequired
import com.th3web.lean.data.parse.ProxyConfigFiles
import com.th3web.lean.data.parse.ShareLinks
import com.th3web.lean.data.parse.SubscriptionMeta
import com.th3web.lean.data.parse.WgConfig
import com.th3web.lean.data.parse.Subscriptions
import com.th3web.lean.data.parse.parseSubscriptionHeaders
import com.th3web.lean.data.parse.withFallback
import java.io.File

@Serializable
data class StoreData(
    val profiles: List<Profile> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val folders: List<Folder> = emptyList(),
)

class ProfileRepository(context: Context) {
    private val file = File(context.filesDir, "lean_store.json")
    private val bakFile = File(context.filesDir, "lean_store.json.bak")
    private val tmpFile = File(context.filesDir, "lean_store.json.tmp")
    private val mutex = Mutex()

    @Volatile private var loadDegraded = false

    @Volatile private var everHadData = false

    private val _state = MutableStateFlow(loadBlocking())
    val state: StateFlow<StoreData> = _state.asStateFlow()

    data class HwidRetry(val subscriptionId: String, val name: String, val url: String, val attempt: Long = System.nanoTime())
    private val _hwidFailures = MutableStateFlow<Map<String, HwidRetry>>(emptyMap())
    val hwidFailures: StateFlow<Map<String, HwidRetry>> = _hwidFailures.asStateFlow()

    private fun Result<Int>.recordHwidFailure(sub: Subscription, name: String = sub.name, url: String = sub.url): Result<Int> {
        if (exceptionOrNull() is SubscriptionHwidRequired &&
            _state.value.subscriptions.any { it.id == sub.id }
        ) {
            _hwidFailures.update { it + (sub.id to HwidRetry(sub.id, name, url)) }
        } else if (isSuccess) {
            dismissHwidFailure(sub.id)
        }
        return this
    }

    fun dismissHwidFailure(id: String) { _hwidFailures.update { it - id } }

    suspend fun retryHwidFailure(retry: HwidRetry): Result<Int> {
        val sub = _state.value.subscriptions.find { it.id == retry.subscriptionId }
            ?: return Result.failure(IllegalArgumentException("subscription not found"))
        return if (retry.url != sub.url) editSubscription(sub.id, retry.name, retry.url)
        else updateSubscription(sub.id)
    }

    private fun loadBlocking(): StoreData {
        val loaded = StoreCodec.loadFrom(file, bakFile)
        loadDegraded = loaded.degraded
        if (loaded.data.profiles.isNotEmpty() || loaded.data.subscriptions.isNotEmpty()) everHadData = true
        return loaded.data
    }

    private suspend fun persist(data: StoreData, clearDegraded: Boolean = true) {
        if (data.profiles.isNotEmpty() || data.subscriptions.isNotEmpty()) everHadData = true
        if (!StoreCodec.shouldPersist(loadDegraded, everHadData, data)) return
        withContext(Dispatchers.IO) {
            runCatching {
                StoreCodec.writeStore(
                    data, file, bakFile, tmpFile,
                    snapshotBak = StoreCodec.shouldSnapshotBak(loadDegraded),
                )
                if (clearDegraded) loadDegraded = false
            }
        }
    }

    private suspend fun update(transform: (StoreData) -> StoreData) = mutex.withLock {
        val next = transform(_state.value)
        _state.value = next
        persist(next)
    }

    private suspend fun updateInMemory(transform: (StoreData) -> StoreData) = mutex.withLock {
        _state.value = transform(_state.value)
    }

    private suspend fun persistCurrent() = mutex.withLock { persist(_state.value, clearDegraded = false) }

    suspend fun addProfile(profile: Profile) = update { s ->
        s.copy(profiles = s.profiles + profile.withTimestamp())
    }

    suspend fun addProfiles(profiles: List<Profile>) = update { s ->
        s.copy(profiles = s.profiles + profiles.map { it.withTimestamp() })
    }

    suspend fun deleteProfile(id: String) = update { s ->
        s.copy(profiles = s.profiles.filterNot { it.id == id })
    }

    suspend fun replaceProfile(profile: Profile) = update { s ->
        s.copy(profiles = s.profiles.map { if (it.id == profile.id) profile else it })
    }

    suspend fun updateLatency(id: String, latencyMs: Int) =
        updateLatencies(mapOf(id to latencyMs), persist = true)

    suspend fun updateLatencies(latencies: Map<String, Int>, persist: Boolean = false) {
        val measured = latencies.filterValues { it != Pinger.NOT_MEASURED }
        if (measured.isEmpty()) return
        updateInMemory { s ->
            val now = System.currentTimeMillis()
            s.copy(
                profiles = s.profiles.map { p ->
                    measured[p.id]?.let { p.copy(latencyMs = it, latencyAtMs = now) } ?: p
                },
            )
        }
        if (persist) persistCurrent()
    }

    suspend fun persistLatencies() = persistCurrent()

    suspend fun clearProfiles() = update { it.copy(profiles = emptyList()) }

    suspend fun toggleFavorite(id: String) = update { s ->
        s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(favorite = !it.favorite) else it })
    }

    suspend fun setExcludedFromTest(id: String, value: Boolean) = update { s ->
        s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(excludedFromTest = value) else it })
    }

    suspend fun setSubscriptionExcludedFromTest(subscriptionId: String, value: Boolean) = update { s ->
        s.copy(
            profiles = s.profiles.map {
                if (it.subscriptionId == subscriptionId) it.copy(excludedFromTest = value) else it
            },
        )
    }

    suspend fun setAwgParams(id: String, awg: com.th3web.lean.data.model.AmneziaParams?) = update { s ->
        s.copy(profiles = s.profiles.map { p ->
            val o = p.outbound
            if (p.id == id && o is com.th3web.lean.data.model.Outbound.WireGuard) {
                p.copy(outbound = o.copy(awg = awg))
            } else {
                p
            }
        })
    }

    suspend fun renameProfile(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = trimmed) else it })
        }
    }

    fun findProfile(id: String?): Profile? = id?.let { pid -> _state.value.profiles.find { it.id == pid } }

    data class ConfImportResult(val count: Int, val isAmnezia: Boolean)

    suspend fun importFromText(text: String): Int {
        if (WgConfig.looksLikeWgConf(text)) {
            val profile = WgConfig.parseProfile(text, fallbackName = "") ?: return 0
            addProfiles(listOf(profile))
            return 1
        }
        ProxyConfigFiles.parse(text).takeIf { it.isNotEmpty() }?.let { parsed ->
            addProfiles(parsed)
            return parsed.size
        }
        val single = ShareLinks.parseAll(text.trim())
        val parsed = if (single.isNotEmpty()) single else Subscriptions.parseBody(text)
        if (parsed.isNotEmpty()) addProfiles(parsed)
        return parsed.size
    }

    suspend fun importConfFile(text: String, name: String): ConfImportResult {
        if (WgConfig.looksLikeWgConf(text)) {
            val profile = WgConfig.parseProfile(text, fallbackName = name)
                ?: return ConfImportResult(0, false)
            addProfiles(listOf(profile))
            val isAmnezia = (profile.outbound as? com.th3web.lean.data.model.Outbound.WireGuard)
                ?.awg != null
            return ConfImportResult(1, isAmnezia)
        }
        ProxyConfigFiles.parse(text, fallbackName = name).takeIf { it.isNotEmpty() }?.let { parsed ->
            addProfiles(parsed)
            return ConfImportResult(parsed.size, false)
        }
        return ConfImportResult(importFromText(text), false)
    }

    private class FetchedSub(val profiles: List<Profile>, val meta: SubscriptionMeta)

    private suspend fun fetchSub(url: String, subId: String, previousCount: Int = 0): Result<FetchedSub> {
        val primaryUa = Http.userAgent
        val primary = Http.getFull(url)
        var parseError: Throwable? = null
        var resp = primary.getOrNull()
        var parsed = resp?.let { r ->
            runCatching { Subscriptions.parseBodyFull(r.body) }
                .onFailure { parseError = it }
                .getOrNull()
        }
        if (parsed?.profiles.isNullOrEmpty() &&
            resp?.headers?.let { SubscriptionHwidRequired.isRejectionHeaders(it) } == true
        ) {
            parseError = SubscriptionHwidRequired()
        }
        var winnerUa = primaryUa
        if (parsed?.profiles.isNullOrEmpty()) {
            Http.getFull(url, userAgentOverride = FALLBACK_UA).onSuccess { retryResp ->
                val retryParsed = runCatching { Subscriptions.parseBodyFull(retryResp.body) }
                    .onFailure { if (it is SubscriptionHwidRequired || parseError == null) parseError = it }
                    .getOrNull()
                if (retryParsed?.profiles.isNullOrEmpty() &&
                    SubscriptionHwidRequired.isRejectionHeaders(retryResp.headers)
                ) {
                    parseError = SubscriptionHwidRequired()
                }
                if (retryParsed != null && retryParsed.profiles.size > (parsed?.profiles?.size ?: 0)) {
                    resp = retryResp
                    parsed = retryParsed
                    winnerUa = FALLBACK_UA
                }
            }.onFailure { if (it is SubscriptionHwidRequired || parseError == null) parseError = it }
        }
        val afterFirstPass = parsed?.profiles?.size ?: 0
        if (previousCount > 0 && afterFirstPass in 1 until previousCount && afterFirstPass * 3 <= previousCount) {
            Http.getFull(url, userAgentOverride = winnerUa).onSuccess { retryResp ->
                val retryParsed = runCatching { Subscriptions.parseBodyFull(retryResp.body) }.getOrNull()
                if (retryParsed != null && retryParsed.profiles.size > (parsed?.profiles?.size ?: 0)) {
                    resp = retryResp
                    parsed = retryParsed
                }
            }
        }
        val r = resp
        val p = parsed
        if (r == null || p == null || p.profiles.isEmpty()) {
            return Result.failure(
                (parseError as? SubscriptionHwidRequired) ?: primary.exceptionOrNull() ?: parseError
                    ?: IllegalStateException("subscription body yielded no servers"),
            )
        }
        Log.i(
            TAG,
            "fetchSub: ua='$winnerUa' servers=${p.profiles.size}" +
                if (winnerUa != primaryUa) " (primary ua='$primaryUa' parsed none — fallback UA won)" else "",
        )
        return runCatching {
            val meta = parseSubscriptionHeaders(r.headers).withFallback(p.directives)
            FetchedSub(p.profiles.map { it.copy(subscriptionId = subId) }, meta)
        }
    }

    private fun applyMeta(sub: Subscription, f: FetchedSub): Subscription {
        val base = sub.copy(
            lastUpdated = System.currentTimeMillis(),
            profileCount = f.profiles.size,
            webPageUrl = f.meta.webPageUrl ?: f.meta.supportUrl ?: sub.webPageUrl,
            supportUrl = f.meta.supportUrl ?: sub.supportUrl,
            serverTitle = f.meta.title ?: sub.serverTitle,
            description = f.meta.description ?: sub.description,
            announce = f.meta.announce ?: sub.announce,
            updateIntervalMs = f.meta.updateIntervalMs ?: sub.updateIntervalMs,
        )
        val ui = f.meta.userInfo ?: return base
        return base.copy(
            uploadBytes = ui.upload,
            downloadBytes = ui.download,
            totalBytes = ui.total,
            expireEpochSec = ui.expire,
        )
    }

    @VisibleForTesting
    internal fun reconcile(old: List<Profile>, fresh: List<Profile>): List<Profile> {
        val pool = old.toMutableList()
        val matched = arrayOfNulls<Profile>(fresh.size)
        val unmatchedIndices = ArrayList<Int>()

        fresh.forEachIndexed { index, f ->
            val m = pool.firstOrNull { it.outbound == f.outbound }
                ?: pool.firstOrNull { sameWgIgnoringAwg(it.outbound, f.outbound) }
                ?: pool.firstOrNull { it.name == f.name && it.displayHost == f.displayHost }
            if (m != null) {
                pool.remove(m)
                matched[index] = mergeReconciled(m, f)
            } else {
                unmatchedIndices += index
            }
        }

        if (unmatchedIndices.isNotEmpty() && pool.isNotEmpty()) {
            val freshNameCounts = unmatchedIndices.groupingBy { fresh[it].name }.eachCount()
            val poolNameCounts = pool.groupingBy { it.name }.eachCount()
            for (index in unmatchedIndices) {
                val f = fresh[index]
                val uniqueByName = freshNameCounts[f.name] == 1 && poolNameCounts[f.name] == 1
                val m = if (uniqueByName) pool.firstOrNull { it.name == f.name } else null
                if (m != null) {
                    pool.remove(m)
                    matched[index] = mergeReconciled(m, f)
                } else {
                    matched[index] = f
                }
            }
        }

        return fresh.indices.map { index -> matched[index] ?: fresh[index] }
    }

    private fun mergeReconciled(m: Profile, f: Profile): Profile {
        val mo = m.outbound
        val fo = f.outbound
        val outbound = if (fo is Outbound.WireGuard && mo is Outbound.WireGuard) {
            fo.copy(awg = mo.awg, amneziaUnsupported = mo.amneziaUnsupported)
        } else {
            fo
        }
        val endpointUnchanged = mo == fo || sameWgIgnoringAwg(mo, fo)
        return f.copy(
            outbound = outbound,
            id = m.id,
            latencyMs = if (endpointUnchanged) m.latencyMs else null,
            latencyAtMs = if (endpointUnchanged) m.latencyAtMs else 0L,
            createdAt = m.createdAt,
            favorite = m.favorite,
            excludedFromTest = m.excludedFromTest,
        )
    }

    private fun sameWgIgnoringAwg(a: Outbound, b: Outbound): Boolean =
        a is Outbound.WireGuard && b is Outbound.WireGuard &&
            a.copy(awg = null, amneziaUnsupported = false) == b.copy(awg = null, amneziaUnsupported = false)

    suspend fun addSubscription(name: String, url: String): Result<Int> {
        val sub = Subscription(name = name.ifBlank { url }, url = url)
        update { s -> s.copy(subscriptions = s.subscriptions + sub) }
        return fetchSub(url, sub.id).mapCatching { f ->
            update { s ->
                if (s.subscriptions.none { it.id == sub.id }) return@update s
                s.copy(
                    subscriptions = s.subscriptions.map { if (it.id == sub.id) applyMeta(sub, f) else it },
                    profiles = s.profiles + f.profiles.map { it.withTimestamp() },
                )
            }
            f.profiles.size
        }.recordHwidFailure(sub)
    }

    @Volatile private var lastAutoRefreshAt = 0L

    suspend fun refreshStaleSubscriptions(staleMs: Long) {
        val now = System.currentTimeMillis()
        if (now - lastAutoRefreshAt < staleMs) return
        val due = _state.value.subscriptions.filter { now - it.lastUpdated >= staleMs }
        if (due.isEmpty()) return
        lastAutoRefreshAt = now
        due.forEach { runCatching { updateSubscription(it.id) } }
    }

    suspend fun updateSubscription(id: String): Result<Int> =
        updateSubscriptionWithDiff(id).map { it.currentCount }

    suspend fun updateSubscriptionWithDiff(id: String): Result<SubscriptionDiff> {
        val sub = _state.value.subscriptions.find { it.id == id }
            ?: return Result.failure(IllegalArgumentException("subscription not found"))
        val fetched = fetchSub(sub.url, id, previousCount = sub.profileCount)
        if (fetched.isFailure) {
            Result.failure<Int>(fetched.exceptionOrNull()!!).recordHwidFailure(sub)
            return Result.failure(fetched.exceptionOrNull()!!)
        }
        val f = fetched.getOrThrow()
        var diff: SubscriptionDiff? = null
        val applied = runCatching {
            update { s ->
                val currentSub = s.subscriptions.find { it.id == id } ?: return@update s
                val previous = s.profiles.filter { it.subscriptionId == id }
                val fresh = reconcile(previous, f.profiles)
                val updatedSub = applyMeta(currentSub, f)
                diff = SubscriptionDiffEngine.compute(
                    subscriptionId = id,
                    subscriptionName = updatedSub.displayName,
                    oldProfiles = previous,
                    reconciledProfiles = fresh,
                )
                s.copy(
                    profiles = s.profiles.filterNot { it.subscriptionId == id } +
                        fresh.map { it.withTimestamp() },
                    subscriptions = s.subscriptions.map { if (it.id == id) updatedSub else it },
                )
            }
            diff ?: SubscriptionDiff(
                subscriptionId = id,
                subscriptionName = sub.displayName,
                previousCount = sub.profileCount,
                currentCount = f.profiles.size,
                added = emptyList(),
                removed = emptyList(),
                updated = emptyList(),
            )
        }
        applied.map { it.currentCount }.recordHwidFailure(sub)
        return applied
    }

    suspend fun editSubscription(id: String, name: String, url: String): Result<Int> {
        val sub = _state.value.subscriptions.find { it.id == id }
            ?: return Result.failure(IllegalArgumentException("subscription not found"))
        val newUrl = url.trim()
        val newName = name.trim().ifBlank { newUrl }
        if (newUrl == sub.url) {
            update { s ->
                s.copy(subscriptions = s.subscriptions.map {
                    if (it.id == id) it.copy(name = newName) else it
                })
            }
            return Result.success(sub.profileCount)
        }
        return fetchSub(newUrl, id).mapCatching { f ->
            update { s ->
                if (s.subscriptions.none { it.id == id }) return@update s
                val fresh = reconcile(s.profiles.filter { it.subscriptionId == id }, f.profiles)
                s.copy(
                    profiles = s.profiles.filterNot { it.subscriptionId == id } +
                        fresh.map { it.withTimestamp() },
                    subscriptions = s.subscriptions.map {
                        if (it.id == id) applyMeta(it.copy(name = newName, url = newUrl), f) else it
                    },
                )
            }
            f.profiles.size
        }.recordHwidFailure(sub, newName, newUrl)
    }

    suspend fun deleteSubscription(id: String, keepProfiles: Boolean = false) {
        update { s ->
            s.copy(
                subscriptions = s.subscriptions.filterNot { it.id == id },
                profiles = if (keepProfiles) s.profiles else s.profiles.filterNot { it.subscriptionId == id },
            )
        }
        dismissHwidFailure(id)
    }

    suspend fun addFolder(name: String): Folder {
        val folder = Folder(name = name.trim(), order = (state.value.folders.maxOfOrNull { it.order } ?: -1) + 1)
        update { s -> s.copy(folders = s.folders + folder) }
        return folder
    }

    suspend fun renameFolder(id: String, name: String) = update { s ->
        s.copy(folders = s.folders.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    suspend fun deleteFolder(id: String) = update { s ->
        s.copy(
            folders = s.folders.filterNot { it.id == id },
            subscriptions = s.subscriptions.map { if (it.folderId == id) it.copy(folderId = "") else it },
        )
    }

    suspend fun moveSubscriptionToFolder(subscriptionId: String, folderId: String) = update { s ->
        s.copy(
            subscriptions = s.subscriptions.map {
                if (it.id == subscriptionId) it.copy(folderId = folderId) else it
            },
        )
    }

    suspend fun replaceStore(data: StoreData) = update { data }

    data class MergeResult(val addedProfiles: Int, val addedSubscriptions: Int)

    suspend fun mergeStore(data: StoreData): MergeResult {
        var added = MergeResult(0, 0)
        update { s ->
            val foldersByName = s.folders.associateBy { it.name.trim().lowercase() }
            val existingFolderIds = s.folders.map { it.id }.toMutableSet()
            val newFolders = mutableListOf<Folder>()
            val folderIdRemap = mutableMapOf<String, String>()
            var nextOrder = (s.folders.maxOfOrNull { it.order } ?: -1) + 1
            for (folder in data.folders) {
                val match = foldersByName[folder.name.trim().lowercase()]
                if (match != null) {
                    folderIdRemap[folder.id] = match.id
                } else {
                    val targetId = uniqueId(folder.id, existingFolderIds)
                    newFolders += folder.copy(id = targetId, order = nextOrder++)
                    existingFolderIds += targetId
                    folderIdRemap[folder.id] = targetId
                }
            }

            val existingSubIds = s.subscriptions.map { it.id }.toMutableSet()
            val subIdByUrl = s.subscriptions.associate { it.url to it.id }.toMutableMap()
            val newSubs = mutableListOf<Subscription>()
            val subIdRemap = mutableMapOf<String, String>()
            for (sub in data.subscriptions) {
                val byUrl = subIdByUrl[sub.url]
                if (byUrl != null) {
                    subIdRemap[sub.id] = byUrl
                } else {
                    val targetId = uniqueId(sub.id, existingSubIds)
                    val folder = sub.folderId.takeIf { it.isNotEmpty() }?.let { folderIdRemap[it] } ?: ""
                    val mapped = sub.copy(id = targetId, folderId = folder)
                    newSubs += mapped
                    existingSubIds += targetId
                    subIdByUrl[sub.url] = targetId
                    subIdRemap[sub.id] = targetId
                }
            }
            val existingProfileIds = s.profiles.map { it.id }.toMutableSet()
            val existingProfiles = s.profiles
                .map { it.subscriptionId to it.outbound }
                .toMutableSet()
            val newProfiles = mutableListOf<Profile>()
            for (p in data.profiles) {
                var mapped = p.subscriptionId?.let { subIdRemap[it] }
                    ?.let { p.copy(subscriptionId = it) } ?: p
                val profileKey = mapped.subscriptionId to mapped.outbound
                if (profileKey in existingProfiles) continue
                val targetId = uniqueId(mapped.id, existingProfileIds)
                if (targetId != mapped.id) mapped = mapped.copy(id = targetId)
                newProfiles += mapped.withTimestamp()
                existingProfileIds += mapped.id
                existingProfiles += profileKey
            }
            added = MergeResult(addedProfiles = newProfiles.size, addedSubscriptions = newSubs.size)
            s.copy(
                profiles = s.profiles + newProfiles,
                subscriptions = s.subscriptions + newSubs,
                folders = s.folders + newFolders,
            )
        }
        return added
    }

    private fun Profile.withTimestamp(): Profile =
        if (createdAt == 0L) copy(createdAt = System.currentTimeMillis()) else this

    private fun uniqueId(preferred: String, used: Set<String>): String {
        if (preferred !in used) return preferred
        var suffix = 1
        while ("$preferred-$suffix" in used) suffix++
        return "$preferred-$suffix"
    }

    private companion object {
        private const val TAG = "ProfileRepository"

        private const val FALLBACK_UA = "v2rayNG/1.9.5"
    }
}
