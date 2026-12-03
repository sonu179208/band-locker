package com.bandlocker.band

import com.bandlocker.model.CellularBand
import com.bandlocker.model.DuplexMode
import com.bandlocker.model.RatType
import java.math.BigInteger
import java.util.Locale

object BandCatalog {

    val lteBands: List<CellularBand> = listOf(
        CellularBand(RatType.LTE_4G, 1, DuplexMode.FDD, "2100 MHz", 2110.0, 2170.0, 0, 599, "Global / EU / India / Asia"),
        CellularBand(RatType.LTE_4G, 2, DuplexMode.FDD, "1900 MHz", 1930.0, 1990.0, 600, 1199, "Americas"),
        CellularBand(RatType.LTE_4G, 3, DuplexMode.FDD, "1800 MHz", 1805.0, 1880.0, 1200, 1949, "Global / EU / India / Asia"),
        CellularBand(RatType.LTE_4G, 4, DuplexMode.FDD, "1700/2100 AWS", 2110.0, 2155.0, 1950, 2399, "Americas"),
        CellularBand(RatType.LTE_4G, 5, DuplexMode.FDD, "850 MHz", 869.0, 894.0, 2400, 2649, "Americas / India / Asia"),
        CellularBand(RatType.LTE_4G, 7, DuplexMode.FDD, "2600 MHz", 2620.0, 2690.0, 2750, 3449, "EU / Americas / Asia"),
        CellularBand(RatType.LTE_4G, 8, DuplexMode.FDD, "900 MHz", 925.0, 960.0, 3450, 3799, "EU / India / Asia"),
        CellularBand(RatType.LTE_4G, 12, DuplexMode.FDD, "700 MHz (a/b/c)", 729.0, 746.0, 5010, 5179, "North America"),
        CellularBand(RatType.LTE_4G, 13, DuplexMode.FDD, "700 MHz (c)", 746.0, 756.0, 5180, 5279, "North America"),
        CellularBand(RatType.LTE_4G, 14, DuplexMode.FDD, "700 MHz PS", 758.0, 768.0, 5280, 5379, "North America"),
        CellularBand(RatType.LTE_4G, 17, DuplexMode.FDD, "700 MHz (b/c)", 734.0, 746.0, 5730, 5849, "North America"),
        CellularBand(RatType.LTE_4G, 18, DuplexMode.FDD, "800 MHz Lower", 860.0, 875.0, 5850, 5999, "Japan"),
        CellularBand(RatType.LTE_4G, 19, DuplexMode.FDD, "800 MHz Upper", 875.0, 890.0, 6000, 6149, "Japan"),
        CellularBand(RatType.LTE_4G, 20, DuplexMode.FDD, "800 MHz DD", 791.0, 821.0, 6150, 6449, "Europe / Africa"),
        CellularBand(RatType.LTE_4G, 25, DuplexMode.FDD, "1900+ MHz", 1930.0, 1995.0, 8040, 8689, "North America"),
        CellularBand(RatType.LTE_4G, 26, DuplexMode.FDD, "850+ MHz", 859.0, 894.0, 8690, 9039, "Americas / Japan"),
        CellularBand(RatType.LTE_4G, 28, DuplexMode.FDD, "700 MHz APT", 758.0, 803.0, 9210, 9659, "EU / Asia / India / LATAM"),
        CellularBand(RatType.LTE_4G, 30, DuplexMode.FDD, "2300 MHz WCS", 2350.0, 2360.0, 9770, 9869, "North America"),
        CellularBand(RatType.LTE_4G, 32, DuplexMode.SDL, "1500 MHz L-Band", 1452.0, 1496.0, 9920, 10359, "Europe"),
        CellularBand(RatType.LTE_4G, 34, DuplexMode.TDD, "2000 MHz TDD", 2010.0, 2025.0, 36200, 36349, "China / Asia"),
        CellularBand(RatType.LTE_4G, 38, DuplexMode.TDD, "2600 MHz TDD", 2570.0, 2620.0, 37750, 38249, "EU / Asia"),
        CellularBand(RatType.LTE_4G, 39, DuplexMode.TDD, "1900 MHz TDD", 1880.0, 1920.0, 38250, 38649, "China"),
        CellularBand(RatType.LTE_4G, 40, DuplexMode.TDD, "2300 MHz TDD", 2300.0, 2400.0, 38650, 39649, "India / Asia / EU"),
        CellularBand(RatType.LTE_4G, 41, DuplexMode.TDD, "2500 MHz TDD", 2496.0, 2690.0, 39650, 41589, "India / US / China"),
        CellularBand(RatType.LTE_4G, 42, DuplexMode.TDD, "3500 MHz TDD", 3400.0, 3600.0, 41590, 43589, "EU / Japan"),
        CellularBand(RatType.LTE_4G, 43, DuplexMode.TDD, "3700 MHz TDD", 3600.0, 3800.0, 43590, 45589, "EU / Global"),
        CellularBand(RatType.LTE_4G, 46, DuplexMode.TDD, "5200 MHz LAA", 5150.0, 5925.0, 46790, 54539, "Global Unlicensed"),
        CellularBand(RatType.LTE_4G, 48, DuplexMode.TDD, "3600 MHz CBRS", 3550.0, 3700.0, 55240, 56739, "North America"),
        CellularBand(RatType.LTE_4G, 66, DuplexMode.FDD, "1700/2100 AWS-3", 2110.0, 2200.0, 66436, 67335, "Americas"),
        CellularBand(RatType.LTE_4G, 71, DuplexMode.FDD, "600 MHz", 617.0, 652.0, 68586, 68935, "North America")
    )

