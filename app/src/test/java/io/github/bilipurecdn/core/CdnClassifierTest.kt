package io.github.bilipurecdn.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CdnClassifierTest {

    @Test
    fun `user-selected regional bcache node is whitelisted while unselected regional node is blocked`() {
        val cfg = ShieldConfig(
            blockMainlandBcache = true,
            selectedAccelNodes = listOf(
                "upos-sz-mirrorcoso1.bilivideo.com",
                "cn-jxnc-cmcc-bcache-06.bilivideo.com"
            )
        )

        assertEquals(
            HostKind.USER_SELECTED_ACCEL,
            CdnClassifier.classify("https://cn-jxnc-cmcc-bcache-06.bilivideo.com/upgcxcode/1.m4s", cfg)
        )
        assertEquals(
            HostKind.MAINLAND_BCACHE,
            CdnClassifier.classify("https://cn-hbwh-ct-01-01.bilivideo.com/upgcxcode/1.m4s", cfg)
        )
    }

    @Test
    fun `classifies mcdn non-standard ports ov208 and android mirror14b correctly`() {
        val cfg = ShieldConfig()
        assertEquals(
            HostKind.MCDN,
            CdnClassifier.classify("https://xy1x2x3x4xy.mcdn.bilivideo.cn:8082/v1/resource/1.m4s", cfg)
        )
        assertEquals(
            HostKind.PCDN,
            CdnClassifier.classify("https://node.edge.mountaintoys.cn:4483/upgcxcode/1.m4s", cfg)
        )
        assertEquals(
            HostKind.OVERSEAS_BAD_LIVE,
            CdnClassifier.classify("https://d1--ov-gotcha208.bilivideo.com/live-bvc/1.flv", cfg)
        )
        assertEquals(
            HostKind.OFFICIAL_UPOS,
            CdnClassifier.classify("https://upos-sz-mirror14b.bilivideo.com/upgcxcode/1.m4s", cfg)
        )
    }
}
