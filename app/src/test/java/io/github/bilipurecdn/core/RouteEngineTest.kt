package io.github.bilipurecdn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `hls m3u8 is never classified as flv proxy target`() {
        assertTrue(RouteEngine.isLiveFlvUrl("https://d1--cn-gotcha204.bilivideo.com/live-bvc/123.flv?sign=a"))
        assertFalse(RouteEngine.isLiveFlvUrl("https://d1--cn-gotcha204.bilivideo.com/live-bvc/123/master.m3u8?sign=a"))
    }

    @Test
    fun `live candidate filter expands backup gotcha lines and keeps original tail fallback`() {
        val cfg = ShieldConfig(
            liveMultiLineEnabled = true,
            preferredLiveHost = "d1--cn-gotcha204.bilivideo.com",
            selectedLiveNodes = listOf(
                "d1--cn-gotcha204.bilivideo.com",
                "d1--cn-gotcha105.bilivideo.com"
            )
        )
        val raw = listOf("https://101.206.106.156/live-bvc/1.flv?sign=abc%2F1")
        val result = RouteEngine.filterCandidateUrls(raw, cfg)
        assertTrue(result.contains("https://d1--cn-gotcha204.bilivideo.com/live-bvc/1.flv?sign=abc%2F1"))
        assertTrue(result.contains("https://d1--cn-gotcha105.bilivideo.com/live-bvc/1.flv?sign=abc%2F1"))
        assertEquals("https://101.206.106.156/live-bvc/1.flv?sign=abc%2F1", result.last())
    }
}
