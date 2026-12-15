package com.th3web.lean.data.parse

import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.net.SubscriptionHwidRequired

object Subscriptions {
    data class ParsedSubscription(
        val profiles: List<Profile>,
        val directives: BodyDirectives,
    )

    fun parseBody(body: String): List<Profile> = try {
        parseBodyFull(body).profiles
    } catch (_: SubscriptionHwidRequired) {
        emptyList()
    }

    fun parseBodyFull(body: String): ParsedSubscription {
        val text = decodeBody(body)
        if (text.isEmpty()) return ParsedSubscription(emptyList(), BodyDirectives())
        val candidates = buildList {
            if (looksLikeBase64(text)) decodeBase64Tolerant(text)?.let { add(it) }
            add(text)
        }
        for (sniffSrc in candidates) {
            if (SubscriptionHwidRequired.isRejectionBody(sniffSrc)) throw SubscriptionHwidRequired()
            val sniff = sniffSrc.removePrefix("\uFEFF")
            if (sniff.startsWith("[") || sniff.startsWith("{")) {
                val jsonProfiles = XrayConfig.parse(sniff).ifEmpty { ProxyConfigFiles.parse(sniff) }
                if (jsonProfiles.isNotEmpty()) {
                    rejectPlaceholder(jsonProfiles)
                    return ParsedSubscription(jsonProfiles, BodyDirectives())
                }
            }
        }
        for (candidate in candidates) {
            val (wgProfiles, shareText) = extractWgProfiles(candidate)
            val lines = shareText.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }
            val directives = extractDirectives(lines)
            val shareProfiles = lines.filterNot { it.startsWith("#") }
                .mapNotNull { ShareLinks.parse(it) }
            val profiles = (shareProfiles + wgProfiles).ifEmpty { ProxyConfigFiles.parse(candidate) }
            if (profiles.isNotEmpty() || directives != BodyDirectives()) {
                rejectPlaceholder(profiles)
                return ParsedSubscription(profiles, directives)
            }
        }
        return ParsedSubscription(emptyList(), BodyDirectives())
    }

    private fun rejectPlaceholder(profiles: List<Profile>) {
        if (SubscriptionHwidRequired.isPlaceholder(profiles)) throw SubscriptionHwidRequired()
    }

    private fun extractWgProfiles(candidate: String): Pair<List<Profile>, String> {
        if (!WgConfig.looksLikeWgConf(candidate)) return emptyList<Profile>() to candidate

        val lines = candidate.split('\n')
        val nonWgLines = mutableListOf<String>()
        val wgProfiles = mutableListOf<Profile>()
        val blockLines = mutableListOf<String>()

        fun isInterfaceHeader(line: String): Boolean =
            line.trim().equals("[Interface]", ignoreCase = true)

        fun isDirective(line: String): Boolean {
            val t = line.trim()
            if (!t.startsWith("#")) return false
            return ':' in t.drop(1).substringBefore(' ').substringBefore('\t')
        }

        fun flushBlock() {
            if (blockLines.isEmpty()) return
            val block = blockLines.joinToString("\n")
            WgConfig.parseProfile(block, fallbackName = "")?.let { wgProfiles += it }
            blockLines.clear()
        }

        fun isShareLink(line: String): Boolean = "://" in line.trim()

        var inBlock = false
        for (line in lines) {
            if (isInterfaceHeader(line)) {
                flushBlock()
                val prev = nonWgLines.lastOrNull()?.trim()
                if (prev != null && (prev.startsWith("#") || prev.startsWith(";")) && !isDirective(prev)) {
                    blockLines += nonWgLines.removeAt(nonWgLines.lastIndex)
                }
                inBlock = true
            } else if (inBlock && (isDirective(line) || isShareLink(line))) {
                flushBlock()
                inBlock = false
            }
            if (inBlock) blockLines += line else nonWgLines += line
        }
        flushBlock()

        return wgProfiles to nonWgLines.joinToString("\n")
    }

    private fun decodeBody(raw: String): String {
        val t = raw.trim()
        val lower = t.lowercase()
        return when {
            lower.startsWith("base64:gzip:") || lower.startsWith("gzip:base64:") ->
                decodeBase64TolerantBytes(t.substring(12))?.let { gunzip(it) } ?: t
            lower.startsWith("base64:") -> decodeBase64Tolerant(t.substring(7)) ?: t
            lower.startsWith("gzip:") -> gunzip(t.substring(5).toByteArray(Charsets.ISO_8859_1)) ?: t
            else -> t
        }.trim()
    }

    private fun extractDirectives(lines: List<String>): BodyDirectives {
        var d = BodyDirectives()
        for (l in lines) when {
            l.startsWith("#profile-title:") -> {
                val decoded = maybeBase64(l.substring(15))
                val titleLines = decoded.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                val first = titleLines.firstOrNull() ?: ""
                d = d.copy(
                    title = first.substringBefore('|').trim().ifEmpty { null },
                    description = first.substringAfter('|', "").trim().ifEmpty { null }
                        ?: titleLines.drop(1).joinToString("\n").ifEmpty { null },
                )
            }
            l.startsWith("#profile-description:") -> d = d.copy(
                description = maybeBase64(l.substring(21)).trim().ifEmpty { null })
            l.startsWith("#profile-update-interval:") -> d = d.copy(
                updateIntervalMs = l.substring(25).trim().toLongOrNull()
                    ?.takeIf { it > 0 }?.times(3_600_000L))
            l.startsWith("#profile-web-page-url:") -> d = d.copy(
                webPageUrl = l.substring(22).trim().ifEmpty { null })
            l.startsWith("#support-url:") -> d = d.copy(
                supportUrl = l.substring(13).trim().ifEmpty { null })
            l.startsWith("#announce:") -> d = d.copy(
                announce = maybeBase64(l.substring(10)).trim().ifEmpty { null })
        }
        return d
    }
}
