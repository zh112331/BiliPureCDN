package io.github.bilipurecdn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteEngineTest {

    @Test
    fun `replaceHostPreservingRawQuery keeps percent-encoded tokens intact`() {
        val raw = "https://101.206.106.156/live-bvc/stream.flv?sign=abc%2Fdef%2B123%3D%3D&os=live"
        val rewritten = RouteEngine.replaceHostPreservingRawQuery(raw, "d1--cn-gotcha204.bilivideo.com")
        assertEquals(
            "https://d1--cn-gotcha204.bilivideo.com/live-bvc/stream.flv?sign=abc%2Fdef%2B123%3D%3D&os=live",
            rewritten
        )
    }

    @Test
    fun `mcdn is blocked directly instead of host-swapped to upos`() {
        val cfg = ShieldConfig(blockMcdnDirect = true)
        val decision = RouteEngine.route("https://xy1.mcdn.bilivideo.cn/upgcxcode/1.m4s", cfg)
        assertTrue(decision is RouteDecision.Block)
    }

    @Test
    fun `user-selected regional node is allowed while unselected bcache rewrites to preferred host`() {
        val cfg = ShieldConfig(
            blockMainlandBcache = true,
            preferredUposHost = "upos-sz-mirrorcoso1.bilivideo.com",
            selectedAccelNodes = listOf(
                "upos-sz-mirrorcoso1.bilivideo.com",
                "cn-jxnc-cmcc-bcache-06.bilivideo.com"
            )
        )
        val allowed = RouteEngine.route("https://cn-jxnc-cmcc-bcache-06.bilivideo.com/upgcxcode/a.m4s", cfg)
        assertTrue(allowed is RouteDecision.Allow)

        val rewritten = RouteEngine.route("https://cn-hbwh-ct-01-01.bilivideo.com/upgcxcode/a.m4s", cfg)
        assertTrue(rewritten is RouteDecision.Rewrite)
        assertEquals(
            "https://upos-sz-mirrorcoso1.bilivideo.com/upgcxcode/a.m4s",
            (rewritten as RouteDecision.Rewrite).url
        )
    }
}
