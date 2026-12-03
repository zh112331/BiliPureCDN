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
    fun `live pool selection puts preferred live node first`() {
        val cfg = ShieldConfig(
            preferredLiveHost = "d1--cn-gotcha105.bilivideo.com",
            selectedLiveNodes = listOf(
                "d1--cn-gotcha204.bilivideo.com",
                "d1--cn-gotcha105.bilivideo.com",
                "d1--cn-gotcha07b.bilivideo.com"
            )
        )
        assertEquals(
            listOf(
                "d1--cn-gotcha105.bilivideo.com",
                "d1--cn-gotcha204.bilivideo.com",
                "d1--cn-gotcha07b.bilivideo.com"
            ),
            cfg.resolveActiveLivePool()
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
