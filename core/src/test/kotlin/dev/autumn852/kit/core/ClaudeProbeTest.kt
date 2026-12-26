package dev.autumn852.kit.core

import dev.autumn852.kit.core.probe.ClaudeProbe
import org.junit.Assert.assertNull
import org.junit.Test

class ClaudeProbeTest {
    @Test fun bothCallsWorkAgainstAFakeServer() {
        assertNull(ClaudeProbe.run())
    }
}
