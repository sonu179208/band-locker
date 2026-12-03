package com.bandlocker.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.bandlocker.R
import com.bandlocker.band.BandCatalog
import com.bandlocker.engine.BandLockEngine
import com.bandlocker.engine.DeviceDetector
import com.bandlocker.engine.ShizukuBridge
import com.bandlocker.model.CellularBand
import com.bandlocker.model.DeviceCapabilities
import com.bandlocker.model.LiveCellSnapshot
import com.bandlocker.model.LockActionResult
import com.bandlocker.model.NetworkModePreset
import com.bandlocker.model.SimSlotInfo
import com.bandlocker.prefs.BandPrefs
import com.bandlocker.service.BandWatchdogService
import com.bandlocker.telephony.TelephonyMonitor
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: BandPrefs
    private lateinit var monitor: TelephonyMonitor
    private lateinit var lockEngine: BandLockEngine

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var capabilities: DeviceCapabilities? = null
    private var selectedBandKeys: MutableSet<String> = mutableSetOf()
    private var selectedModePreset: NetworkModePreset = NetworkModePreset.AUTO_ALL
    private var activeTabIndex = 0
    private var lastSnapshot: LiveCellSnapshot? = null
    private var activeSlotIndex: Int = 0

    // Views
    private lateinit var tvDeviceBadge: TextView
    private lateinit var tvRootBadge: TextView
    private lateinit var hsvSimSelector: HorizontalScrollView
    private lateinit var llSimChips: LinearLayout
    private lateinit var tabMonitor: TextView
    private lateinit var tabBands: TextView
    private lateinit var tabWatchdog: TextView
    private lateinit var panelMonitor: LinearLayout
    private lateinit var panelBands: LinearLayout
    private lateinit var panelWatchdog: LinearLayout
    private lateinit var cardPermissions: LinearLayout
    private lateinit var cardShizuku: LinearLayout
    private lateinit var tvShizukuTitle: TextView
    private lateinit var tvShizukuDesc: TextView
    private lateinit var btnShizukuAction: Button
    private lateinit var tvLiveQuality: TextView
    private lateinit var tvLiveBand: TextView
    private lateinit var tvLiveCarrier: TextView
    private lateinit var tvLiveMetrics: TextView
    private lateinit var tvNeighborCells: TextView
    private lateinit var llModeChips: LinearLayout
    private lateinit var tvActionFeedback: TextView
    private lateinit var llPresets: LinearLayout
    private lateinit var glLteBands: GridLayout
    private lateinit var glNrBands: GridLayout
    private lateinit var tvBitmaskReport: TextView
    private lateinit var tvBandApplyResult: TextView
    private lateinit var tvWatchdogTargets: TextView
    private lateinit var tvWatchdogStatus: TextView
    private lateinit var swWatchdogAlert: SwitchCompat
    private lateinit var llIntervalChips: LinearLayout
    private lateinit var btnToggleWatchdog: Button
    private lateinit var tvDiagnostics: TextView
    private lateinit var tvCommandLog: TextView

    private val bandViews = mutableMapOf<String, LinearLayout>()
    private val modeViews = mutableMapOf<NetworkModePreset, LinearLayout>()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updatePermissionBanner()
        refreshSimsAndLiveCell()
    }

    private val autoRefreshRunnable = object : Runnable {
        override fun run() {
            refreshLiveCellOnly()
            mainHandler.postDelayed(this, 3000L)
        }
    }

    private val shizukuBinderListener = Shizuku.OnBinderReceivedListener {
        mainHandler.post { loadDeviceCapabilities() }
    }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuBridge.REQUEST_CODE_SHIZUKU) {
            mainHandler.post {
                loadDeviceCapabilities()
                val msg = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    "Shizuku authorized! You can now lock 5G/4G modes directly."
                } else {
                    "Shizuku permission denied."
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = BandPrefs(this)
        monitor = TelephonyMonitor(this)
        lockEngine = BandLockEngine(this)

        selectedBandKeys = prefs.selectedBandKeys.toMutableSet()
        selectedModePreset = prefs.selectedModePreset

        bindViews()
        setupTabs()
        setupModeChips()
        setupPresetsAndBandGrids()
        setupWatchdogControls()
        setupClickListeners()

        try {
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener)
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Exception) {
        }

        updateBitmaskPreview()
        updatePermissionBanner()
        loadDeviceCapabilities()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        loadDeviceCapabilities()
        refreshSimsAndLiveCell()
        refreshWatchdogUi()
        mainHandler.removeCallbacks(autoRefreshRunnable)
        mainHandler.postDelayed(autoRefreshRunnable, 3000L)
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(autoRefreshRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            Shizuku.removeBinderReceivedListener(shizukuBinderListener)
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Exception) {
        }
        ShizukuBridge.unbind()
        ioExecutor.shutdownNow()
    }

    private fun bindViews() {
        tvDeviceBadge = findViewById(R.id.tvDeviceBadge)
        tvRootBadge = findViewById(R.id.tvRootBadge)
        hsvSimSelector = findViewById(R.id.hsvSimSelector)
        llSimChips = findViewById(R.id.llSimChips)
        tabMonitor = findViewById(R.id.tabMonitor)
        tabBands = findViewById(R.id.tabBands)
        tabWatchdog = findViewById(R.id.tabWatchdog)
        panelMonitor = findViewById(R.id.panelMonitor)
        panelBands = findViewById(R.id.panelBands)
        panelWatchdog = findViewById(R.id.panelWatchdog)
        cardPermissions = findViewById(R.id.cardPermissions)
        cardShizuku = findViewById(R.id.cardShizuku)
        tvShizukuTitle = findViewById(R.id.tvShizukuTitle)
        tvShizukuDesc = findViewById(R.id.tvShizukuDesc)
        btnShizukuAction = findViewById(R.id.btnShizukuAction)
        tvLiveQuality = findViewById(R.id.tvLiveQuality)
        tvLiveBand = findViewById(R.id.tvLiveBand)
        tvLiveCarrier = findViewById(R.id.tvLiveCarrier)
        tvLiveMetrics = findViewById(R.id.tvLiveMetrics)
        tvNeighborCells = findViewById(R.id.tvNeighborCells)
        llModeChips = findViewById(R.id.llModeChips)
        tvActionFeedback = findViewById(R.id.tvActionFeedback)
        llPresets = findViewById(R.id.llPresets)
        glLteBands = findViewById(R.id.glLteBands)
        glNrBands = findViewById(R.id.glNrBands)
        tvBitmaskReport = findViewById(R.id.tvBitmaskReport)
        tvBandApplyResult = findViewById(R.id.tvBandApplyResult)
        tvWatchdogTargets = findViewById(R.id.tvWatchdogTargets)
        tvWatchdogStatus = findViewById(R.id.tvWatchdogStatus)
        swWatchdogAlert = findViewById(R.id.swWatchdogAlert)
        llIntervalChips = findViewById(R.id.llIntervalChips)
        btnToggleWatchdog = findViewById(R.id.btnToggleWatchdog)
        tvDiagnostics = findViewById(R.id.tvDiagnostics)
        tvCommandLog = findViewById(R.id.tvCommandLog)
    }

    private fun setupTabs() {
        tabMonitor.setOnClickListener { selectTab(0) }
        tabBands.setOnClickListener { selectTab(1) }
        tabWatchdog.setOnClickListener { selectTab(2) }
        selectTab(0)
    }

    private fun selectTab(index: Int) {
        activeTabIndex = index
        panelMonitor.visibility = if (index == 0) View.VISIBLE else View.GONE
        panelBands.visibility = if (index == 1) View.VISIBLE else View.GONE
        panelWatchdog.visibility = if (index == 2) View.VISIBLE else View.GONE

        val tabs = listOf(tabMonitor, tabBands, tabWatchdog)
        tabs.forEachIndexed { idx, tv ->
            val selected = idx == index
            tv.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
            tv.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (selected) R.color.text_primary else R.color.text_secondary
                )
            )
        }
    }

    private fun setupClickListeners() {
        findViewById<Button>(R.id.btnGrantPermissions).setOnClickListener {
            requestRequiredPermissions()
        }
        btnShizukuAction.setOnClickListener {
            handleShizukuAction()
        }
        findViewById<Button>(R.id.btnRecheckPrivilege).setOnClickListener {
            loadDeviceCapabilities()
        }
        findViewById<Button>(R.id.btnOpenDevOptions).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        findViewById<Button>(R.id.btnRefreshLive).setOnClickListener {
            refreshLiveCellOnly()
        }
        findViewById<Button>(R.id.btnApplyModeRoot).setOnClickListener {
            applySelectedNetworkMode()
        }
        findViewById<Button>(R.id.btnCycleAirplane).setOnClickListener {
            val caps = capabilities ?: return@setOnClickListener
            ioExecutor.execute {
                val res = lockEngine.cycleAirplaneMode(caps)
                mainHandler.post { handleLockResult(res, tvActionFeedback) }
            }
        }
        findViewById<Button>(R.id.btnOpenRadioInfo).setOnClickListener {
            val caps = capabilities ?: return@setOnClickListener
            ioExecutor.execute {
                val res = lockEngine.openRadioInfoMenu(caps)
                mainHandler.post { handleLockResult(res, tvActionFeedback) }
            }
        }
        findViewById<Button>(R.id.btnOpenOemBandMenu).setOnClickListener {
            val caps = capabilities ?: return@setOnClickListener
            ioExecutor.execute {
                val res = lockEngine.openOemBandMenu(caps)
                mainHandler.post { handleLockResult(res, tvActionFeedback) }
            }
        }
        findViewById<Button>(R.id.btnClearBands).setOnClickListener {
            selectedBandKeys.clear()
            prefs.selectedBandKeys = selectedBandKeys
            refreshBandGridStates()
            updateBitmaskPreview()
            refreshWatchdogUi()
        }
        findViewById<Button>(R.id.btnSelectAllBands).setOnClickListener {
            selectedBandKeys.addAll(BandCatalog.allBands.map { it.key })
            prefs.selectedBandKeys = selectedBandKeys
            refreshBandGridStates()
            updateBitmaskPreview()
            refreshWatchdogUi()
        }
        findViewById<Button>(R.id.btnCopyBitmask).setOnClickListener {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText("Band Bitmask", tvBitmaskReport.text))
            Toast.makeText(this, "Modem bitmask copied", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnSetWatchdogTarget).setOnClickListener {
            prefs.selectedBandKeys = selectedBandKeys
            refreshWatchdogUi()
            Toast.makeText(this, "Saved ${selectedBandKeys.size} target bands for Band Guard", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnApplyMtkAt).setOnClickListener {
            val caps = capabilities ?: return@setOnClickListener
            prefs.selectedBandKeys = selectedBandKeys
            ioExecutor.execute {
                val res = lockEngine.applyMtkAtBandLock(selectedBandKeys, caps) { backup ->
                    prefs.mtkBackupResponse = backup
                }
                mainHandler.post { handleLockResult(res, tvBandApplyResult) }
            }
        }
        findViewById<Button>(R.id.btnRestoreAllBands).setOnClickListener {
            val caps = capabilities ?: return@setOnClickListener
            ioExecutor.execute {
                val res = lockEngine.restoreMtkAllBands(caps, prefs.mtkBackupResponse)
                mainHandler.post { handleLockResult(res, tvBandApplyResult) }
            }
        }
    }

    private fun setupModeChips() {
        llModeChips.removeAllViews()
        modeViews.clear()
        val dp8 = dp(8)
        val dp10 = dp(10)

        for (preset in NetworkModePreset.entries) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp10, dp8, dp10, dp8)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(6)
                layoutParams = lp
                setOnClickListener {
                    selectedModePreset = preset
                    prefs.selectedModePreset = preset
                    refreshModeChipStates()
                }
            }

            val title = TextView(this).apply {
                text = preset.label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            }
            val sub = TextView(this).apply {
                text = preset.summary
                textSize = 11f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
            }
            row.addView(title)
            row.addView(sub)
            llModeChips.addView(row)
            modeViews[preset] = row
        }
        refreshModeChipStates()
    }

    private fun refreshModeChipStates() {
        modeViews.forEach { (preset, view) ->
            view.setBackgroundResource(
                if (preset == selectedModePreset) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
            )
        }
    }

    private fun setupPresetsAndBandGrids() {
        llPresets.removeAllViews()
        BandCatalog.presets.forEach { (name, keys) ->
            val chip = TextView(this).apply {
                text = name
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.accent_cyan))
                setBackgroundResource(R.drawable.bg_chip_unselected)
                setPadding(dp(12), dp(7), dp(12), dp(7))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = dp(8)
                layoutParams = lp
                setOnClickListener {
                    selectedBandKeys = keys.toMutableSet()
                    prefs.selectedBandKeys = selectedBandKeys
                    refreshBandGridStates()
                    updateBitmaskPreview()
                    refreshWatchdogUi()
                }
            }
            llPresets.addView(chip)
        }

        populateBandGrid(glLteBands, BandCatalog.lteBands)
        populateBandGrid(glNrBands, BandCatalog.nrBands)
        refreshBandGridStates()
    }

    private fun populateBandGrid(grid: GridLayout, bands: List<CellularBand>) {
        grid.removeAllViews()
        val dp4 = dp(4)
        val dp8 = dp(8)

        for (band in bands) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp8, dp(6), dp8)
                val params = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp4, dp4, dp4, dp4)
                }
                layoutParams = params
                setOnClickListener {
                    if (selectedBandKeys.contains(band.key)) {
                        selectedBandKeys.remove(band.key)
                    } else {
                        selectedBandKeys.add(band.key)
                    }
                    prefs.selectedBandKeys = selectedBandKeys
                    refreshBandGridStates()
                    updateBitmaskPreview()
                    refreshWatchdogUi()
                }
            }

            val tvCode = TextView(this).apply {
                text = band.codeLabel
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            }
            val tvFreq = TextView(this).apply {
                text = band.freqSummaryMhz.replace(" MHz", "")
                textSize = 10f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
            }
            val tvDuplex = TextView(this).apply {
                text = band.duplex.label
                textSize = 9f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_muted))
            }

            cell.addView(tvCode)
            cell.addView(tvFreq)
            cell.addView(tvDuplex)
            grid.addView(cell)
            bandViews[band.key] = cell
        }
    }

    private fun refreshBandGridStates() {
        bandViews.forEach { (key, view) ->
            val selected = selectedBandKeys.contains(key)
            view.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
        }
    }

    private fun updateBitmaskPreview() {
        val report = BandCatalog.computeBitmasks(selectedBandKeys)
        val lteList = if (report.selectedLteBands.isEmpty()) "None"
        else report.selectedLteBands.joinToString(", ") { "B$it" }
        val nrList = if (report.selectedNrBands.isEmpty()) "None"
        else report.selectedNrBands.joinToString(", ") { "n$it" }

        tvBitmaskReport.text = buildString {
            appendLine("LTE Selected (${report.selectedLteBands.size}): $lteList")
            appendLine("NR Selected (${report.selectedNrBands.size}): $nrList")
            appendLine("Qualcomm NV 6828 (uint64): ${report.qualcommNv6828Hex}")
            appendLine("NV 6828 LE Bytes: ${report.qualcommNv6828LittleEndianBytes}")
            appendLine("MTK AT: ${report.mtkEpbsCommand}")
            append("MTK Ext: ${report.mtkEpbsehCommand}")
        }
    }

    private fun setupWatchdogControls() {
        swWatchdogAlert.isChecked = prefs.watchdogAlertEnabled
        swWatchdogAlert.setOnCheckedChangeListener { _, isChecked ->
            prefs.watchdogAlertEnabled = isChecked
        }

        val intervals = listOf(3, 5, 10, 30)
        llIntervalChips.removeAllViews()
        intervals.forEach { sec ->
            val chip = TextView(this).apply {
                text = "${sec}s"
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(7), dp(12), dp(7))
                val lp = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                lp.marginEnd = dp(6)
                layoutParams = lp
                setOnClickListener {
                    prefs.watchdogIntervalSec = sec
                    refreshIntervalChips()
                }
            }
            llIntervalChips.addView(chip)
        }
        refreshIntervalChips()

        btnToggleWatchdog.setOnClickListener {
            if (prefs.watchdogEnabled) {
                BandWatchdogService.stop(this)
                prefs.watchdogEnabled = false
                refreshWatchdogUi()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    requestRequiredPermissions()
                    return@setOnClickListener
                }
                prefs.selectedBandKeys = selectedBandKeys
                BandWatchdogService.start(this)
                prefs.watchdogEnabled = true
                refreshWatchdogUi()
            }
        }
        refreshWatchdogUi()
    }

    private fun refreshIntervalChips() {
        val current = prefs.watchdogIntervalSec
        val intervals = listOf(3, 5, 10, 30)
        for (i in 0 until llIntervalChips.childCount) {
            val tv = llIntervalChips.getChildAt(i) as? TextView ?: continue
            val sec = intervals.getOrNull(i) ?: continue
            val selected = sec == current
            tv.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
            tv.setTextColor(
                ContextCompat.getColor(this, if (selected) R.color.text_primary else R.color.text_secondary)
            )
        }
    }

    private fun refreshWatchdogUi() {
        val targetNames = prefs.selectedBandKeys
            .mapNotNull { BandCatalog.findBandByKey(it)?.codeLabel }
            .sorted()
            .joinToString(", ")
            .ifBlank { "Any (Monitor Only)" }

        tvWatchdogTargets.text = "Target Bands: $targetNames"

        val activeBand = lastSnapshot?.bandKey
        val compliance = when {
            prefs.selectedBandKeys.isEmpty() -> "Monitoring all bands"
            activeBand == null -> "Current band unknown"
            prefs.selectedBandKeys.contains(activeBand) -> "Compliant (${lastSnapshot?.bandLabel})"
            else -> "Drifted (${lastSnapshot?.bandLabel} not in target)"
        }

        val stateLabel = if (prefs.watchdogEnabled) "Running (${prefs.watchdogIntervalSec}s)" else "Stopped"
        tvWatchdogStatus.text = "Service: $stateLabel · $compliance"
        btnToggleWatchdog.text = if (prefs.watchdogEnabled) "Stop Band Guard Service" else "Start Band Guard Service"
    }

    private fun updatePermissionBanner() {
        cardPermissions.visibility = if (monitor.hasRequiredPermissions()) View.GONE else View.VISIBLE
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun loadDeviceCapabilities() {
        ioExecutor.execute {
            val caps = DeviceDetector.inspect(this)
            mainHandler.post {
                capabilities = caps
                tvDeviceBadge.text = "${caps.manufacturer} ${caps.model} · ${caps.chipsetFamily.displayName}"
                when {
                    caps.hasRoot -> {
                        tvRootBadge.text = "ROOTED"
                        tvRootBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_emerald))
                        cardShizuku.visibility = View.GONE
                    }
                    caps.hasShizukuReady -> {
                        tvRootBadge.text = "SHIZUKU"
                        tvRootBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_emerald))
                        cardShizuku.visibility = View.GONE
                    }
                    else -> {
                        tvRootBadge.text = "NON-ROOT"
                        tvRootBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
                        updateShizukuBanner(caps)
                    }
                }
                tvDiagnostics.text = buildString {
                    appendLine("Device: ${caps.manufacturer} ${caps.brand} ${caps.model}")
                    appendLine("Android: ${caps.androidVersion} (API ${caps.sdkInt}) · Oplus/ColorOS=${caps.isOplusColorOs}")
                    appendLine("Chipset Family: ${caps.chipsetFamily.displayName}")
                    appendLine("Hardware / Platform: ${caps.hardware} / ${caps.boardPlatform}")
                    appendLine("Baseband: ${caps.basebandVersion}")
                    appendLine("Root (su): ${if (caps.hasRoot) "Granted (${caps.rootIdentity})" else "Not detected"}")
                    appendLine("Shizuku: ${caps.shizukuStatus}")
                    appendLine("AT Nodes: ${if (caps.detectedAtNodes.isEmpty()) "None accessible" else caps.detectedAtNodes.joinToString(", ")}")
                    append("Hidden Menus: RadioInfo=${caps.hasRadioInfoActivity}, Samsung=${caps.hasSamsungServiceMode}, MTK=${caps.hasMtkEngineerMode}, Oplus=${caps.hasOplusEngineerMode}")
                }
            }
        }
    }

    private fun refreshSimsAndLiveCell() {
        ioExecutor.execute {
            val sims = monitor.getActiveSims()
            val snap = monitor.readLiveSnapshot(prefs.selectedSubId)
            mainHandler.post {
                renderSimSelector(sims)
                renderLiveSnapshot(snap)
            }
        }
    }

    private fun refreshLiveCellOnly() {
        ioExecutor.execute {
            val snap = monitor.readLiveSnapshot(prefs.selectedSubId)
            mainHandler.post { renderLiveSnapshot(snap) }
        }
    }

    private fun renderSimSelector(sims: List<SimSlotInfo>) {
        if (sims.size <= 1) {
            hsvSimSelector.visibility = View.GONE
            sims.firstOrNull()?.let { first ->
                activeSlotIndex = first.slotIndex
                if (prefs.selectedSubId != first.subscriptionId) {
                    prefs.selectedSubId = first.subscriptionId
                }
            }
            return
        }
        hsvSimSelector.visibility = View.VISIBLE
        llSimChips.removeAllViews()
        val activeSim = sims.firstOrNull { it.subscriptionId == prefs.selectedSubId } ?: sims.first()
        val activeId = activeSim.subscriptionId
        activeSlotIndex = activeSim.slotIndex
        prefs.selectedSubId = activeId

        for (sim in sims) {
            val selected = sim.subscriptionId == activeId
            val chip = TextView(this).apply {
                text = "SIM ${sim.slotIndex + 1}: ${sim.carrierName.ifBlank { sim.displayName }}"
                textSize = 12f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                setTextColor(
                    ContextCompat.getColor(
                        this@MainActivity,
                        if (selected) R.color.text_primary else R.color.text_secondary
                    )
                )
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = dp(8)
                layoutParams = lp
                setOnClickListener {
                    prefs.selectedSubId = sim.subscriptionId
                    activeSlotIndex = sim.slotIndex
                    renderSimSelector(sims)
                    refreshLiveCellOnly()
                }
            }
            llSimChips.addView(chip)
        }
    }

    private fun renderLiveSnapshot(snap: LiveCellSnapshot) {
        lastSnapshot = snap
        tvLiveBand.text = snap.bandLabel
        tvLiveQuality.text = snap.rsrpDbm?.let { "$it dBm · ${snap.signalQualityLabel}" } ?: snap.signalQualityLabel

        val freqText = snap.frequencyMhz?.let { String.format(Locale.US, " · %.1f MHz", it) } ?: ""
        tvLiveCarrier.text = "${snap.carrierName} (${snap.mccMnc.ifBlank { "--" }}) · ${snap.dataNetworkTypeName}$freqText"

        tvLiveMetrics.text = buildString {
            appendLine("RSRP: ${snap.rsrpDbm?.let { "$it dBm" } ?: "--"}   RSRQ: ${snap.rsrqDb?.let { "$it dB" } ?: "--"}   SINR: ${snap.sinrDb?.let { "$it dB" } ?: "--"}")
            appendLine("ARFCN: ${snap.arfcn ?: "--"}   PCI/PSC: ${snap.pci ?: "--"}   BW: ${snap.bandwidthKhz?.let { "${it / 1000} MHz" } ?: "--"}")
            append("Cell ID: ${snap.cellIdentity ?: "--"}   TAC/LAC: ${snap.tacOrLac ?: "--"}   CQI: ${snap.cqi ?: "--"}")
            if (!snap.statusNote.isNullOrBlank()) {
                appendLine()
                append("Note: ${snap.statusNote}")
            }
        }

        tvNeighborCells.text = if (snap.neighborCells.isEmpty()) {
            "Neighbor cells: None reported"
        } else {
            val summary = snap.neighborCells.joinToString(" | ") { n ->
                "${n.bandLabel} (PCI ${n.pciOrPsc}, ${n.rsrpOrDbm} dBm)"
            }
            "Neighbor cells (${snap.neighborCells.size}): $summary"
        }
        refreshWatchdogUi()
    }

    private fun updateShizukuBanner(caps: DeviceCapabilities) {
        cardShizuku.visibility = View.VISIBLE
        when (ShizukuBridge.getStatus(this)) {
            ShizukuBridge.Status.NOT_INSTALLED -> {
                tvShizukuTitle.text = "No Root? Use Shizuku for 5G/4G Locking"
                tvShizukuDesc.text = if (caps.isOplusColorOs) {
                    "OPPO/ColorOS blocks *#*#3646633#*#* on non-root phones. Install Shizuku & start it via Wireless Debugging (no PC/root needed) to lock 5G Only / 4G Only directly."
                } else {
                    "Install Shizuku & start via Wireless Debugging to lock 5G/4G modes without root."
                }
                btnShizukuAction.text = "Get Shizuku App"
            }
            ShizukuBridge.Status.NOT_RUNNING -> {
                tvShizukuTitle.text = "Shizuku Installed · Start Service"
                tvShizukuDesc.text = if (caps.isOplusColorOs) {
                    "OPPO/ColorOS: Open Developer options -> turn ON 'Disable permission monitoring', then restart Shizuku via Wireless debugging."
                } else {
                    "Open Shizuku -> 'Start via Wireless debugging', then tap Recheck."
                }
                btnShizukuAction.text = "Open Shizuku"
            }
            ShizukuBridge.Status.PERMISSION_REQUIRED -> {
                tvShizukuTitle.text = "Shizuku Running · Authorize Band Locker"
                tvShizukuDesc.text = if (caps.isOplusColorOs) {
                    "Shizuku is active! If authorization or locking fails, turn ON 'Disable permission monitoring' in Developer options and restart Shizuku."
                } else {
                    "Shizuku is active! Tap below to grant Band Locker permission to switch 5G/4G network modes."
                }
                btnShizukuAction.text = "Authorize Shizuku"
            }
            ShizukuBridge.Status.READY -> {
                cardShizuku.visibility = View.GONE
            }
        }
    }

    private fun handleShizukuAction() {
        when (ShizukuBridge.getStatus(this)) {
            ShizukuBridge.Status.NOT_INSTALLED -> {
                val url = "https://github.com/RikkaApps/Shizuku/releases"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            ShizukuBridge.Status.NOT_RUNNING -> {
                val launch = packageManager.getLaunchIntentForPackage(ShizukuBridge.SHIZUKU_PACKAGE)
                if (launch != null) {
                    startActivity(launch)
                } else {
                    Toast.makeText(this, "Open Shizuku app and start via Wireless debugging", Toast.LENGTH_LONG).show()
                }
            }
            ShizukuBridge.Status.PERMISSION_REQUIRED -> {
                if (!ShizukuBridge.requestPermission()) {
                    Toast.makeText(this, "Could not prompt Shizuku. Open Shizuku app and retry.", Toast.LENGTH_SHORT).show()
                }
            }
            ShizukuBridge.Status.READY -> loadDeviceCapabilities()
        }
    }

    private fun applySelectedNetworkMode() {
        val caps = capabilities ?: return
        val preset = selectedModePreset
        val slot = lastSnapshot?.slotIndex ?: activeSlotIndex
        val subId = prefs.selectedSubId
        ioExecutor.execute {
            val res = lockEngine.applyNetworkMode(slot, subId, preset, caps)
            mainHandler.post { handleLockResult(res, tvActionFeedback) }
        }
    }

    private fun handleLockResult(res: LockActionResult, targetView: TextView) {
        val color = ContextCompat.getColor(
            this,
            if (res.success) R.color.accent_emerald else R.color.accent_amber
        )
        targetView.setTextColor(color)
        targetView.text = "[${res.methodUsed}] ${res.message}"

        if (res.commandLog.isNotBlank()) {
            val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val prev = tvCommandLog.text.toString().takeIf { it != "(no commands executed yet)" }.orEmpty()
            tvCommandLog.text = buildString {
                appendLine("[$ts] ${res.methodUsed}")
                appendLine(res.commandLog)
                if (prev.isNotBlank()) {
                    appendLine("---")
                    append(prev.take(2000))
                }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
