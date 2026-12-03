package io.github.bilipurecdn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CdnNodeCatalogTest {

    @Test
    fun `cross-pool multi-node selection combines mainland regional and custom nodes`() {
        var selected = listOf("upos-sz-mirrorcoso1.bilivideo.com")
        selected = CdnNodeCatalog.toggleNodeSelection(selected, "cn-jxnc-cmcc-bcache-06.bilivideo.com")
        selected = CdnNodeCatalog.toggleNodeSelection(selected, "custom-edge.bilivideo.com")

        val cfg = ShieldConfig(
            preferredUposHost = "cn-jxnc-cmcc-bcache-06.bilivideo.com",
            selectedAccelNodes = selected,
            customNodes = listOf("custom-edge.bilivideo.com"),
            btrMaxPoolSize = 6
        )

        val active = cfg.resolveActiveAccelPool()
        assertEquals(
            listOf(
                "cn-jxnc-cmcc-bcache-06.bilivideo.com",
                "upos-sz-mirrorcoso1.bilivideo.com",
                "custom-edge.bilivideo.com"
            ),
            active
        )
    }

    @Test
    fun `pool-scoped deselect preserves selections from other pools`() {
        val initial = listOf(
            "upos-sz-mirrorcoso1.bilivideo.com",
            "cn-hk-eq-01-01.bilivideo.com",
            "cn-jxnc-cmcc-bcache-06.bilivideo.com"
        )
        val afterDeselectRegional = CdnNodeCatalog.deselectPoolNodes(
            initial,
            CdnNodeCatalog.REGIONAL_NODES.map { it.host }
        )
        assertEquals(
            listOf("upos-sz-mirrorcoso1.bilivideo.com", "cn-hk-eq-01-01.bilivideo.com"),
            afterDeselectRegional
        )
    }

    @Test
    fun `normalizeHost extracts host from full URL and rejects bare IPs`() {
        assertEquals(
            "upos-sz-mirrorali.bilivideo.com",
            CdnNodeCatalog.normalizeHost("https://UPOS-SZ-MirrorAli.bilivideo.com:443/upgcxcode/test.m4s")
        )
        assertNull(CdnNodeCatalog.normalizeHost("101.206.106.156"))
        assertNull(CdnNodeCatalog.normalizeHost("   "))
    }

    @Test
    fun `empty selection falls back safely to default mainland core nodes`() {
        val cfg = ShieldConfig(selectedAccelNodes = emptyList())
        val active = cfg.resolveActiveAccelPool()
        assertTrue(active.isNotEmpty())
        assertTrue(active.contains(CdnNodeCatalog.DEFAULT_PREFERRED_HOST))
    }

    @Test
    fun `pickFastestNodes picks top reachable nodes and ignores timeouts`() {
        val picked = CdnNodeCatalog.pickFastestNodes(
            latenciesMs = mapOf(
                "upos-sz-mirrorcos.bilivideo.com" to 42L,
                "upos-sz-mirrorali.bilivideo.com" to 19L,
                "upos-sz-mirrorhw.bilivideo.com" to -1L,
                "cn-jxnc-cmcc-bcache-06.bilivideo.com" to 11L
            ),
            topN = 2,
            replaceExisting = true
        )
        assertEquals(
            listOf("cn-jxnc-cmcc-bcache-06.bilivideo.com", "upos-sz-mirrorali.bilivideo.com"),
            picked
        )
        assertFalse(picked.contains("upos-sz-mirrorhw.bilivideo.com"))
    }
}
