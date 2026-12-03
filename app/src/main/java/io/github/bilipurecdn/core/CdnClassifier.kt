package io.github.bilipurecdn.core

import java.net.URI
import java.util.Locale

enum class HostKind {
    OFFICIAL_UPOS,
    OFFICIAL_LIVE,
    USER_SELECTED_ACCEL,
    MAINLAND_BCACHE,
    MCDN,
    PCDN,
    OVERSEAS_BAD_LIVE,
    SMTCDNS_WRAPPER,
    OTHER
}

/**
 * Pure in-memory URL/host classifier ported from make-bilibili-great-again-unified.user.js
 * and synchronized with BiliPureCDN's cross-pool multi-node selection rules.
 */
object CdnClassifier {

    private val IPV4_REGEX = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val MCDN_REGEX = Regex("""(^|\.)mcdn\.bilivideo\.(com|cn|net)$""")
    private val MAINLAND_BCACHE_REGEX = Regex("""^cn-(?!hk-)[a-z0-9-]+\.bilivideo\.(com|cn|net)$""")
    private val PCDN_HOST_REGEX = Regex(
        """(^|\.)(szbdyd\.com|mountaintoys\.cn|nexusedgeio\.com|ahdohpiechei\.com|xycdn\.com|302\d*\.bilivideo\.(com|cn|net)|p2p\.bilivideo\.(com|cn|net))$"""
    )
    private val XY_PCDN_PREFIX_REGEX = Regex("""^xy\d+x\d+x\d+x\d+xy\.""")
    private val OFFICIAL_UPOS_REGEX = Regex(
        """^(upos-[a-z0-9-]+\.bilivideo\.(com|cn|net)|cn-hk-[a-z0-9-]+\.bilivideo\.(com|cn|net)|upos-hz-mirrorakam\.akamaized\.net)$"""
    )
    private val OFFICIAL_LIVE_REGEX = Regex("""^[a-z0-9-]+--cn-gotcha[a-z0-9-]+\.bilivideo\.(com|cn|net)$""")
    private val OVERSEAS_BAD_LIVE_REGEX = Regex("""^[a-z0-9-]+--ov-gotcha208[a-z0-9-]*\.bilivideo\.(com|cn|net)$""")
    private val SMTCDNS_REGEX = Regex("""(^|\.)smtcdns\.(net|com)$""")

    fun isNonStandardPcdnPort(port: Int): Boolean {
        if (port <= 0 || port == 80 || port == 443) return false
        return (port in 4480..4490) || (port in 8000..9999)
    }

    fun isLoopback(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        return h == "127.0.0.1" || h == "localhost" || h == "::1"
    }

    fun classify(url: String, config: ShieldConfig): HostKind {
        val uri = try {
            URI(url)
        } catch (_: Throwable) {
            return HostKind.OTHER
        }
        val rawHost = uri.host ?: return HostKind.OTHER
        val host = rawHost.lowercase(Locale.ROOT)
        if (isLoopback(host)) return HostKind.OTHER

        // Explicit user-selected acceleration nodes (including regional cn-* or custom nodes)
        // are always trusted and never misclassified as blocked BCache/PCDN.
        if (config.selectedAccelHostSet.contains(host)) {
            return HostKind.USER_SELECTED_ACCEL
        }

        if (config.unwrapSmtcdns && SMTCDNS_REGEX.containsMatchIn(host)) {
            return HostKind.SMTCDNS_WRAPPER
        }

        // MCDN hosts are identified by hostname first: their non-standard ports are part of the
        // MCDN transport and must not be reclassified as wild PCDN by the port heuristic.
        if (MCDN_REGEX.containsMatchIn(host)) {
            return HostKind.MCDN
        }

        if (config.blockNonStandardPorts && isNonStandardPcdnPort(uri.port)) {
            return HostKind.PCDN
        }

        if (IPV4_REGEX.matches(host) || host.contains(':')) {
            return HostKind.PCDN
        }

        if (PCDN_HOST_REGEX.containsMatchIn(host) || XY_PCDN_PREFIX_REGEX.containsMatchIn(host)) {
            return HostKind.PCDN
        }

        if (config.blockOverseasLiveBadNode && OVERSEAS_BAD_LIVE_REGEX.containsMatchIn(host)) {
            return HostKind.OVERSEAS_BAD_LIVE
        }

        if (OFFICIAL_LIVE_REGEX.matches(host)) {
            return HostKind.OFFICIAL_LIVE
        }

        if (OFFICIAL_UPOS_REGEX.matches(host)) {
            // Note: upos-sz-mirror14b.bilivideo.com works properly on Android clients
            // and is intentionally NOT blocked here.
            return HostKind.OFFICIAL_UPOS
        }

        if (MAINLAND_BCACHE_REGEX.matches(host)) {
            return HostKind.MAINLAND_BCACHE
        }

        return HostKind.OTHER
    }
}
