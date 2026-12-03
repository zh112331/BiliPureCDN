package io.github.bilipurecdn.core

/**
 * Immutable runtime configuration shared across UI, ConfigProvider, RouteEngine,
 * CdnClassifier, BtrCore, and BtrLocalProxy.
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

    // Primary preferred hosts
    val preferredUposHost: String = CdnNodeCatalog.DEFAULT_PREFERRED_HOST,
    val preferredLiveHost: String = CdnNodeCatalog.DEFAULT_LIVE_HOST,

    // Cross-pool multi-selected VOD acceleration nodes
    val selectedAccelNodes: List<String> = CdnNodeCatalog.DEFAULT_SELECTED_NODES,

    // Multi-selected live acceleration nodes (gotcha lines + optional custom)
    val selectedLiveNodes: List<String> = CdnNodeCatalog.DEFAULT_SELECTED_LIVE_NODES,

    // User-defined custom node list
    val customNodes: List<String> = emptyList(),

    // Low-power VOD BTR concurrent range acceleration (off by default)
    val btrEnabled: Boolean = false,
    val btrMaxConcurrency: Int = 4,
    val btrChunkSizeKb: Int = 512,
    val btrMaxPoolSize: Int = 6,

    // Low-power zero-disconnect live multi-line failover (off by default)
    val liveMultiLineEnabled: Boolean = false
) {
    val selectedAccelHostSet: Set<String> by lazy {
        selectedAccelNodes
            .asSequence()
            .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
            .toCollection(LinkedHashSet())
    }

    val selectedLiveHostSet: Set<String> by lazy {
        selectedLiveNodes
            .asSequence()
            .mapNotNull { CdnNodeCatalog.normalizeHost(it) }
            .toCollection(LinkedHashSet())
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

    val effectivePreferredLive: String by lazy {
        val preferred = CdnNodeCatalog.normalizeHost(preferredLiveHost)
        when {
            preferred != null && selectedLiveHostSet.contains(preferred) -> preferred
            selectedLiveHostSet.isNotEmpty() -> selectedLiveHostSet.first()
            preferred != null -> preferred
            else -> CdnNodeCatalog.DEFAULT_LIVE_HOST
        }
    }

    fun resolveActiveAccelPool(limit: Int = btrMaxPoolSize.coerceIn(1, 16)): List<String> {
        val ordered = LinkedHashSet<String>()
        if (selectedAccelHostSet.isNotEmpty()) {
            val pref = CdnNodeCatalog.normalizeHost(preferredUposHost)
            if (pref != null && selectedAccelHostSet.contains(pref)) {
                ordered.add(pref)
            }
            ordered.addAll(selectedAccelHostSet)
        } else {
            CdnNodeCatalog.normalizeHost(preferredUposHost)?.let { ordered.add(it) }
            ordered.addAll(CdnNodeCatalog.DEFAULT_SELECTED_NODES)
        }
        return ordered.take(limit)
    }

    fun resolveActiveLivePool(limit: Int = 6): List<String> {
        val ordered = LinkedHashSet<String>()
        if (selectedLiveHostSet.isNotEmpty()) {
            val pref = CdnNodeCatalog.normalizeHost(preferredLiveHost)
            if (pref != null && selectedLiveHostSet.contains(pref)) {
                ordered.add(pref)
            }
            ordered.addAll(selectedLiveHostSet)
        } else {
            CdnNodeCatalog.normalizeHost(preferredLiveHost)?.let { ordered.add(it) }
            ordered.addAll(CdnNodeCatalog.DEFAULT_SELECTED_LIVE_NODES)
        }
        return ordered.take(limit.coerceIn(1, 12))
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