    val nrBands: List<CellularBand> = listOf(
        CellularBand(RatType.NR_5G, 1, DuplexMode.FDD, "2100 MHz", 2110.0, 2170.0, regions = "EU / Asia / India"),
        CellularBand(RatType.NR_5G, 2, DuplexMode.FDD, "1900 MHz", 1930.0, 1990.0, regions = "Americas"),
        CellularBand(RatType.NR_5G, 3, DuplexMode.FDD, "1800 MHz", 1805.0, 1880.0, regions = "EU / Asia / India"),
        CellularBand(RatType.NR_5G, 5, DuplexMode.FDD, "850 MHz", 869.0, 894.0, regions = "Americas / India / Korea"),
        CellularBand(RatType.NR_5G, 7, DuplexMode.FDD, "2600 MHz", 2620.0, 2690.0, regions = "EU / Americas"),
        CellularBand(RatType.NR_5G, 8, DuplexMode.FDD, "900 MHz", 925.0, 960.0, regions = "EU / Asia"),
        CellularBand(RatType.NR_5G, 12, DuplexMode.FDD, "700 MHz", 729.0, 746.0, regions = "North America"),
        CellularBand(RatType.NR_5G, 20, DuplexMode.FDD, "800 MHz", 791.0, 821.0, regions = "Europe"),
        CellularBand(RatType.NR_5G, 25, DuplexMode.FDD, "1900+ MHz", 1930.0, 1995.0, regions = "North America"),
        CellularBand(RatType.NR_5G, 28, DuplexMode.FDD, "700 MHz APT", 758.0, 803.0, regions = "India / EU / Asia / LATAM"),
        CellularBand(RatType.NR_5G, 38, DuplexMode.TDD, "2600 MHz TDD", 2570.0, 2620.0, regions = "EU / Asia"),
        CellularBand(RatType.NR_5G, 40, DuplexMode.TDD, "2300 MHz TDD", 2300.0, 2400.0, regions = "India / Asia"),
        CellularBand(RatType.NR_5G, 41, DuplexMode.TDD, "2500 MHz TDD", 2496.0, 2690.0, regions = "US / China / Global"),
        CellularBand(RatType.NR_5G, 48, DuplexMode.TDD, "3600 MHz CBRS", 3550.0, 3700.0, regions = "North America"),
        CellularBand(RatType.NR_5G, 66, DuplexMode.FDD, "AWS 2100 MHz", 2110.0, 2200.0, regions = "Americas"),
        CellularBand(RatType.NR_5G, 71, DuplexMode.FDD, "600 MHz", 617.0, 652.0, regions = "North America"),
        CellularBand(RatType.NR_5G, 77, DuplexMode.TDD, "3700 MHz C-Band", 3300.0, 4200.0, regions = "US / Japan / EU"),
        CellularBand(RatType.NR_5G, 78, DuplexMode.TDD, "3500 MHz C-Band", 3300.0, 3800.0, regions = "Global / India / EU"),
        CellularBand(RatType.NR_5G, 79, DuplexMode.TDD, "4700 MHz", 4400.0, 5000.0, regions = "China / Japan"),
        CellularBand(RatType.NR_5G, 257, DuplexMode.MMWAVE, "28 GHz mmWave", 26500.0, 29500.0, regions = "US / Korea / Japan"),
        CellularBand(RatType.NR_5G, 258, DuplexMode.MMWAVE, "26 GHz mmWave", 24250.0, 27500.0, regions = "EU / India / Global"),
        CellularBand(RatType.NR_5G, 260, DuplexMode.MMWAVE, "39 GHz mmWave", 37000.0, 40000.0, regions = "North America"),
        CellularBand(RatType.NR_5G, 261, DuplexMode.MMWAVE, "28 GHz US", 27500.0, 28350.0, regions = "North America")
    )

    val allBands: List<CellularBand> = lteBands + nrBands

    fun findLteBandByEarfcn(earfcn: Int): Pair<CellularBand?, Double?> {
        if (earfcn < 0) return null to null
        val band = lteBands.firstOrNull { earfcn in it.earfcnOffset..it.earfcnMax } ?: return null to null
        val freqMhz = band.dlLowMhz + 0.1 * (earfcn - band.earfcnOffset)
        return band to freqMhz
    }

    fun calculateNrFrequencyMhz(nrarfcn: Int): Double? {
        if (nrarfcn < 0 || nrarfcn > 3279165) return null
        return when {
            nrarfcn <= 599999 -> 0.005 * nrarfcn
            nrarfcn <= 2016666 -> 3000.0 + 0.015 * (nrarfcn - 600000)
            else -> 24250.08 + 0.060 * (nrarfcn - 2016667)
        }
    }

