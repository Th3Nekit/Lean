package com.th3web.lean.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.UUID

@Immutable
@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val outbound: Outbound,
    val subscriptionId: String? = null,
    val latencyMs: Int? = null,
    val latencyAtMs: Long = 0,
    val createdAt: Long = 0L,
    val favorite: Boolean = false,
    val excludedFromTest: Boolean = false,
) {
    val displayHost: String get() = when (val o = outbound) {
        is Outbound.Auto -> "auto · ${o.nodes.size}"
        else -> "${o.server}:${o.serverPort}"
    }
}

@Immutable
@Serializable
data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val lastUpdated: Long = 0L,
    val profileCount: Int = 0,
    val webPageUrl: String = "",
    val serverTitle: String = "",
    val description: String = "",
    val supportUrl: String = "",
    val announce: String = "",
    val uploadBytes: Long? = null,
    val downloadBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireEpochSec: Long? = null,
    val updateIntervalMs: Long = 0L,
    val folderId: String = "",
) {
    val usedBytes: Long? get() =
        if (uploadBytes == null && downloadBytes == null) null
        else (uploadBytes ?: 0L) + (downloadBytes ?: 0L)

    val isUnlimited: Boolean get() = totalBytes == 0L

    val hasTraffic: Boolean get() = usedBytes != null || totalBytes != null

    private val expireMsOrNull: Long? get() =
        expireEpochSec?.takeIf { it in 1L..32_000_000_000L }?.times(1000)

    val isExpired: Boolean get() =
        expireMsOrNull?.let { it < System.currentTimeMillis() } ?: false

    val daysLeft: Int? get() =
        expireMsOrNull?.let { ((it - System.currentTimeMillis()).coerceAtLeast(0L) / 86_400_000L).toInt() }

    val displayName: String get() =
        if ((name == url || name.isBlank()) && serverTitle.isNotBlank()) serverTitle else name
}

@Immutable
@Serializable
data class Folder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val order: Int = 0,
)
