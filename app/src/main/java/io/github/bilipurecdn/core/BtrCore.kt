package io.github.bilipurecdn.core

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-power BTR (Bilibili-thread-ripper) scheduling core.
 *
 * Incorporates upstream fixes (#44 & #47):
 * - Only ordinary `/upgcxcode/` VOD URLs can act as multi-node donors.
 * - MCDN / relay / live / DRM / Akamai URLs bypass multi-node host rewriting.
 * - Uses the user's cross-pool selected nodes (ShieldConfig.resolveActiveAccelPool).
 * - Per-stream HTTP 403/404 circuit breaker & global 412/429 concurrency step-down (180s cooldown).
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

    /**
     * Checks whether [url] is a valid multi-node BTR donor.
     * Strictly rejects MCDN, PCDN, live streams, DRM, and Akamai URLs to avoid HTTP 403 storms.
     */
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

    /**
     * Builds the per-stream candidate host pool strictly from the user's selected acceleration
     * nodes (up to [ShieldConfig.btrMaxPoolSize]), placing the donor's own healthy host as a
     * guaranteed fallback if not already selected.
     */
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

    fun effectiveConcurrency(config: ShieldConfig): Int {
        val configured = config.btrMaxConcurrency.coerceIn(1, 8)
        val now = clockMs()
        if (now < rateLimitCooldownUntilMs.get()) {
            val reduced = (configured - rateLimitStepDown.get()).coerceAtLeast(1)
            return reduced
        }
        rateLimitStepDown.set(0)
        return configured
    }

    fun reportHostStatus(stream: StreamState, host: String, httpCode: Int) {
        when (httpCode) {
            403, 404 -> {
                // Single-stream circuit break for this host
                stream.brokenHosts.add(host)
            }
            412, 429 -> {
                // Step down concurrency and cool down for 180 seconds
                rateLimitStepDown.incrementAndGet()
                rateLimitCooldownUntilMs.set(clockMs() + COOLDOWN_MS)
                stream.brokenHosts.add(host)
            }
        }
    }

    companion object {
        const val COOLDOWN_MS = 180_000L
        const val FALLBACK_USER_AGENT = "Mozilla/5.0 BiliDroid/8.0.0 (bbcallen@gmail.com)"
    }
}
