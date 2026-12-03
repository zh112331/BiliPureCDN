package io.github.bilipurecdn.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bilipurecdn.core.CdnNode
import io.github.bilipurecdn.core.CdnNodeCatalog
import io.github.bilipurecdn.core.NodePoolCategory
import io.github.bilipurecdn.core.ShieldConfig
import io.github.bilipurecdn.provider.ConfigProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme -> dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(this)
                darkTheme -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colorScheme) {
                BiliPureCdnApp()
            }
        }
    }
}

private enum class BottomTab(val label: String, val icon: ImageVector) {
    SHIELD("防护与加速", Icons.Outlined.Shield),
    NODES("节点挑选", Icons.Outlined.Dns),
    RULES("生效规则", Icons.Outlined.Tune)
}

@Composable
private fun BiliPureCdnApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(ConfigProvider.loadConfig(context)) }
    var currentTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf(NodePoolCategory.MAINLAND) }
    var customHostInput by remember { mutableStateOf("") }
    var customInputError by remember { mutableStateOf<String?>(null) }
    var regionalSearch by remember { mutableStateOf("") }
    var isProbing by remember { mutableStateOf(false) }
    val latencyMap = remember { mutableStateMapOf<String, Long>() }

    fun updateConfig(transform: (ShieldConfig) -> ShieldConfig) {
        val next = transform(config)
        config = next
        ConfigProvider.saveConfig(context, next)
    }

    fun probeHosts(hosts: List<String>, isLivePool: Boolean, autoPickTopN: Int? = null) {
        if (isProbing || hosts.isEmpty()) return
        isProbing = true
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                hosts.distinct().map { host ->
                    async { host to measureHostHeadLatency(host) }
                }.awaitAll()
            }
            for ((host, ms) in results) {
                latencyMap[host] = ms
            }
            if (autoPickTopN != null) {
                val subsetMap = results.toMap()
                if (isLivePool) {
                    val picked = CdnNodeCatalog.pickFastestNodes(
                        latenciesMs = subsetMap,
                        topN = autoPickTopN,
                        existingSelected = config.selectedLiveNodes,
                        replaceExisting = false
                    )
                    updateConfig { it.copy(selectedLiveNodes = picked) }
                } else {
                    val picked = CdnNodeCatalog.pickFastestNodes(
                        latenciesMs = subsetMap,
                        topN = autoPickTopN,
                        existingSelected = config.selectedAccelNodes,
                        replaceExisting = false
                    )
                    updateConfig { it.copy(selectedAccelNodes = picked) }
                }
            }
            isProbing = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (BottomTab.entries[currentTab]) {
                BottomTab.SHIELD -> ShieldTab(
                    config = config,
                    onUpdate = ::updateConfig
                )
                BottomTab.NODES -> NodeSelectionTab(
                    config = config,
                    selectedCategory = selectedCategory,
                    onCategoryChange = { selectedCategory = it },
                    customHostInput = customHostInput,
                    customInputError = customInputError,
                    onCustomInputChange = {
                        customHostInput = it
                        customInputError = null
                    },
                    onAddCustomNode = {
                        val normalized = CdnNodeCatalog.normalizeHost(customHostInput)
                        if (normalized == null) {
                            customInputError = "请输入合法的节点域名或完整 URL（不支持裸 IP）"
                        } else {
                            updateConfig { cfg ->
                                val nextCustom = (cfg.customNodes + normalized).distinct()
                                val isLiveHost = normalized.contains("gotcha")
                                if (isLiveHost) {
                                    cfg.copy(
                                        customNodes = nextCustom,
                                        selectedLiveNodes = (cfg.selectedLiveNodes + normalized).distinct()
                                    )
                                } else {
                                    cfg.copy(
                                        customNodes = nextCustom,
                                        selectedAccelNodes = (cfg.selectedAccelNodes + normalized).distinct()
                                    )
                                }
                            }
                            customHostInput = ""
                            customInputError = null
                        }
                    },
                    onDeleteCustomNode = { host ->
                        updateConfig { cfg ->
                            cfg.copy(
                                customNodes = cfg.customNodes.filterNot { it == host },
                                selectedAccelNodes = cfg.selectedAccelNodes.filterNot { it == host },
                                selectedLiveNodes = cfg.selectedLiveNodes.filterNot { it == host }
                            )
                        }
                    },
                    regionalSearch = regionalSearch,
                    onRegionalSearchChange = { regionalSearch = it },
                    latencyMap = latencyMap,
                    isProbing = isProbing,
                    onProbeHosts = ::probeHosts,
                    onUpdate = ::updateConfig
                )
                BottomTab.RULES -> EffectiveRulesTab(
                    config = config,
                    latencyMap = latencyMap,
                    onUpdate = ::updateConfig
                )
            }

            FloatingPillBottomBar(
                selectedIndex = currentTab,
                onSelect = { currentTab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTab.entries.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val bg = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val fg = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(bg)
                        .clickable { onSelect(index) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ShieldTab(
    config: ShieldConfig,
    onUpdate: ((ShieldConfig) -> ShieldConfig) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "BiliPureCDN",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "LibXposed API 102 · 跨池自由多选 + 不断流多线路直播加速",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "全局防护与调度总开关",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "点播已选 ${config.selectedAccelHostSet.size} 节点 · 直播已选 ${config.selectedLiveHostSet.size} 线路",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { v -> onUpdate { it.copy(enabled = v) } }
                    )
                }
            }
        }

        item {
            SectionCard("PCDN 与线路拦截策略") {
                ToggleRow(
                    title = "拦截 PCDN / 裸 IP 节点",
                    subtitle = "拦截 szbdyd / mountaintoys / 302* 等劣质节点并改写至首选节点",
                    checked = config.blockPcdn,
                    onCheckedChange = { v -> onUpdate { it.copy(blockPcdn = v) } }
                )
                ToggleRow(
                    title = "直接阻断 MCDN（不强换 UPOS）",
                    subtitle = "避免签名不匹配触发 HTTP 403 熔断循环",
                    checked = config.blockMcdnDirect,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMcdnDirect = v) } }
                )
                ToggleRow(
                    title = "屏蔽非标 PCDN 端口 (4480-4490 / 8000-9999)",
                    subtitle = "阻止野生边缘端口拉流",
                    checked = config.blockNonStandardPorts,
                    onCheckedChange = { v -> onUpdate { it.copy(blockNonStandardPorts = v) } }
                )
                ToggleRow(
                    title = "屏蔽未勾选的大陆省内 BCache (cn-*)",
                    subtitle = "保留香港 cn-hk-*，且自动放行你在「节点挑选」中主动勾选的地方节点",
                    checked = config.blockMainlandBcache,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMainlandBcache = v) } }
                )
                ToggleRow(
                    title = "过滤海外直播问题节点 (ov-gotcha208)",
                    subtitle = "自动切换至国内官方直播线路",
                    checked = config.blockOverseasLiveBadNode,
                    onCheckedChange = { v -> onUpdate { it.copy(blockOverseasLiveBadNode = v) } }
                )
                ToggleRow(
                    title = "smtcdns 脱壳还原源站",
                    subtitle = "解析 xy_usource 参数恢复真实源地址",
                    checked = config.unwrapSmtcdns,
                    onCheckedChange = { v -> onUpdate { it.copy(unwrapSmtcdns = v) } }
                )
            }
        }

        item {
            SectionCard("低功耗加速引擎（点播 + 不断流直播）") {
                ToggleRow(
                    title = "启用点播 BTR 多节点并发分片",
                    subtitle = "仅对普通 /upgcxcode/ 点播生效，空闲 15 秒回收线程，不伪造 Web Referer",
                    checked = config.btrEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(btrEnabled = v) } }
                )
                ToggleRow(
                    title = "启用不断流多线路直播加速",
                    subtitle = "自动扩展播放器备选直播线路；FLV 首包前 3.5s 秒切备线，首包后锁定通道 (30s 读超时防断流，绝不中途插写 HTTP 头)",
                    checked = config.liveMultiLineEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(liveMultiLineEnabled = v) } }
                )
                if (config.btrEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "点播并发线程数：${config.btrMaxConcurrency} 路",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = config.btrMaxConcurrency.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(btrMaxConcurrency = v.toInt().coerceIn(1, 8)) } },
                        valueRange = 1f..8f,
                        steps = 6
                    )
                    Text(
                        text = "单次点播并发节点上限：${config.btrMaxPoolSize} 个",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = config.btrMaxPoolSize.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(btrMaxPoolSize = v.toInt().coerceIn(2, 12)) } },
                        valueRange = 2f..12f,
                        steps = 9
                    )
                    Text(
                        text = "点播分片大小：${config.btrChunkSizeKb} KB",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = config.btrChunkSizeKb.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(btrChunkSizeKb = ((v.toInt() / 128) * 128).coerceIn(128, 2048)) } },
                        valueRange = 128f..2048f,
                        steps = 14
                    )
                }
            }
        }
    }
}

