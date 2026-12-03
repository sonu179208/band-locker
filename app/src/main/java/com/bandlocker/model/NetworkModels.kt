package com.bandlocker.model

enum class RatType(val shortLabel: String, val displayName: String) {
    NR_5G("5G NR", "5G NR"),
    LTE_4G("4G LTE", "4G LTE"),
    WCDMA_3G("3G WCDMA", "3G WCDMA / UMTS"),
    GSM_2G("2G GSM", "2G GSM / EDGE"),
    UNKNOWN("Unknown", "Unknown")
}

enum class DuplexMode(val label: String) {
    FDD("FDD"),
    TDD("TDD"),
    SDL("SDL"),
    MMWAVE("mmWave TDD")
}

enum class NetworkModePreset(
    val id: String,
    val label: String,
    val summary: String,
    val rilPreferredMode: Int,
    val allowedNetworkTypeBitmask: Long
) {
    AUTO_ALL(
        id = "auto_all",
        label = "Auto (5G/4G/3G/2G)",
        summary = "Default carrier automatic selection",
        rilPreferredMode = 33, // NETWORK_MODE_NR_LTE_GSM_WCDMA
        allowedNetworkTypeBitmask = 0xFFFFFL
    ),
    NR_ONLY(
        id = "nr_only",
        label = "5G Only (NR)",
        summary = "Force 5G Standalone (SA) NR only",
        rilPreferredMode = 23, // NETWORK_MODE_NR_ONLY
        allowedNetworkTypeBitmask = 1L shl 19 // NETWORK_TYPE_BITMASK_NR (bit 19)
    ),
    LTE_ONLY(
        id = "lte_only",
        label = "4G Only (LTE)",
        summary = "Force 4G LTE only (no 3G/2G fallback)",
        rilPreferredMode = 11, // NETWORK_MODE_LTE_ONLY
        allowedNetworkTypeBitmask = (1L shl 12) or (1L shl 18) // LTE | LTE_CA
    ),
    NR_LTE(
        id = "nr_lte",
        label = "5G + 4G (NR/LTE)",
        summary = "Allow 5G NSA/SA and 4G LTE only",
        rilPreferredMode = 26, // NETWORK_MODE_NR_LTE
        allowedNetworkTypeBitmask = (1L shl 19) or (1L shl 12) or (1L shl 18)
    ),
    LTE_WCDMA(
        id = "lte_wcdma",
        label = "4G + 3G (LTE/WCDMA)",
        summary = "4G LTE with 3G fallback for calls",
        rilPreferredMode = 12, // NETWORK_MODE_LTE_WCDMA
        allowedNetworkTypeBitmask = (1L shl 12) or (1L shl 18) or (1L shl 2) or (1L shl 7) or (1L shl 8) or (1L shl 9) or (1L shl 14)
    ),
    WCDMA_ONLY(
        id = "wcdma_only",
        label = "3G Only (WCDMA)",
        summary = "Force 3G UMTS/HSPA+ only",
        rilPreferredMode = 2, // NETWORK_MODE_WCDMA_ONLY
        allowedNetworkTypeBitmask = (1L shl 2) or (1L shl 7) or (1L shl 8) or (1L shl 9) or (1L shl 14)
    ),
    GSM_ONLY(
        id = "gsm_only",
        label = "2G Only (GSM)",
        summary = "Force 2G GSM/EDGE only",
        rilPreferredMode = 1, // NETWORK_MODE_GSM_ONLY
        allowedNetworkTypeBitmask = (1L shl 0) or (1L shl 1) or (1L shl 15)
    );

    val binaryBitmask: String
        get() = allowedNetworkTypeBitmask.toString(2).padStart(20, '0')

    companion object {
        fun fromId(id: String?): NetworkModePreset =
            entries.firstOrNull { it.id == id } ?: AUTO_ALL
    }
}

data class CellularBand(
    val rat: RatType,
    val bandNumber: Int,
    val duplex: DuplexMode,
    val freqSummaryMhz: String,
    val dlLowMhz: Double,
    val dlHighMhz: Double,
    val earfcnOffset: Int = -1,
    val earfcnMax: Int = -1,
    val regions: String = "Global"
) {
    val key: String get() = when (rat) {
        RatType.NR_5G -> "NR:$bandNumber"
        RatType.LTE_4G -> "LTE:$bandNumber"
        RatType.WCDMA_3G -> "WCDMA:$bandNumber"
        RatType.GSM_2G -> "GSM:$bandNumber"
        RatType.UNKNOWN -> "UNK:$bandNumber"
    }

    val codeLabel: String get() = when (rat) {
        RatType.NR_5G -> "n$bandNumber"
        RatType.LTE_4G -> "B$bandNumber"
        RatType.WCDMA_3G -> "B$bandNumber"
        RatType.GSM_2G -> "GSM $bandNumber"
        RatType.UNKNOWN -> "Band $bandNumber"
    }
}

data class NeighborCellInfo(
    val rat: RatType,
    val bandLabel: String,
    val arfcn: Int,
    val pciOrPsc: Int,
    val rsrpOrDbm: Int
)

data class SimSlotInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val mccMnc: String
)

data class LiveCellSnapshot(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String,
    val mccMnc: String,
    val dataNetworkTypeName: String,
    val rat: RatType,
    val bandKey: String?,
    val bandLabel: String,
    val arfcn: Int?,
    val frequencyMhz: Double?,
    val bandwidthKhz: Int?,
    val pci: Int?,
    val cellIdentity: Long?,
    val tacOrLac: Int?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Int?,
    val cqi: Int?,
    val signalQualityLabel: String,
    val neighborCells: List<NeighborCellInfo>,
    val timestampMs: Long,
    val statusNote: String? = null
)

enum class ChipsetFamily(val displayName: String) {
    QUALCOMM("Qualcomm Snapdragon"),
    MEDIATEK("MediaTek Dimensity / Helio"),
    EXYNOS_SHANNON("Samsung Exynos / Google Tensor"),
    UNISOC("Unisoc / Spreadtrum"),
    UNKNOWN("Generic / Unknown SoC")
}

data class DeviceCapabilities(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val hardware: String,
    val boardPlatform: String,
    val basebandVersion: String,
    val chipsetFamily: ChipsetFamily,
    val isOplusColorOs: Boolean,
    val hasRoot: Boolean,
    val rootIdentity: String,
    val shizukuStatus: String,
    val hasShizukuReady: Boolean,
    val detectedAtNodes: List<String>,
    val hasRadioInfoActivity: Boolean,
    val hasSamsungServiceMode: Boolean,
    val hasMtkEngineerMode: Boolean,
    val hasOplusEngineerMode: Boolean
) {
    val hasPrivilegedShell: Boolean
        get() = hasRoot || hasShizukuReady
}

data class LockActionResult(
    val success: Boolean,
    val methodUsed: String,
    val message: String,
    val commandLog: String = ""
)
