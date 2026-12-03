package io.github.bilipurecdn.core

/**
 * Immutable runtime configuration shared between the settings UI, ConfigProvider,
 * RouteEngine, CdnClassifier, and BtrCore.
 *
 * Node selection model (v1.2.0):
 * Instead of forcing a single exclusive pool preset, the user picks any subset of
 * individual nodes across all pools (Mainland, Overseas, Regional, Custom) into
 * [selectedAccelNodes], while [customNodes] stores user-managed custom hosts that
 * can be toggled on/off individually alongside built-in nodes.
 */
data class ShieldConfig(
    val enabled: Boolean = true,
    val blockPcdn: Boolean = true,
    val blockMcdnDirect: Boolean = true,
    val blockNonStandardPorts: Boolean = true,
    val blockMainlandBcache: Boolean = true,
    val blockOverseasLiveBadNode: Boolean = true,
    val unwrapSmtcdns: Boolean = true,
    val hookMossGrpc: Boolean = false,

    // Primary preferred host for single-stream PCDN/BCache rewrite & BTR priority #1
    val preferredUposHost: String = CdnNodeCatalog.DEFAULT_PREFERRED_HOST,
    val preferredLiveHost: String = CdnNodeCatalog.DEFAULT_LIVE_HOST,

    // Cross-pool multi-selected nodes used for acceleration (ordered LinkedHashSet semantics)
    val selectedAccelNodes: List<String> = CdnNodeCatalog.DEFAULT_SELECTED_NODES,

    // User-defined custom node list (each entry can be independently selected in selectedAccelNodes)
    val customNodes: List<String> = emptyList(),

    // Low-power BTR concurrent range acceleration (off by default)
    val btrEnabled: Boolean = false,
    val btrMaxConcurrency: Int = 4,
    val btrChunkSizeKb: Int = 512,
    val btrMaxPoolSize: Int = 6
) {
    /**
     * Normalized set of user-selected acceleration hosts.
     * Any host explicitly chosen here is exempt from the mainland `cn-*` BCache blocker,
     * preventing conflicts when a user intentionally selects a local regional or custom node.
     */
    val selectedAccelHostSet: Set<String> by lazy {
        selectedAccelNodes
            .asSequence()
            .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
            .toCollection(LinkedHashSet())
    }

    val normalizedCustomNodes: List<String> by lazy {
        customNodes
            .asSequence()
            .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
            .distinct()
            .toList()
    }

    val effectivePreferredUpos: String by lazy {
        val preferred = CdnNodeCatalog.normalizeHost(preferredUposHost)
        when {
            preferred != null && selectedAccelHostSet.contains(preferred) -> preferred
            selectedAccelHostSet.isNotEmpty() -> selectedAccelHostSet.first()
            preferred != null -> preferred
            else -> CdnNodeCatalog.DEFAULT_PREFERRED_HOST
        }
    }

    /**
     * Ordered active acceleration pool passed to BtrCore and RouteEngine fallback.
     * Priority order:
     * 1. [effectivePreferredUpos] first (if present)
     * 2. Remaining hosts from [selectedAccelNodes] in user order
     * 3. Fallback to [CdnNodeCatalog.DEFAULT_SELECTED_NODES] only if user cleared every node
     */
    fun resolveActiveAccelPool(limit: Int = btrMaxPoolSize.coerceIn(1, 16)): List<String> {
        val ordered = LinkedHashSet<String>()
        if (selectedAccelHostSet.isNotEmpty()) {
            val pref = CdnNodeCatalog.normalizeHost(preferredUposHost)
            if (pref != null && selectedAccelHostSet.contains(pref)) {
                ordered.add(pref)
            }
            for (host in selectedAccelHostSet) {
                ordered.add(host)
            }
        } else {
            val pref = CdnNodeCatalog.normalizeHost(preferredUposHost)
            if (pref != null) ordered.add(pref)
            ordered.addAll(CdnNodeCatalog.DEFAULT_SELECTED_NODES)
        }
        return ordered.take(limit)
    }

    companion object {
        const val SERIAL_DELIMITER = "|"

        fun encodeHostList(hosts: Collection<String>): String =
            hosts.asSequence()
                .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
                .distinct()
                .joinToString(SERIAL_DELIMITER)

        fun decodeHostList(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(SERIAL_DELIMITER, ",", "\n", ";", " ")
                .asSequence()
                .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
                .distinct()
                .toList()
        }
    }
}
