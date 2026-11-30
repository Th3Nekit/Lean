package com.th3web.lean.data.parse

data class SubscriptionUserInfo(
    val upload: Long?,
    val download: Long?,
    val total: Long?,
    val expire: Long?,
)

data class SubscriptionMeta(
    val title: String? = null,
    val description: String? = null,
    val updateIntervalMs: Long? = null,
    val webPageUrl: String? = null,
    val supportUrl: String? = null,
    val announce: String? = null,
    val userInfo: SubscriptionUserInfo? = null,
)

data class BodyDirectives(
    val title: String? = null,
    val description: String? = null,
    val updateIntervalMs: Long? = null,
    val webPageUrl: String? = null,
    val supportUrl: String? = null,
    val announce: String? = null,
)

fun maybeBase64(v: String): String {
    val t = v.trim()
    return if (t.startsWith("base64:", ignoreCase = true))
        decodeBase64Tolerant(t.substring(7)) ?: t
    else t
}

fun normalizeExpire(n: Long?): Long? = when {
    n == null -> null
    n <= 0L -> null
    n > 32_000_000_000L -> n / 1000
    else -> n
}

fun parseUserInfo(raw: String?): SubscriptionUserInfo? {
    val v = raw?.trim() ?: return null
    if (v.isEmpty() || v == "0") return null
    var up: Long? = null
    var down: Long? = null
    var total: Long? = null
    var exp: Long? = null
    v.split(';').forEach { part ->
        val kv = part.split('=', limit = 2)
        if (kv.size != 2) return@forEach
        val n = kv[1].trim().toLongOrNull() ?: return@forEach
        when (kv[0].trim().lowercase()) {
            "upload" -> up = n
            "download" -> down = n
            "total" -> total = n
            "expire" -> exp = normalizeExpire(n)
        }
    }
    return if (up != null || down != null || total != null || exp != null)
        SubscriptionUserInfo(up, down, total, exp) else null
}

fun parseSubscriptionHeaders(h: Map<String, String>): SubscriptionMeta {
    val rawTitle = (h["profile-title"] ?: h["subscription-name"])?.let { maybeBase64(it) }
    val userInfo = parseUserInfo(h["subscription-userinfo"])
    val headerExpire = normalizeExpire(h["profile-expire"]?.trim()?.toLongOrNull())
    val mergedUserInfo = when {
        userInfo == null && headerExpire == null -> null
        userInfo == null -> SubscriptionUserInfo(null, null, null, headerExpire)
        userInfo.expire == null -> userInfo.copy(expire = headerExpire)
        else -> userInfo
    }
    return SubscriptionMeta(
        title = rawTitle?.substringBefore('|')?.trim()?.ifEmpty { null },
        description = h["profile-description"]?.let { maybeBase64(it) }?.trim()?.ifEmpty { null }
            ?: rawTitle?.substringAfter('|', "")?.trim()?.ifEmpty { null },
        updateIntervalMs = h["profile-update-interval"]?.trim()?.toLongOrNull()
            ?.takeIf { it > 0 }?.times(3_600_000L),
        webPageUrl = (h["profile-web-page-url"] ?: h["homepage"])?.trim()?.ifEmpty { null },
        supportUrl = h["support-url"]?.trim()?.ifEmpty { null },
        announce = h["announce"]?.let { maybeBase64(it) }?.trim()?.ifEmpty { null },
        userInfo = mergedUserInfo,
    )
}

fun SubscriptionMeta.withFallback(d: BodyDirectives) = SubscriptionMeta(
    title = title ?: d.title,
    description = description ?: d.description,
    updateIntervalMs = updateIntervalMs ?: d.updateIntervalMs,
    webPageUrl = webPageUrl ?: d.webPageUrl,
    supportUrl = supportUrl ?: d.supportUrl,
    announce = announce ?: d.announce,
    userInfo = userInfo,
)
