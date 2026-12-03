package io.github.bilipurecdn.core

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-power BTR scheduling core for VOD range concurrency and live pre-first-byte failover.
 */
class BtrCore(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val rateLimitCooldownUntilMs = AtomicLong(0L)
    private val rateLimitStepDown = AtomicInteger(0)

    data class StreamState(
        val donorUrl: String,
        val candidateHosts: List<String>,
        val brokenHosts: MutableSet<String> = ConcurrentHashMap.newKeySet(),
        val cursor: AtomicInteger = AtomicInteger(0)
    ) {
        fun nextHealthyHost(): String? {
            if (candidateHosts.isEmpty()) return null
            val size = candidateHosts.size
            for (i in 0 until size) {
                val idx = Math.floorMod(cursor.getAndIncrement(), size)
                val host = candidateHosts[idx]
                if (!brokenHosts.contains(host)) return host
            }
            return null
        }
    }

    fun isEligibleDonor(url: String, config: ShieldConfig): Boolean {
        if (!config.enabled || !config.btrEnabled) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        if (!url.contains("/upgcxcode/")) return false
        if (RouteEngine.isLiveStreamUrl(url)) return false
        if (url.contains("drm", ignoreCase = true)) return false

        val uri = try {
            URI(url)
        } catch (_: Throwable) {
            return false
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (CdnClassifier.isLoopback(host)) return false
        if (host.endsWith(".akamaized.net")) return false

        val kind = CdnClassifier.classify(url, config)
        return kind == HostKind.OFFICIAL_UPOS ||
            kind == HostKind.USER_SELECTED_ACCEL ||
            kind == HostKind.MAINLAND_BCACHE
    }

    fun createStreamState(donorUrl: String, config: ShieldConfig): StreamState {
        val activePool = config.resolveActiveAccelPool(config.btrMaxPoolSize)
        val hosts = LinkedHashSet<String>(activePool)
        val donorHost = try {
            URI(donorUrl).host?.lowercase(Locale.ROOT)
        } catch (_: Throwable) {
            null
        }
        if (donorHost != null && !hosts.contains(donorHost)) {
            hosts.add(donorHost)
        }
        return StreamState(donorUrl = donorUrl, candidateHosts = hosts.toList())
    }

    /**
     * Builds ordered live candidate URLs for pre-first-byte failover:
     * 1. Preferred + user-selected live nodes
     * 2. Routed URL itself
     * 3. Original URL as last-resort fallback (matching jh-mmm live stability fix)
     */
    fun buildLiveCandidateUrls(routedUrl: String, originalUrl: String, config: ShieldConfig): List<String> {
        val urls = LinkedHashSet<String>()
        for (host in config.resolveActiveLivePool()) {
            urls.add(RouteEngine.replaceHostPreservingRawQuery(routedUrl, host))
        }
        urls.add(routedUrl)
        if (originalUrl.startsWith("http://") || originalUrl.startsWith("https://")) {
            urls.add(originalUrl)
        }
        return urls.toList()
    }

    fun effectiveConcurrency(config: ShieldConfig): Int {
        val configured = config.btrMaxConcurrency.coerceIn(1, 8)
        val now = clockMs()
        if (now < rateLimitCooldownUntilMs.get()) {
            return (configured - rateLimitStepDown.get()).coerceAtLeast(1)
        }
        rateLimitStepDown.set(0)
        return configured
    }

    fun reportHostStatus(stream: StreamState, host: String, httpCode: Int) {
        when (httpCode) {
            403, 404 -> stream.brokenHosts.add(host)
            412, 429 -> {
                rateLimitStepDown.incrementAndGet()
                rateLimitCooldownUntilMs.set(clockMs() + COOLDOWN_MS)
                stream.brokenHosts.add(host)
            }
        }
    }

    companion object {
        const val COOLDOWN_MS = 180_000L
        const val LIVE_READ_TIMEOUT_MS = 30_000
        const val LIVE_FIRST_BYTE_TIMEOUT_MS = 3_500L
        const val FALLBACK_USER_AGENT = "Mozilla/5.0 BiliDroid/8.0.0 (bbcallen@gmail.com)"
    }
}
