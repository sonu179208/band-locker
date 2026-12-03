package com.bandlocker.band

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BandCatalogTest {

    @Test
    fun `earfcn lookup returns exact LTE band and frequency`() {
        val (b1, f1) = BandCatalog.findLteBandByEarfcn(300)
        assertEquals(1, b1?.bandNumber)
        assertEquals(2140.0, f1!!, 0.01)

        val (b3, f3) = BandCatalog.findLteBandByEarfcn(1300)
        assertEquals(3, b3?.bandNumber)
        assertEquals(1815.0, f3!!, 0.01)

        val (b40, f40) = BandCatalog.findLteBandByEarfcn(39150)
        assertEquals(40, b40?.bandNumber)
        assertEquals(2350.0, f40!!, 0.01)

        val (b66, f66) = BandCatalog.findLteBandByEarfcn(66636)
        assertEquals(66, b66?.bandNumber)
        assertEquals(2130.0, f66!!, 0.01)

        val (unknown, fUnknown) = BandCatalog.findLteBandByEarfcn(-1)
        assertNull(unknown)
        assertNull(fUnknown)
    }

    @Test
    fun `nrarfcn lookup returns accurate frequency and candidate bands`() {
        val (bandsMid, freqMid) = BandCatalog.findNrBandCandidatesByArfcn(633334)
        assertNotNull(freqMid)
        assertEquals(3500.01, freqMid!!, 0.05)
        assertTrue(bandsMid.any { it.bandNumber == 78 })
        assertTrue(bandsMid.any { it.bandNumber == 77 })

        val (bandsLow, freqLow) = BandCatalog.findNrBandCandidatesByArfcn(154600)
        assertEquals(773.0, freqLow!!, 0.01)
        assertTrue(bandsLow.any { it.bandNumber == 28 })
    }

    @Test
    fun `bitmask computation produces exact Qualcomm NV6828 and MTK EPBSE masks`() {
        // B1 (bit 0 = 1), B3 (bit 2 = 4), B40 (bit 39 -> high32 bit 7 = 128)
        // Low64 = 1 + 4 + 2^39 = 0x0000008000000005
        val report = BandCatalog.computeBitmasks(setOf("LTE:1", "LTE:3", "LTE:40", "NR:78"))

        assertEquals(listOf(1, 3, 40), report.selectedLteBands)
        assertEquals(listOf(78), report.selectedNrBands)
        assertEquals("0x0000008000000005", report.qualcommNv6828Hex)
        assertEquals("05 00 00 00 80 00 00 00", report.qualcommNv6828LittleEndianBytes)
        assertEquals(5L, report.mtkLteLow32)
        assertEquals(128L, report.mtkLteHigh32)
        assertEquals("AT+EPBSE=255,65535,5,128", report.mtkEpbsCommand)
    }

    @Test
    fun `extended LTE bands above 64 populate extended nv mask`() {
        val report = BandCatalog.computeBitmasks(setOf("LTE:66", "LTE:71"))
        // B66 -> bit 65 -> ext bit 1 (0x2); B71 -> bit 70 -> ext bit 6 (0x40) => 0x42
        assertEquals("0x0000000000000000", report.qualcommNv6828Hex)
        assertEquals("0x0000000000000042", report.qualcommExtNvHex)
    }
}
