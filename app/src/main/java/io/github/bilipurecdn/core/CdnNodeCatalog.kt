package io.github.bilipurecdn.core

import java.net.URI
import java.util.Locale

enum class NodePoolCategory(val title: String, val subtitle: String) {
    MAINLAND("大陆主干", "官方 UPOS 大厂主干镜像（腾讯/阿里/华为/百度/网宿/金山/七牛）"),
    OVERSEAS("港澳台/海外", "香港 Equinix、海外 UPOS 与 Akamai 国际节点"),
    REGIONAL("地方节点池", "各省运营商自建 BCache 节点，按本地宽带自由勾选加速"),
    CUSTOM("自定义节点", "用户手动添加的节点，可与其他池中节点自由混选")
}

data class CdnNode(
    val host: String,
    val label: String,
    val provider: String,
    val category: NodePoolCategory,
    val regionTag: String = ""
)

/**
 * Full catalog of Bilibili CDN nodes inspired by PiliPlusX / Bilibili-thread-ripper,
 * organized into browsable pools where the user freely multi-selects individual nodes
 * across pools rather than being locked into a single pool preset.
 */
object CdnNodeCatalog {

    const val DEFAULT_PREFERRED_HOST = "upos-sz-mirrorcoso1.bilivideo.com"
    const val DEFAULT_LIVE_HOST = "d1--cn-gotcha204.bilivideo.com"

    val DEFAULT_SELECTED_NODES: List<String> = listOf(
        "upos-sz-mirrorcoso1.bilivideo.com",
        "upos-sz-mirrorcos.bilivideo.com",
        "upos-sz-mirrorali.bilivideo.com",
        "upos-sz-mirrorhw.bilivideo.com"
    )

    val MAINLAND_NODES: List<CdnNode> = listOf(
        CdnNode("upos-sz-mirrorcoso1.bilivideo.com", "腾讯 COS O1", "腾讯云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorcos.bilivideo.com", "腾讯 COS 主干", "腾讯云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorcosb.bilivideo.com", "腾讯 COS 备线", "腾讯云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorali.bilivideo.com", "阿里 OSS 主干", "阿里云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorali01.bilivideo.com", "阿里 OSS 01", "阿里云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorali02.bilivideo.com", "阿里 OSS 02", "阿里云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorali03.bilivideo.com", "阿里 OSS 03", "阿里云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorhw.bilivideo.com", "华为云主干", "华为云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorhwb.bilivideo.com", "华为云备线", "华为云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorhwo1.bilivideo.com", "华为云 O1", "华为云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorbos.bilivideo.com", "百度云 BOS", "百度云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorbd.bilivideo.com", "百度云 BD", "百度云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirror08c.bilivideo.com", "网宿 08c", "网宿", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirror14b.bilivideo.com", "网宿 14b (Android 可用)", "网宿", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorks3.bilivideo.com", "金山云 KS3", "金山云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorks3b.bilivideo.com", "金山云 KS3B", "金山云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorkodo.bilivideo.com", "七牛云 Kodo", "七牛云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-mirrorkodoo1.bilivideo.com", "七牛云 O1", "七牛云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-estgoss.bilivideo.com", "阿里 ESTG", "阿里云", NodePoolCategory.MAINLAND, "大陆"),
        CdnNode("upos-sz-estghw.bilivideo.com", "华为 ESTG", "华为云", NodePoolCategory.MAINLAND, "大陆")
    )

    val OVERSEAS_NODES: List<CdnNode> = listOf(
        CdnNode("cn-hk-eq-01-01.bilivideo.com", "香港 Equinix 01", "香港自建", NodePoolCategory.OVERSEAS, "香港"),
        CdnNode("cn-hk-eq-01-03.bilivideo.com", "香港 Equinix 03", "香港自建", NodePoolCategory.OVERSEAS, "香港"),
        CdnNode("upos-sz-mirrorcosov.bilivideo.com", "腾讯海外 COSOV", "腾讯云海外", NodePoolCategory.OVERSEAS, "海外"),
        CdnNode("upos-sz-mirroraliov.bilivideo.com", "阿里海外 ALIOV", "阿里云海外", NodePoolCategory.OVERSEAS, "海外"),
        CdnNode("upos-sz-mirrorhwov.bilivideo.com", "华为海外 HWOV", "华为云海外", NodePoolCategory.OVERSEAS, "海外"),
        CdnNode("upos-hz-mirrorakam.akamaized.net", "Akamai 国际", "Akamai", NodePoolCategory.OVERSEAS, "全球")
    )

