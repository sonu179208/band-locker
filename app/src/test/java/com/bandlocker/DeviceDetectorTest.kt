package com.bandlocker

import com.bandlocker.engine.DeviceDetector
import com.bandlocker.model.ChipsetFamily
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceDetectorTest {

    @Test
    fun `chipset classification identifies major modem vendors`() {
        assertEquals(
            ChipsetFamily.QUALCOMM,
            DeviceDetector.classifyChipset("qcom", "kalama", "MPSS.DE.3.0", "Xiaomi")
        )
        assertEquals(
            ChipsetFamily.MEDIATEK,
            DeviceDetector.classifyChipset("mt6895", "mt6895", "MOLY.NR16", "Nothing")
        )
        assertEquals(
            ChipsetFamily.EXYNOS_SHANNON,
            DeviceDetector.classifyChipset("zuma", "zuma", "g5300q", "Google")
        )
        assertEquals(
            ChipsetFamily.UNISOC,
            DeviceDetector.classifyChipset("ums9230", "ums9230", "FM_BASE", "Realme")
        )
    }
}
