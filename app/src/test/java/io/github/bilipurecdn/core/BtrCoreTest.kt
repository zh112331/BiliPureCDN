package io.github.bilipurecdn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BtrCoreTest {

    @Test
    fun `mcdn and live streams are rejected as VOD range donors`() {
        val core = BtrCore()
        val cfg = ShieldConfig(btrEnabled = true)
        assertFalse(core.isEligibleDonor("https://xy1.mcdn.bilivideo.cn/upgcxcode/1.m4s", cfg))
        assertFalse(core.isEligibleDonor("https://d1--cn-gotcha204.bilivideo.com/live-bvc/1.flv", cfg))
        assertTrue(core.isEligibleDonor("https://upos-sz-mirrorcoso1.bilivideo.com/upgcxcode/1.m4s", cfg))
    }

    @Test
    fun `live candidate builder preserves originalUrl as last-resort fallback`() {
        val core = BtrCore()
        val cfg = ShieldConfig(
            liveMultiLineEnabled = true,
            preferredLiveHost = "d1--cn-gotcha204.bilivideo.com",
            selectedLiveNodes = listOf("d1--cn-gotcha204.bilivideo.com", "d1--cn-gotcha105.bilivideo.com")
        )
        val routed = "https://d1--cn-gotcha204.bilivideo.com/live-bvc/1.flv?sign=abc%2Fdef"
        val orig = "https://d1--ov-gotcha208.bilivideo.com/live-bvc/1.flv?sign=abc%2Fdef"
        val list = core.buildLiveCandidateUrls(routed, orig, cfg)
        assertEquals(routed, list.first())
        assertTrue(list.contains("https://d1--cn-gotcha105.bilivideo.com/live-bvc/1.flv?sign=abc%2Fdef"))
        assertEquals(orig, list.last())
    }

    @Test
    fun `stream pool uses cross-pool user-selected nodes and respects circuit breaker and 429 cooldown`() {
        var now = 1_000L
        val core = BtrCore(clockMs = { now })
        val cfg = ShieldConfig(
            btrEnabled = true,
            btrMaxConcurrency = 4,
            btrMaxPoolSize = 4,
            preferredUposHost = "upos-sz-mirrorcoso1.bilivideo.com",
            selectedAccelNodes = listOf(
                "upos-sz-mirrorcoso1.bilivideo.com",
                "cn-jxnc-cmcc-bcache-06.bilivideo.com",
                "custom-fast.bilivideo.com"
            ),
            customNodes = listOf("custom-fast.bilivideo.com")
        )

        val stream = core.createStreamState("https://upos-sz-mirrorcoso1.bilivideo.com/upgcxcode/1.m4s", cfg)
        assertEquals(
            listOf(
                "upos-sz-mirrorcoso1.bilivideo.com",
                "cn-jxnc-cmcc-bcache-06.bilivideo.com",
                "custom-fast.bilivideo.com"
            ),
            stream.candidateHosts
        )

        core.reportHostStatus(stream, "upos-sz-mirrorcoso1.bilivideo.com", 403)
        assertTrue(stream.brokenHosts.contains("upos-sz-mirrorcoso1.bilivideo.com"))

        core.reportHostStatus(stream, "custom-fast.bilivideo.com", 429)
        assertEquals(3, core.effectiveConcurrency(cfg))

        now += BtrCore.COOLDOWN_MS + 1L
        assertEquals(4, core.effectiveConcurrency(cfg))
    }
}
