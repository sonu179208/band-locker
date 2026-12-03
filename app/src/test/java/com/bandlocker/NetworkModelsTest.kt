package com.bandlocker

import com.bandlocker.engine.ShizukuBridge
import com.bandlocker.model.NetworkModePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkModelsTest {

    @Test
    fun `network mode binary bitmasks are valid 20-bit binary strings`() {
        for (preset in NetworkModePreset.entries) {
            val mask = preset.binaryBitmask
            assertEquals(20, mask.length)
            assertTrue(mask.matches(Regex("^[01]{20}$")))
        }
        assertEquals("11111111111111111111", NetworkModePreset.AUTO_ALL.binaryBitmask)
        assertEquals("10000000000000000000", NetworkModePreset.NR_ONLY.binaryBitmask)
        assertEquals("01000001000000000000", NetworkModePreset.LTE_ONLY.binaryBitmask)
        assertEquals("11000001000000000000", NetworkModePreset.NR_LTE.binaryBitmask)
    }

    @Test
    fun `shizuku exec parser preserves multiline stdout and exit code`() {
        val raw = "EXIT:0\nSTDOUT:line1\nline2\nSTDERR:warn"
        val parsed = ShizukuBridge.parseExecResult(raw)
        assertEquals(0, parsed.exitCode)
        assertEquals("line1\nline2", parsed.stdout)
        assertEquals("warn", parsed.stderr)
    }
}