    val REGIONAL_NODES: List<CdnNode> = listOf(
        // 江西
        CdnNode("cn-jxnc-cmcc-bcache-06.bilivideo.com", "江西南昌 移动 06", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jxnc-cmcc-bcache-01.bilivideo.com", "江西南昌 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jxnc-ct-01-01.bilivideo.com", "江西南昌 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        // 广东 / 华南
        CdnNode("cn-gdgz-ct-01-01.bilivideo.com", "广东广州 电信 01", "电信", NodePoolCategory.REGIONAL, "华南"),
        CdnNode("cn-gdgz-cmcc-bcache-01.bilivideo.com", "广东广州 移动 01", "移动", NodePoolCategory.REGIONAL, "华南"),
        CdnNode("cn-gdfs-cu-01-01.bilivideo.com", "广东佛山 联通 01", "联通", NodePoolCategory.REGIONAL, "华南"),
        // 浙江 / 江苏 / 上海 / 华东
        CdnNode("cn-zjhz-ct-01-01.bilivideo.com", "浙江杭州 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-zjhz-cmcc-bcache-01.bilivideo.com", "浙江杭州 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jsnj-ct-01-01.bilivideo.com", "江苏南京 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jssz-cmcc-bcache-01.bilivideo.com", "江苏苏州 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-shfx-cu-01-01.bilivideo.com", "上海奉贤 联通 01", "联通", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-shfx-ct-01-01.bilivideo.com", "上海奉贤 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        // 华北 / 华中 / 西南
        CdnNode("cn-bj-cc-01-01.bilivideo.com", "北京 联通/多线 01", "联通", NodePoolCategory.REGIONAL, "华北"),
        CdnNode("cn-tj-cu-01-01.bilivideo.com", "天津 联通 01", "联通", NodePoolCategory.REGIONAL, "华北"),
        CdnNode("cn-hbwh-ct-01-01.bilivideo.com", "湖北武汉 电信 01", "电信", NodePoolCategory.REGIONAL, "华中"),
        CdnNode("cn-hncs-cmcc-bcache-01.bilivideo.com", "湖南长沙 移动 01", "移动", NodePoolCategory.REGIONAL, "华中"),
        CdnNode("cn-sccd-ct-01-01.bilivideo.com", "四川成都 电信 01", "电信", NodePoolCategory.REGIONAL, "西南"),
        CdnNode("cn-sccd-cmcc-bcache-01.bilivideo.com", "四川成都 移动 01", "移动", NodePoolCategory.REGIONAL, "西南")
    )

    val LIVE_OFFICIAL_NODES: List<String> = listOf(
        "d1--cn-gotcha204.bilivideo.com",
        "d1--cn-gotcha204b.bilivideo.com",
        "d1--cn-gotcha105.bilivideo.com",
        "d1--cn-gotcha07b.bilivideo.com",
        "d1--cn-gotcha209b.bilivideo.com",
        "c1--cn-gotcha208b.bilivideo.com"
    )

    val ALL_BUILTIN_NODES: List<CdnNode> = MAINLAND_NODES + OVERSEAS_NODES + REGIONAL_NODES

    private val HOST_REGEX = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$""")

    fun nodesInCategory(category: NodePoolCategory, customNodes: List<String>): List<CdnNode> {
        return when (category) {
            NodePoolCategory.MAINLAND -> MAINLAND_NODES
            NodePoolCategory.OVERSEAS -> OVERSEAS_NODES
            NodePoolCategory.REGIONAL -> REGIONAL_NODES
            NodePoolCategory.CUSTOM -> customNodes.mapNotNull { normalizeHost(it) }.distinct().map { host ->
                CdnNode(
                    host = host,
                    label = host.removeSuffix(".bilivideo.com").removeSuffix(".bilivideo.cn"),
                    provider = "自定义",
                    category = NodePoolCategory.CUSTOM,
                    regionTag = "自定义"
                )
            }
        }
    }

    /**
     * Extracts and validates a clean hostname from either a bare hostname or a full URL.
     * Rejects IP literals, ports, whitespace, or invalid domain strings.
     */
    fun normalizeHost(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val candidate = if (trimmed.contains("://")) {
            try {
                URI(trimmed).host
            } catch (_: Throwable) {
                null
            }
        } else {
            trimmed.substringBefore('/').substringBefore('?').substringBefore(':')
        } ?: return null

        val lower = candidate.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (lower.isEmpty() || lower.length > 253) return null
        // Reject IPv4 bare literals
        if (lower.all { it.isDigit() || it == '.' }) return null
        return if (HOST_REGEX.matches(lower)) lower else null
    }

    /**
     * Toggles a single node in [currentSelected] while preserving insertion order.
     */
    fun toggleNodeSelection(currentSelected: List<String>, host: String): List<String> {
        val normalized = normalizeHost(host) ?: return currentSelected
        val set = currentSelected.mapNotNull { normalizeHost(it) }.toCollection(LinkedHashSet())
        if (!set.remove(normalized)) {
            set.add(normalized)
        }
        return set.toList()
    }

    /**
     * Adds every node in [poolHosts] to [currentSelected] without disturbing selections from other pools.
     */
    fun selectPoolNodes(currentSelected: List<String>, poolHosts: Collection<String>): List<String> {
        val set = currentSelected.mapNotNull { normalizeHost(it) }.toCollection(LinkedHashSet())
        for (h in poolHosts) {
            normalizeHost(h)?.let { set.add(it) }
        }
        return set.toList()
    }

    /**
     * Removes only the nodes belonging to [poolHosts] from [currentSelected], keeping other pools intact.
     */
    fun deselectPoolNodes(currentSelected: List<String>, poolHosts: Collection<String>): List<String> {
        val toRemove = poolHosts.mapNotNull { normalizeHost(it) }.toHashSet()
        return currentSelected
            .mapNotNull { normalizeHost(it) }
            .filterNot { it in toRemove }
            .distinct()
    }

    /**
     * Selects the fastest [topN] reachable nodes from a latency map (host -> latencyMs),
     * optionally merging into [existingSelected] or replacing it.
     */
    fun pickFastestNodes(
        latenciesMs: Map<String, Long>,
        topN: Int,
        existingSelected: List<String> = emptyList(),
        replaceExisting: Boolean = true
    ): List<String> {
        val fastest = latenciesMs.entries
            .asSequence()
            .filter { it.value in 1L..5000L }
            .sortedBy { it.value }
            .mapNotNull { normalizeHost(it.key) }
            .distinct()
            .take(topN.coerceAtLeast(1))
            .toList()
        if (fastest.isEmpty()) return existingSelected
        if (replaceExisting) return fastest
        val merged = LinkedHashSet<String>(fastest)
        existingSelected.mapNotNull { normalizeHost(it) }.forEach { merged.add(it) }
        return merged.toList()
    }
}
