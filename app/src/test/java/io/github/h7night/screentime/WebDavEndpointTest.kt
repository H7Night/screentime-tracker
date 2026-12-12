package io.github.h7night.screentime

import io.github.h7night.screentime.data.webDavBase
import io.github.h7night.screentime.data.normalizeInterval
import io.github.h7night.screentime.data.webDavTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WebDavEndpointTest {
    @Test fun usesStandardHttpsPortByDefault() {
        val target = webDavTarget("https://192.168.50.29/screenTime")
        assertEquals("192.168.50.29", target.host)
        assertEquals(443, target.port)
    }

    @Test fun keepsExplicitPort() {
        assertEquals(5443, webDavTarget("https://nas.local:5443/screenTime").port)
    }

    @Test fun normalizesTrailingSlashAndWhitespace() {
        assertEquals("https://192.168.50.29:5443/screenTime", webDavBase("  https://192.168.50.29:5443/screenTime/  "))
    }

    @Test fun rejectsInsecureOrDirtyUrls() {
        listOf("", "http://nas", "https://user:pass@nas", "https://nas?token=1", "https://nas#fragment", "https://").forEach { bad ->
            assertThrows(bad, IllegalArgumentException::class.java) { webDavTarget(bad) }
        }
    }

    @Test fun snapsIntervalsToOfferedValues() {
        assertEquals(15, normalizeInterval(0))
        assertEquals(15, normalizeInterval(10))
        assertEquals(30, normalizeInterval(31))
        assertEquals(60, normalizeInterval(50))
        assertEquals(120, normalizeInterval(600))
    }
}