@Composable
private fun NodeSelectionTab(
    config: ShieldConfig,
    selectedCategory: NodePoolCategory,
    onCategoryChange: (NodePoolCategory) -> Unit,
    customHostInput: String,
    customInputError: String?,
    onCustomInputChange: (String) -> Unit,
    onAddCustomNode: () -> Unit,
    onDeleteCustomNode: (String) -> Unit,
    regionalSearch: String,
    onRegionalSearchChange: (String) -> Unit,
    latencyMap: Map<String, Long>,
    isProbing: Boolean,
    onProbeHosts: (List<String>, Boolean, Int?) -> Unit,
    onUpdate: ((ShieldConfig) -> ShieldConfig) -> Unit
) {
    val isLivePool = selectedCategory == NodePoolCategory.LIVE
    val categoryNodes = remember(selectedCategory, config.customNodes, regionalSearch) {
        val raw = CdnNodeCatalog.nodesInCategory(selectedCategory, config.customNodes)
        if (selectedCategory == NodePoolCategory.REGIONAL && regionalSearch.isNotBlank()) {
            val q = regionalSearch.trim().lowercase()
            raw.filter {
                it.label.lowercase().contains(q) ||
                    it.provider.lowercase().contains(q) ||
                    it.regionTag.lowercase().contains(q) ||
                    it.host.lowercase().contains(q)
            }
        } else {
            raw
        }
    }

    val activeSelectedSet = if (isLivePool) config.selectedLiveHostSet else config.selectedAccelHostSet
    val categorySelectedCount = categoryNodes.count { it.host in activeSelectedSet }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "跨节点池自由挑选",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "点播节点可在大陆主干/港澳台/地方池/自定义中混选；直播线路可在「直播线路」池自由多选备选与标星首选。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isLivePool) {
                                    "当前已选 ${config.selectedLiveHostSet.size} 条直播线路"
                                } else {
                                    "当前已选 ${config.selectedAccelHostSet.size} 个点播加速节点"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (isLivePool) {
                                    "★ 首选直播：${config.effectivePreferredLive}"
                                } else {
                                    "★ 首选点播：${config.effectivePreferredUpos}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { onProbeHosts(categoryNodes.map { it.host }, isLivePool, null) },
                            label = { Text("测速当前池") },
                            leadingIcon = { Icon(Icons.Outlined.Speed, null, Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { onProbeHosts(categoryNodes.map { it.host }, isLivePool, 3) },
                            label = { Text("自动增选本池最快 Top 3") },
                            leadingIcon = { Icon(Icons.Outlined.Bolt, null, Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = {
                                if (isLivePool) {
                                    onUpdate { it.copy(selectedLiveNodes = CdnNodeCatalog.DEFAULT_SELECTED_LIVE_NODES) }
                                } else {
                                    onUpdate { it.copy(selectedAccelNodes = CdnNodeCatalog.DEFAULT_SELECTED_NODES) }
                                }
                            },
                            label = { Text("恢复推荐默认") }
                        )
                        AssistChip(
                            onClick = {
                                if (isLivePool) {
                                    onUpdate { it.copy(selectedLiveNodes = emptyList()) }
                                } else {
                                    onUpdate { it.copy(selectedAccelNodes = emptyList()) }
                                }
                            },
                            label = { Text("清空当前") }
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NodePoolCategory.entries.forEach { cat ->
                    val targetSet = if (cat == NodePoolCategory.LIVE) {
                        config.selectedLiveHostSet
                    } else {
                        config.selectedAccelHostSet
                    }
                    val countInCat = CdnNodeCatalog.nodesInCategory(cat, config.customNodes)
                        .count { it.host in targetSet }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onCategoryChange(cat) },
                        label = {
                            Text(if (countInCat > 0) "${cat.title} ($countInCat)" else cat.title)
                        }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedCategory.title} · 已选 $categorySelectedCount / ${categoryNodes.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val poolHosts = categoryNodes.map { it.host }
                            onUpdate { cfg ->
                                if (isLivePool) {
                                    cfg.copy(selectedLiveNodes = CdnNodeCatalog.selectPoolNodes(cfg.selectedLiveNodes, poolHosts))
                                } else {
                                    cfg.copy(selectedAccelNodes = CdnNodeCatalog.selectPoolNodes(cfg.selectedAccelNodes, poolHosts))
                                }
                            }
                        }
                    ) { Text("全选本池") }
                    TextButton(
                        onClick = {
                            val poolHosts = categoryNodes.map { it.host }
                            onUpdate { cfg ->
                                if (isLivePool) {
                                    cfg.copy(selectedLiveNodes = CdnNodeCatalog.deselectPoolNodes(cfg.selectedLiveNodes, poolHosts))
                                } else {
                                    cfg.copy(selectedAccelNodes = CdnNodeCatalog.deselectPoolNodes(cfg.selectedAccelNodes, poolHosts))
                                }
                            }
                        }
                    ) { Text("取消本池") }
                }
            }
        }

        if (selectedCategory == NodePoolCategory.REGIONAL) {
            item {
                OutlinedTextField(
                    value = regionalSearch,
                    onValueChange = onRegionalSearchChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("按地区 / 运营商筛选（如 江西、移动、电信、联通）") }
                )
            }
        }

        if (selectedCategory == NodePoolCategory.CUSTOM) {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "添加自定义节点（含 gotcha 自动归入直播，其余归入点播）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customHostInput,
                                onValueChange = onCustomInputChange,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                isError = customInputError != null,
                                shape = RoundedCornerShape(14.dp),
                                placeholder = { Text("如 upos-sz-mirrorcos.bilivideo.com") }
                            )
                            Button(
                                onClick = onAddCustomNode,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "添加")
                            }
                        }
                        if (customInputError != null) {
                            Text(
                                text = customInputError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        if (categoryNodes.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Text(
                        text = if (selectedCategory == NodePoolCategory.CUSTOM) {
                            "还没有自定义节点。在上方输入域名后点击 + 即可添加并参与加速。"
                        } else {
                            "当前筛选条件下暂无匹配节点。"
                        },
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(categoryNodes, key = { it.host }) { node ->
                val nodeIsLive = isLivePool || (node.category == NodePoolCategory.CUSTOM && node.host.contains("gotcha"))
                val checked = if (nodeIsLive) node.host in config.selectedLiveHostSet else node.host in config.selectedAccelHostSet
                val preferred = if (nodeIsLive) config.effectivePreferredLive == node.host else config.effectivePreferredUpos == node.host
                NodeRowCard(
                    node = node,
                    checked = checked,
                    isPreferred = preferred,
                    latencyMs = latencyMap[node.host],
                    canDelete = node.category == NodePoolCategory.CUSTOM,
                    onToggle = {
                        onUpdate { cfg ->
                            if (nodeIsLive) {
                                cfg.copy(selectedLiveNodes = CdnNodeCatalog.toggleNodeSelection(cfg.selectedLiveNodes, node.host))
                            } else {
                                cfg.copy(selectedAccelNodes = CdnNodeCatalog.toggleNodeSelection(cfg.selectedAccelNodes, node.host))
                            }
                        }
                    },
                    onSetPreferred = {
                        onUpdate { cfg ->
                            if (nodeIsLive) {
                                val ensured = if (node.host in cfg.selectedLiveHostSet) cfg.selectedLiveNodes else listOf(node.host) + cfg.selectedLiveNodes
                                cfg.copy(preferredLiveHost = node.host, selectedLiveNodes = ensured.distinct())
                            } else {
                                val ensured = if (node.host in cfg.selectedAccelHostSet) cfg.selectedAccelNodes else listOf(node.host) + cfg.selectedAccelNodes
                                cfg.copy(preferredUposHost = node.host, selectedAccelNodes = ensured.distinct())
                            }
                        }
                    },
                    onDelete = { onDeleteCustomNode(node.host) }
                )
            }
        }
    }
}

@Composable
private fun NodeRowCard(
    node: CdnNode,
    checked: Boolean,
    isPreferred: Boolean,
    latencyMs: Long?,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onSetPreferred: () -> Unit,
    onDelete: () -> Unit
) {
    val border = if (checked) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
        shape = RoundedCornerShape(18.dp),
        border = border,
        colors = CardDefaults.cardColors(
            containerColor = if (checked) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = node.provider,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (latencyMs != null) {
                        val msText = if (latencyMs > 0) "${latencyMs}ms" else "超时"
                        Text(
                            text = msText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (latencyMs in 1..150) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Text(
                    text = node.host,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onSetPreferred) {
                Icon(
                    imageVector = if (isPreferred) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = "设为首选主节点",
                    tint = if (isPreferred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "删除自定义节点",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun EffectiveRulesTab(
    config: ShieldConfig,
    latencyMap: Map<String, Long>,
    onUpdate: ((ShieldConfig) -> ShieldConfig) -> Unit
) {
    val activeVodPool = remember(config) { config.resolveActiveAccelPool() }
    val activeLivePool = remember(config) { config.resolveActiveLivePool() }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "当前生效加速池与规则",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "以下为实际运行的点播多节点池与不断流直播备选线路列表。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            SectionCard("点播加速节点 (${activeVodPool.size} 个)") {
                activeVodPool.forEachIndexed { index, host ->
                    val ms = latencyMap[host]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (index == 0) "★ ${index + 1}. $host" else "${index + 1}. $host",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (ms != null) {
                            Text(
                                text = if (ms > 0) "${ms}ms" else "超时",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard("直播备选线路 (${activeLivePool.size} 条)") {
                activeLivePool.forEachIndexed { index, host ->
                    val ms = latencyMap[host]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (index == 0) "★ ${index + 1}. $host" else "${index + 1}. $host",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (ms != null) {
                            Text(
                                text = if (ms > 0) "${ms}ms" else "超时",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "直播防断流机制：FLV 仅在首包到达前 3.5s 内尝试秒切备线；首包送达后锁定该连接（30s 超时）不再插写 HTTP 头；HLS (.m3u8) 仅扩充原生备选列表以防相对路径断流。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard("白名单协同与重置") {
                Text(
                    text = "• 主动勾选的地方节点 (cn-*) 与自定义节点自动豁免 BCache 拦截。\n" +
                        "• 直播与点播均保留原始 URL 兜底，单线或全部候选不可达时回退原生播放。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onUpdate { ShieldConfig() } },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("重置全部配置为默认推荐")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun measureHostHeadLatency(host: String): Long {
    val start = System.nanoTime()
    var conn: HttpURLConnection? = null
    return try {
        conn = (URL("https://$host/crossdomain.xml").openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 2_500
            readTimeout = 2_500
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Mozilla/5.0 BiliDroid/8.0.0 (bbcallen@gmail.com)")
        }
        val code = conn.responseCode
        if (code in 200..499) {
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        } else {
            -1L
        }
    } catch (_: Throwable) {
        -1L
    } finally {
        conn?.disconnect()
    }
}
