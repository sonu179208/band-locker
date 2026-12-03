package com.bandlocker.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.bandlocker.band.BandCatalog
import com.bandlocker.model.LiveCellSnapshot
import com.bandlocker.model.NeighborCellInfo
import com.bandlocker.model.RatType
import com.bandlocker.model.SimSlotInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class TelephonyMonitor(private val context: Context) {

    fun hasRequiredPermissions(): Boolean {
        val phoneGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val locationGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return phoneGranted && locationGranted
    }

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimSlotInfo> {
        val subMgr = context.getSystemService(SubscriptionManager::class.java)
            ?: return emptyList()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val list = try {
            subMgr.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        return list.map { info ->
            val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.mccString.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                info.mcc.toString()
            }
            val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.mncString.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                info.mnc.toString()
            }
            SimSlotInfo(
                subscriptionId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                displayName = info.displayName?.toString()?.ifBlank { "SIM ${info.simSlotIndex + 1}" }
                    ?: "SIM ${info.simSlotIndex + 1}",
                carrierName = info.carrierName?.toString().orEmpty(),
                mccMnc = "$mcc-$mnc".trim('-')
            )
        }.sortedBy { it.slotIndex }
    }

    @SuppressLint("MissingPermission")
    fun readLiveSnapshot(preferredSubId: Int = -1): LiveCellSnapshot {
        val baseTm = context.getSystemService(TelephonyManager::class.java)
            ?: return emptySnapshot(preferredSubId, "TelephonyManager unavailable")

        val sims = getActiveSims()
        val chosenSim = sims.firstOrNull { it.subscriptionId == preferredSubId } ?: sims.firstOrNull()
        val subId = chosenSim?.subscriptionId ?: SubscriptionManager.getDefaultDataSubscriptionId()
        val tm = if (subId > 0) baseTm.createForSubscriptionId(subId) else baseTm

        val carrier = chosenSim?.carrierName?.ifBlank { null }
            ?: tm.networkOperatorName.orEmpty().ifBlank { "No Carrier" }
        val mccMnc = chosenSim?.mccMnc?.ifBlank { null }
            ?: tm.networkOperator.orEmpty()

        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val networkTypeName = if (hasPhone) {
            networkTypeLabel(try { tm.dataNetworkType } catch (_: SecurityException) { TelephonyManager.NETWORK_TYPE_UNKNOWN })
        } else {
            "Permission Needed"
        }

        if (!hasLocation || !hasPhone) {
            return LiveCellSnapshot(
                subscriptionId = subId,
                slotIndex = chosenSim?.slotIndex ?: 0,
                carrierName = carrier,
                mccMnc = mccMnc,
                dataNetworkTypeName = networkTypeName,
                rat = RatType.UNKNOWN,
                bandKey = null,
                bandLabel = "Grant Permissions",
                arfcn = null,
                frequencyMhz = null,
                bandwidthKhz = null,
                pci = null,
                cellIdentity = null,
                tacOrLac = null,
                rsrpDbm = null,
                rsrqDb = null,
                sinrDb = null,
                cqi = null,
                signalQualityLabel = "Permissions required",
                neighborCells = emptyList(),
                timestampMs = System.currentTimeMillis(),
                statusNote = "Grant Phone & Location permissions to read live RF band & signal metrics."
            )
        }

        val cells = fetchCells(tm)
        val registered = cells.filter { it.isRegistered }
        val serving = selectPrimaryServingCell(registered, cells)
        val neighbors = cells.filter { it != serving }.mapNotNull { toNeighborInfo(it) }.take(10)

        return if (serving != null) {
            buildSnapshotFromCell(
                cell = serving,
                subId = subId,
                slotIndex = chosenSim?.slotIndex ?: 0,
                carrier = carrier,
                mccMnc = mccMnc,
                networkTypeName = networkTypeName,
                neighbors = neighbors
            )
        } else {
            LiveCellSnapshot(
                subscriptionId = subId,
                slotIndex = chosenSim?.slotIndex ?: 0,
                carrierName = carrier,
                mccMnc = mccMnc,
                dataNetworkTypeName = networkTypeName,
                rat = RatType.UNKNOWN,
                bandKey = null,
                bandLabel = "No Registered Cell",
                arfcn = null,
                frequencyMhz = null,
                bandwidthKhz = null,
                pci = null,
                cellIdentity = null,
                tacOrLac = null,
                rsrpDbm = null,
                rsrqDb = null,
                sinrDb = null,
                cqi = null,
                signalQualityLabel = "No signal / Airplane mode",
                neighborCells = emptyList(),
                timestampMs = System.currentTimeMillis(),
                statusNote = "No active cell returned by modem. Ensure mobile radio and Location toggle are ON."
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchCells(tm: TelephonyManager): List<CellInfo> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val ref = AtomicReference<List<CellInfo>?>(null)
            val latch = CountDownLatch(1)
            try {
                tm.requestCellInfoUpdate(
                    { runnable -> runnable.run() },
                    object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            ref.set(cellInfo)
                            latch.countDown()
                        }

                        override fun onError(errorCode: Int, detail: Throwable?) {
                            latch.countDown()
                        }
                    }
                )
                latch.await(1200, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                // Fall back to cached allCellInfo
            }
            ref.get()?.let { if (it.isNotEmpty()) return it }
        }
        return try {
            tm.allCellInfo.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun selectPrimaryServingCell(registered: List<CellInfo>, all: List<CellInfo>): CellInfo? {
        if (registered.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                registered.firstOrNull { it is CellInfoNr }?.let { return it }
            }
            registered.firstOrNull { it is CellInfoLte }?.let { return it }
            return registered.first()
        }
        return all.firstOrNull()
    }

    private fun buildSnapshotFromCell(
        cell: CellInfo,
        subId: Int,
        slotIndex: Int,
        carrier: String,
        mccMnc: String,
        networkTypeName: String,
        neighbors: List<NeighborCellInfo>
    ): LiveCellSnapshot {
        val now = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
            return buildNrSnapshot(cell, subId, slotIndex, carrier, mccMnc, networkTypeName, neighbors, now)
        }
        return when (cell) {
            is CellInfoLte -> buildLteSnapshot(cell, subId, slotIndex, carrier, mccMnc, networkTypeName, neighbors, now)
            is CellInfoWcdma -> {
                val id = cell.cellIdentity
                val sig = cell.cellSignalStrength
                val uarfcn = validInt(id.uarfcn)
                val dbm = validInt(sig.dbm)
                LiveCellSnapshot(
                    subscriptionId = subId,
                    slotIndex = slotIndex,
                    carrierName = carrier,
                    mccMnc = mccMnc,
                    dataNetworkTypeName = networkTypeName,
                    rat = RatType.WCDMA_3G,
                    bandKey = null,
                    bandLabel = "3G WCDMA",
                    arfcn = uarfcn,
                    frequencyMhz = null,
                    bandwidthKhz = null,
                    pci = validInt(id.psc),
                    cellIdentity = validInt(id.cid)?.toLong(),
                    tacOrLac = validInt(id.lac),
                    rsrpDbm = dbm,
                    rsrqDb = null,
                    sinrDb = null,
                    cqi = null,
                    signalQualityLabel = classifySignalDbm(dbm),
                    neighborCells = neighbors,
                    timestampMs = now
                )
            }
            is CellInfoGsm -> {
                val id = cell.cellIdentity
                val sig = cell.cellSignalStrength
                val dbm = validInt(sig.dbm)
                LiveCellSnapshot(
                    subscriptionId = subId,
                    slotIndex = slotIndex,
                    carrierName = carrier,
                    mccMnc = mccMnc,
                    dataNetworkTypeName = networkTypeName,
                    rat = RatType.GSM_2G,
                    bandKey = null,
                    bandLabel = "2G GSM",
                    arfcn = validInt(id.arfcn),
                    frequencyMhz = null,
                    bandwidthKhz = null,
                    pci = validInt(id.bsic),
                    cellIdentity = validInt(id.cid)?.toLong(),
                    tacOrLac = validInt(id.lac),
                    rsrpDbm = dbm,
                    rsrqDb = null,
                    sinrDb = null,
                    cqi = null,
                    signalQualityLabel = classifySignalDbm(dbm),
                    neighborCells = neighbors,
                    timestampMs = now
                )
            }
            else -> emptySnapshot(subId, "Unsupported cell info type")
        }
    }

    private fun buildLteSnapshot(
        cell: CellInfoLte,
        subId: Int,
        slotIndex: Int,
        carrier: String,
        mccMnc: String,
        networkTypeName: String,
        neighbors: List<NeighborCellInfo>,
        now: Long
    ): LiveCellSnapshot {
        val id: CellIdentityLte = cell.cellIdentity
        val sig = cell.cellSignalStrength
        val earfcn = validInt(id.earfcn)
        val (calcBand, freqMhz) = if (earfcn != null) BandCatalog.findLteBandByEarfcn(earfcn) else (null to null)

        val apiBand = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            id.bands.firstOrNull { it > 0 }
        } else {
            null
        }
        val bandNum = apiBand ?: calcBand?.bandNumber
        val bandKey = bandNum?.let { "LTE:$it" }
        val bandLabel = if (bandNum != null) "LTE B$bandNum" else "4G LTE"

        val rsrp = validInt(sig.rsrp) ?: validInt(sig.dbm)
        val rsrq = validInt(sig.rsrq)
        val rssnr = validInt(sig.rssnr)
        val cqi = validInt(sig.cqi)
        val bw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) validInt(id.bandwidth) else null

        return LiveCellSnapshot(
            subscriptionId = subId,
            slotIndex = slotIndex,
            carrierName = carrier,
            mccMnc = mccMnc,
            dataNetworkTypeName = networkTypeName,
            rat = RatType.LTE_4G,
            bandKey = bandKey,
            bandLabel = bandLabel,
            arfcn = earfcn,
            frequencyMhz = freqMhz,
            bandwidthKhz = bw,
            pci = validInt(id.pci),
            cellIdentity = validInt(id.ci)?.toLong(),
            tacOrLac = validInt(id.tac),
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = rssnr,
            cqi = cqi,
            signalQualityLabel = classifySignalDbm(rsrp),
            neighborCells = neighbors,
            timestampMs = now
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildNrSnapshot(
        cell: CellInfoNr,
        subId: Int,
        slotIndex: Int,
        carrier: String,
        mccMnc: String,
        networkTypeName: String,
        neighbors: List<NeighborCellInfo>,
        now: Long
    ): LiveCellSnapshot {
        val id = cell.cellIdentity as? CellIdentityNr
        val sig = cell.cellSignalStrength as? CellSignalStrengthNr
        val nrarfcn = id?.let { validInt(it.nrarfcn) }
        val (candidates, freqMhz) = if (nrarfcn != null) {
            BandCatalog.findNrBandCandidatesByArfcn(nrarfcn)
        } else {
            emptyList<com.bandlocker.model.CellularBand>() to null
        }

        val apiBand = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && id != null) {
            id.bands.firstOrNull { it > 0 }
        } else {
            null
        }
        val bandNum = apiBand ?: candidates.firstOrNull()?.bandNumber
        val bandKey = bandNum?.let { "NR:$it" }
        val bandLabel = when {
            apiBand != null -> "5G n$apiBand"
            candidates.size == 1 -> "5G n${candidates.first().bandNumber}"
            candidates.size > 1 -> "5G n${candidates.joinToString("/n") { it.bandNumber.toString() }}"
            else -> "5G NR"
        }

        val rsrp = sig?.let { validInt(it.ssRsrp) ?: validInt(it.csiRsrp) ?: validInt(it.dbm) }
        val rsrq = sig?.let { validInt(it.ssRsrq) ?: validInt(it.csiRsrq) }
        val sinr = sig?.let { validInt(it.ssSinr) ?: validInt(it.csiSinr) }

        return LiveCellSnapshot(
            subscriptionId = subId,
            slotIndex = slotIndex,
            carrierName = carrier,
            mccMnc = mccMnc,
            dataNetworkTypeName = networkTypeName,
            rat = RatType.NR_5G,
            bandKey = bandKey,
            bandLabel = bandLabel,
            arfcn = nrarfcn,
            frequencyMhz = freqMhz,
            bandwidthKhz = null,
            pci = id?.let { validInt(it.pci) },
            cellIdentity = id?.nci?.takeIf { it != CellInfo.UNAVAILABLE_LONG && it >= 0L },
            tacOrLac = id?.let { validInt(it.tac) },
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr,
            cqi = null,
            signalQualityLabel = classifySignalDbm(rsrp),
            neighborCells = neighbors,
            timestampMs = now
        )
    }

    private fun toNeighborInfo(cell: CellInfo): NeighborCellInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
            val id = cell.cellIdentity as? CellIdentityNr ?: return null
            val sig = cell.cellSignalStrength as? CellSignalStrengthNr
            val arfcn = validInt(id.nrarfcn) ?: return null
            val pci = validInt(id.pci) ?: -1
            val dbm = sig?.let { validInt(it.ssRsrp) ?: validInt(it.dbm) } ?: -999
            val apiBand = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) id.bands.firstOrNull { it > 0 } else null
            val bandLabel = apiBand?.let { "n$it" }
                ?: BandCatalog.findNrBandCandidatesByArfcn(arfcn).first.firstOrNull()?.codeLabel
                ?: "NR"
            return NeighborCellInfo(RatType.NR_5G, bandLabel, arfcn, pci, dbm)
        }
        return when (cell) {
            is CellInfoLte -> {
                val arfcn = validInt(cell.cellIdentity.earfcn) ?: return null
                val pci = validInt(cell.cellIdentity.pci) ?: -1
                val dbm = validInt(cell.cellSignalStrength.rsrp) ?: validInt(cell.cellSignalStrength.dbm) ?: -999
                val apiBand = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cell.cellIdentity.bands.firstOrNull { it > 0 }
                } else null
                val bandLabel = apiBand?.let { "B$it" }
                    ?: BandCatalog.findLteBandByEarfcn(arfcn).first?.codeLabel
                    ?: "LTE"
                NeighborCellInfo(RatType.LTE_4G, bandLabel, arfcn, pci, dbm)
            }
            is CellInfoWcdma -> {
                val arfcn = validInt(cell.cellIdentity.uarfcn) ?: return null
                val psc = validInt(cell.cellIdentity.psc) ?: -1
                val dbm = validInt(cell.cellSignalStrength.dbm) ?: -999
                NeighborCellInfo(RatType.WCDMA_3G, "3G", arfcn, psc, dbm)
            }
            else -> null
        }
    }

    private fun validInt(v: Int): Int? =
        if (v == CellInfo.UNAVAILABLE || v == Int.MAX_VALUE || v == Int.MIN_VALUE) null else v

    private fun classifySignalDbm(dbm: Int?): String {
        if (dbm == null || dbm > -30 || dbm < -150) return "Unknown"
        return when {
            dbm >= -80 -> "Excellent"
            dbm >= -95 -> "Good"
            dbm >= -108 -> "Fair"
            else -> "Weak"
        }
    }

    private fun networkTypeLabel(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "NR (5G)"
        TelephonyManager.NETWORK_TYPE_LTE -> "LTE (4G)"
        TelephonyManager.NETWORK_TYPE_HSPAP -> "HSPA+ (3G)"
        TelephonyManager.NETWORK_TYPE_HSPA -> "HSPA (3G)"
        TelephonyManager.NETWORK_TYPE_HSDPA -> "HSDPA (3G)"
        TelephonyManager.NETWORK_TYPE_UMTS -> "UMTS (3G)"
        TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE (2G)"
        TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS (2G)"
        TelephonyManager.NETWORK_TYPE_GSM -> "GSM (2G)"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN (VoWiFi)"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Unknown"
        else -> "Type $type"
    }

    private fun emptySnapshot(subId: Int, note: String) = LiveCellSnapshot(
        subscriptionId = subId,
        slotIndex = 0,
        carrierName = "Unknown",
        mccMnc = "",
        dataNetworkTypeName = "Unknown",
        rat = RatType.UNKNOWN,
        bandKey = null,
        bandLabel = "Unavailable",
        arfcn = null,
        frequencyMhz = null,
        bandwidthKhz = null,
        pci = null,
        cellIdentity = null,
        tacOrLac = null,
        rsrpDbm = null,
        rsrqDb = null,
        sinrDb = null,
        cqi = null,
        signalQualityLabel = "Unavailable",
        neighborCells = emptyList(),
        timestampMs = System.currentTimeMillis(),
        statusNote = note
    )
}