    fun findNrBandCandidatesByArfcn(nrarfcn: Int): Pair<List<CellularBand>, Double?> {
        val freqMhz = calculateNrFrequencyMhz(nrarfcn) ?: return emptyList<CellularBand>() to null
        val matches = nrBands.filter { freqMhz >= it.dlLowMhz && freqMhz <= it.dlHighMhz }
        return matches to freqMhz
    }

    fun findBandByKey(key: String): CellularBand? = allBands.firstOrNull { it.key == key }

    data class BitmaskReport(
        val selectedLteBands: List<Int>,
        val selectedNrBands: List<Int>,
        val qualcommNv6828Hex: String,
        val qualcommNv6828LittleEndianBytes: String,
        val qualcommExtNvHex: String,
        val mtkLteLow32: Long,
        val mtkLteHigh32: Long,
        val mtkEpbsCommand: String,
        val mtkEpbsExtendedHex: String,
        val mtkEpbsehCommand: String
    )

    /**
     * Computes exact modem bitmasks for Qualcomm NV 6828 (LTE BC Config) and
     * MediaTek AT+EPBSE / AT+EPBSEH from selected band numbers.
     *
     * Note: LTE band N corresponds to bit index (N - 1) (0-based).
     */
    fun computeBitmasks(selectedKeys: Set<String>): BitmaskReport {
        val lteNumbers = selectedKeys
            .filter { it.startsWith("LTE:") }
            .mapNotNull { it.removePrefix("LTE:").toIntOrNull() }
            .filter { it in 1..256 }
            .distinct()
            .sorted()

        val nrNumbers = selectedKeys
            .filter { it.startsWith("NR:") }
            .mapNotNull { it.removePrefix("NR:").toIntOrNull() }
            .filter { it in 1..512 }
            .distinct()
            .sorted()

        var nv6828Low64 = BigInteger.ZERO
        var nvExtUpper = BigInteger.ZERO
        var mtkLow32 = 0L
        var mtkHigh32 = 0L
        var mtkExtHexBig = BigInteger.ZERO

        for (band in lteNumbers) {
            val bitIndex = band - 1
            mtkExtHexBig = mtkExtHexBig.setBit(bitIndex)
            if (bitIndex < 64) {
                nv6828Low64 = nv6828Low64.setBit(bitIndex)
            } else {
                nvExtUpper = nvExtUpper.setBit(bitIndex - 64)
            }
            if (bitIndex in 0..31) {
                mtkLow32 = mtkLow32 or (1L shl bitIndex)
            } else if (bitIndex in 32..63) {
                mtkHigh32 = mtkHigh32 or (1L shl (bitIndex - 32))
            }
        }

        val nvHex = "0x" + nv6828Low64.toString(16).uppercase(Locale.US).padStart(16, '0')
        val nvBytesLe = (0 until 8).joinToString(" ") { byteIdx ->
            val byteVal = nv6828Low64.shiftRight(byteIdx * 8).and(BigInteger.valueOf(0xFF)).toInt()
            String.format(Locale.US, "%02X", byteVal)
        }
        val extHex = "0x" + nvExtUpper.toString(16).uppercase(Locale.US).padStart(16, '0')

        // Keep GSM (255) & UMTS (65535) masks intact by default or explicit; AT+EPBSE=<gsm>,<umts>,<lte_lo>,<lte_hi>
        val epbseCmd = "AT+EPBSE=255,65535,$mtkLow32,$mtkHigh32"
        val mtkHexStr = mtkExtHexBig.toString(16).uppercase(Locale.US).padStart(64, '0')
        val epbsehCmd = "AT+EPBSEH=\"FF\",\"FFFF\",\"$mtkHexStr\""

        return BitmaskReport(
            selectedLteBands = lteNumbers,
            selectedNrBands = nrNumbers,
            qualcommNv6828Hex = nvHex,
            qualcommNv6828LittleEndianBytes = nvBytesLe,
            qualcommExtNvHex = extHex,
            mtkLteLow32 = mtkLow32,
            mtkLteHigh32 = mtkHigh32,
            mtkEpbsCommand = epbseCmd,
            mtkEpbsExtendedHex = mtkHexStr,
            mtkEpbsehCommand = epbsehCmd
        )
    }

    val presets: Map<String, Set<String>> = mapOf(
        "India 4G (Jio/Airtel/Vi)" to setOf("LTE:1", "LTE:3", "LTE:5", "LTE:8", "LTE:28", "LTE:40", "LTE:41"),
        "India 5G (n28/n78)" to setOf("NR:28", "NR:78"),
        "North America 4G+5G" to setOf("LTE:2", "LTE:4", "LTE:5", "LTE:12", "LTE:13", "LTE:66", "LTE:71", "NR:41", "NR:66", "NR:71", "NR:77"),
        "Europe 4G+5G" to setOf("LTE:1", "LTE:3", "LTE:7", "LTE:8", "LTE:20", "LTE:28", "LTE:38", "NR:28", "NR:78"),
        "All Listed Bands" to allBands.map { it.key }.toSet()
    )
}
