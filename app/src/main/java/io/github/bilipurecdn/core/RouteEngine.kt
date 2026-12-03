package io.github.bilipurecdn.core

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed class RouteDecision {
    data class Allow(val url: String) : RouteDecision()
    data class Rewrite(val url: String, val reason: String) : RouteDecision()
    data class Block(val reason: String) : RouteDecision()
}

/**
 * Pure synchronous in-memory URL router with zero percent-encoding corruption.
 */
object RouteEngine {

    fun replaceHostPreservingRawQuery(url: String, newHost: String): String {
        val schemeIdx = url.indexOf("://")
        if (schemeIdx < 0) return url
        val authorityStart = schemeIdx + 3
        val pathStart = url.indexOf('/', authorityStart)
        val queryStart = url.indexOf('?', authorityStart)
        val authorityEnd = when {
            pathStart >= 0 && queryStart >= 0 -> minOf(pathStart, queryStart)
            pathStart >= 0 -> pathStart
            queryStart >= 0 -> queryStart
            else -> url.length
        }
        val scheme = url.substring(0, schemeIdx)
        val suffix = url.substring(authorityEnd)
        return "$scheme://$newHost$suffix"
    }

    fun tryUnwrapOrigin(url: String): String? {
        val queryIdx = url.indexOf('?')
        if (queryIdx < 0) return null
        val rawQuery = url.substring(queryIdx + 1)
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            if (key == "xy_usource" || key == "url" || key == "origin") {
                val decoded = try {
                    URLDecoder.decode(value, StandardCharsets.UTF_8.name())
                } catch (_: Throwable) {
                    value
                }
                if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                    return decoded
                }
                val host = CdnNodeCatalog.normalizeHost(decoded)
                if (host != null) {
                    return replaceHostPreservingRawQuery(url, host)
                }
            }
        }
        return null
    }

    fun isLiveStreamUrl(url: String): Boolean {
        return url.contains("/live-bvc/") || url.contains("gotcha") || url.contains(".flv") || url.contains(".m3u8")
    }

    /**
     * HLS `.m3u8` playlists contain relative segment URIs that break if proxied through `127.0.0.1`.
     * Only continuous HTTP-FLV live streams should enter the local pre-first-byte failover proxy.
     */
    fun isLiveFlvUrl(url: String): Boolean {
        if (url.contains(".m3u8", ignoreCase = true)) return false
        return url.contains(".flv", ignoreCase = true) ||
            (url.contains("/live-bvc/") && !url.contains(".m3u8", ignoreCase = true))
    }

    fun route(url: String, config: ShieldConfig): RouteDecision {
        if (!config.enabled || url.isBlank()) return RouteDecision.Allow(url)
        if (!url.startsWith("http://") && !url.startsWith("https://")) return RouteDecision.Allow(url)

        val kind = CdnClassifier.classify(url, config)
        return when (kind) {
            HostKind.USER_SELECTED_ACCEL -> RouteDecision.Allow(url)
            HostKind.OFFICIAL_UPOS, HostKind.OFFICIAL_LIVE, HostKind.OTHER -> RouteDecision.Allow(url)

            HostKind.SMTCDNS_WRAPPER -> {
                val unwrapped = tryUnwrapOrigin(url)
                if (unwrapped != null && unwrapped != url) {
                    RouteDecision.Rewrite(unwrapped, "smtcdns-unwrap")
                } else if (config.blockPcdn) {
                    RouteDecision.Block("smtcdns-pcdn")
                } else {
                    RouteDecision.Allow(url)
                }
            }

            HostKind.MCDN -> {
                if (config.blockMcdnDirect) {
                    RouteDecision.Block("mcdn-direct-block")
                } else {
                    RouteDecision.Allow(url)
                }
            }

            HostKind.PCDN -> {
                if (!config.blockPcdn) return RouteDecision.Allow(url)
                if (isLiveStreamUrl(url)) {
                    RouteDecision.Rewrite(
                        replaceHostPreservingRawQuery(url, config.effectivePreferredLive),
                        "live-pcdn-rewrite"
                    )
                } else if (url.contains("/upgcxcode/")) {
                    RouteDecision.Rewrite(
                        replaceHostPreservingRawQuery(url, config.effectivePreferredUpos),
                        "vod-pcdn-rewrite"
                    )
                } else {
                    RouteDecision.Block("pcdn-block")
                }
            }

            HostKind.OVERSEAS_BAD_LIVE -> {
                RouteDecision.Rewrite(
                    replaceHostPreservingRawQuery(url, config.effectivePreferredLive),
                    "live-ov208-rewrite"
                )
            }

            HostKind.MAINLAND_BCACHE -> {
                if (!config.blockMainlandBcache) return RouteDecision.Allow(url)
                if (url.contains("/upgcxcode/")) {
                    RouteDecision.Rewrite(
                        replaceHostPreservingRawQuery(url, config.effectivePreferredUpos),
                        "bcache-rewrite"
                    )
                } else {
                    RouteDecision.Block("bcache-block")
                }
            }
        }
    }

    /**
     * Filters backup URL candidates and, for live streams when [ShieldConfig.liveMultiLineEnabled]
     * is active, appends user-selected `gotcha` backup lines while keeping the original fallback intact.
     */
    fun filterCandidateUrls(candidates: List<String>, config: ShieldConfig): List<String> {
        if (!config.enabled || candidates.isEmpty()) return candidates
        val accepted = LinkedHashSet<String>()
        var liveSeedUrl: String? = null

        for (url in candidates) {
            when (val decision = route(url, config)) {
                is RouteDecision.Allow -> {
                    accepted.add(decision.url)
                    if (liveSeedUrl == null && isLiveStreamUrl(decision.url)) liveSeedUrl = decision.url
                }
                is RouteDecision.Rewrite -> {
                    accepted.add(decision.url)
                    if (liveSeedUrl == null && isLiveStreamUrl(decision.url)) liveSeedUrl = decision.url
                }
                is RouteDecision.Block -> { /* drop blocked PCDN/MCDN candidate */ }
            }
        }

        if (config.liveMultiLineEnabled && liveSeedUrl != null) {
            for (liveHost in config.resolveActiveLivePool()) {
                accepted.add(replaceHostPreservingRawQuery(liveSeedUrl, liveHost))
            }
            // Keep original candidate tail as last-resort fallback so live never stalls
            for (url in candidates) {
                accepted.add(url)
            }
        }

        return if (accepted.isNotEmpty()) accepted.toList() else candidates
    }
}
