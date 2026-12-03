package io.github.bilipurecdn.core

import java.net.URI
import java.util.Locale

enum class NodePoolCategory(val title: String, val subtitle: String) {
    MAINLAND("大陆主干", "官方 UPOS 大厂主干镜像（点播多节点挑选）"),
    OVERSEAS("港澳台/海外", "香港 Equinix、海外 UPOS 与 Akamai 国际节点"),
    REGIONAL("地方节点池", "各省运营商自建 BCache 节点，按本地宽带自由勾选"),
    LIVE("直播线路", "官方 gotcha 直播线路，支持多选备选与首包秒切"),
    CUSTOM("自定义节点", "用户手动添加的节点，可自由勾选至点播或直播")
}

data class CdnNode(
    val host: String,
    val label: String,
    val provider: String,
    val category: NodePoolCategory,
    val regionTag: String = ""
)

object CdnNodeCatalog {

    const val DEFAULT_PREFERRED_HOST = "upos-sz-mirrorcoso1.bilivideo.com"
    const val DEFAULT_LIVE_HOST = "d1--cn-gotcha204.bilivideo.com"

    val DEFAULT_SELECTED_NODES: List<String> = listOf(
        "upos-sz-mirrorcoso1.bilivideo.com",
        "upos-sz-mirrorcos.bilivideo.com",
        "upos-sz-mirrorali.bilivideo.com",
        "upos-sz-mirrorhw.bilivideo.com"
    )

    val DEFAULT_SELECTED_LIVE_NODES: List<String> = listOf(
        "d1--cn-gotcha204.bilivideo.com",
        "d1--cn-gotcha204b.bilivideo.com",
        "d1--cn-gotcha105.bilivideo.com",
        "d1--cn-gotcha07b.bilivideo.com"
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
        CdnNode("cn-jxnc-cmcc-bcache-06.bilivideo.com", "江西南昌 移动 06", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jxnc-cmcc-bcache-01.bilivideo.com", "江西南昌 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jxnc-ct-01-01.bilivideo.com", "江西南昌 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-gdgz-ct-01-01.bilivideo.com", "广东广州 电信 01", "电信", NodePoolCategory.REGIONAL, "华南"),
        CdnNode("cn-gdgz-cmcc-bcache-01.bilivideo.com", "广东广州 移动 01", "移动", NodePoolCategory.REGIONAL, "华南"),
        CdnNode("cn-gdfs-cu-01-01.bilivideo.com", "广东佛山 联通 01", "联通", NodePoolCategory.REGIONAL, "华南"),
        CdnNode("cn-zjhz-ct-01-01.bilivideo.com", "浙江杭州 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-zjhz-cmcc-bcache-01.bilivideo.com", "浙江杭州 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jsnj-ct-01-01.bilivideo.com", "江苏南京 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-jssz-cmcc-bcache-01.bilivideo.com", "江苏苏州 移动 01", "移动", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-shfx-cu-01-01.bilivideo.com", "上海奉贤 联通 01", "联通", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-shfx-ct-01-01.bilivideo.com", "上海奉贤 电信 01", "电信", NodePoolCategory.REGIONAL, "华东"),
        CdnNode("cn-bj-cc-01-01.bilivideo.com", "北京 联通/多线 01", "联通", NodePoolCategory.REGIONAL, "华北"),
        CdnNode("cn-tj-cu-01-01.bilivideo.com", "天津 联通 01", "联通", NodePoolCategory.REGIONAL, "华北"),
        CdnNode("cn-hbwh-ct-01-01.bilivideo.com", "湖北武汉 电信 01", "电信", NodePoolCategory.REGIONAL, "华中"),
        CdnNode("cn-hncs-cmcc-bcache-01.bilivideo.com", "湖南长沙 移动 01", "移动", NodePoolCategory.REGIONAL, "华中"),
        CdnNode("cn-sccd-ct-01-01.bilivideo.com", "四川成都 电信 01", "电信", NodePoolCategory.REGIONAL, "西南"),
        CdnNode("cn-sccd-cmcc-bcache-01.bilivideo.com", "四川成都 移动 01", "移动", NodePoolCategory.REGIONAL, "西南")
    )

    val LIVE_NODES: List<CdnNode> = listOf(
        CdnNode("d1--cn-gotcha204.bilivideo.com", "官方直播 204 主线", "腾讯云", NodePoolCategory.LIVE, "直播"),
        CdnNode("d1--cn-gotcha204b.bilivideo.com", "官方直播 204b 备线", "腾讯云", NodePoolCategory.LIVE, "直播"),
        CdnNode("d1--cn-gotcha105.bilivideo.com", "官方直播 105", "阿里云", NodePoolCategory.LIVE, "直播"),
        CdnNode("d1--cn-gotcha07b.bilivideo.com", "官方直播 07b", "网宿", NodePoolCategory.LIVE, "直播"),
        CdnNode("d1--cn-gotcha209b.bilivideo.com", "官方直播 209b", "华为云", NodePoolCategory.LIVE, "直播"),
        CdnNode("c1--cn-gotcha208b.bilivideo.com", "官方直播 208b (国内)", "自建CDN", NodePoolCategory.LIVE, "直播")
    )

    val LIVE_OFFICIAL_NODES: List<String> = LIVE_NODES.map { it.host }

    private val HOST_REGEX = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$""")

    fun nodesInCategory(category: NodePoolCategory, customNodes: List<String>): List<CdnNode> {
        return when (category) {
            NodePoolCategory.MAINLAND -> MAINLAND_NODES
            NodePoolCategory.OVERSEAS -> OVERSEAS_NODES
            NodePoolCategory.REGIONAL -> REGIONAL_NODES
            NodePoolCategory.LIVE -> LIVE_NODES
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
        if (lower.all { it.isDigit() || it == '.' }) return null
        return if (HOST_REGEX.matches(lower)) lower else null
    }

    fun toggleNodeSelection(currentSelected: List<String>, host: String): List<String> {
        val normalized = normalizeHost(host) ?: return currentSelected
        val set = currentSelected.mapNotNull { normalizeHost(it) }.toCollection(LinkedHashSet())
        if (!set.remove(normalized)) {
            set.add(normalized)
        }
        return set.toList()
    }

    fun selectPoolNodes(currentSelected: List<String>, poolHosts: Collection<String>): List<String> {
        val set = currentSelected.mapNotNull { normalizeHost(it) }.toCollection(LinkedHashSet())
        for (h in poolHosts) {
            normalizeHost(h)?.let { set.add(it) }
        }
        return set.toList()
    }

    fun deselectPoolNodes(currentSelected: List<String>, poolHosts: Collection<String>): List<String> {
        val toRemove = poolHosts.mapNotNull { normalizeHost(it) }.toHashSet()
        return currentSelected
            .mapNotNull { normalizeHost(it) }
            .filterNot { it in toRemove }
            .distinct()
    }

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
