package com.bandlocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bandlocker.R
import com.bandlocker.band.BandCatalog
import com.bandlocker.model.LiveCellSnapshot
import com.bandlocker.prefs.BandPrefs
import com.bandlocker.telephony.TelephonyMonitor
import com.bandlocker.ui.MainActivity
import java.util.Locale

class BandWatchdogService : Service() {

    private lateinit var prefs: BandPrefs
    private lateinit var monitor: TelephonyMonitor
    private lateinit var notificationManager: NotificationManager

    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var lastAlertBandState: String? = null
    private var running = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            try {
                pollOnce()
            } catch (_: Exception) {
            }
            val delayMs = prefs.watchdogIntervalSec * 1000L
            workerHandler?.postDelayed(this, delayMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = BandPrefs(this)
        monitor = TelephonyMonitor(this)
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannels()

        workerThread = HandlerThread("BandWatchdogThread").apply { start() }
        workerHandler = Handler(workerThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.watchdogEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }

        prefs.watchdogEnabled = true
        val initialNotification = buildMonitorNotification(
            title = "Band Guard Active",
            content = "Monitoring cellular band & signal..."
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_MONITOR,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID_MONITOR, initialNotification)
        }

        if (!running) {
            running = true
            workerHandler?.post(pollRunnable)
        }
        return START_STICKY
    }

    private fun pollOnce() {
        val snap = monitor.readLiveSnapshot(prefs.selectedSubId)
        val targets = prefs.selectedBandKeys
        val isCompliant = evaluateCompliance(snap, targets)

        val signalStr = snap.rsrpDbm?.let { "$it dBm" } ?: snap.signalQualityLabel
        val freqStr = snap.frequencyMhz?.let { String.format(Locale.US, " · %.1f MHz", it) } ?: ""
        val statusPrefix = if (targets.isEmpty()) {
            "Monitoring"
        } else if (isCompliant) {
            "Locked OK"
        } else {
            "DRIFT DETECTED"
        }

        val notification = buildMonitorNotification(
            title = "$statusPrefix: ${snap.bandLabel} ($signalStr)",
            content = "${snap.carrierName}$freqStr · ${snap.dataNetworkTypeName}"
        )
        notificationManager.notify(NOTIFICATION_ID_MONITOR, notification)

        if (targets.isNotEmpty() && !isCompliant && prefs.watchdogAlertEnabled) {
            val currentKey = "${snap.bandLabel}|${snap.bandKey ?: "none"}"
            if (lastAlertBandState != currentKey) {
                lastAlertBandState = currentKey
                sendDriftAlert(snap, targets)
            }
        } else if (isCompliant) {
            lastAlertBandState = null
            notificationManager.cancel(NOTIFICATION_ID_ALERT)
        }
    }

    private fun evaluateCompliance(snap: LiveCellSnapshot, targetKeys: Set<String>): Boolean {
        if (targetKeys.isEmpty()) return true
        val activeKey = snap.bandKey ?: return false
        return targetKeys.contains(activeKey)
    }

    private fun sendDriftAlert(snap: LiveCellSnapshot, targets: Set<String>) {
        val targetNames = targets.mapNotNull { BandCatalog.findBandByKey(it)?.codeLabel }
            .sorted()
            .joinToString(", ")
            .ifBlank { targets.joinToString(", ") }

        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alert = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_signal_lock)
            .setContentTitle("Band Drift: Switched to ${snap.bandLabel}")
            .setContentText("Expected: $targetNames · Tap to re-lock")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Serving cell moved to ${snap.bandLabel} (${snap.dataNetworkTypeName}, " +
                        "${snap.rsrpDbm ?: "?"} dBm). Target bands: $targetNames."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_ALERT, alert)
    }

    private fun buildMonitorNotification(title: String, content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, BandWatchdogService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_signal_lock)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createChannels() {
        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Live Band Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays live serving cellular band and signal strength"
            setShowBadge(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            "Band Drift Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when the device switches outside your target cellular bands"
        }

        notificationManager.createNotificationChannel(monitorChannel)
        notificationManager.createNotificationChannel(alertChannel)
    }

    override fun onDestroy() {
        running = false
        workerHandler?.removeCallbacksAndMessages(null)
        workerThread?.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.bandlocker.action.START_WATCHDOG"
        const val ACTION_STOP = "com.bandlocker.action.STOP_WATCHDOG"
        private const val CHANNEL_MONITOR = "band_monitor_channel"
        private const val CHANNEL_ALERT = "band_drift_alert_channel"
        private const val NOTIFICATION_ID_MONITOR = 4001
        private const val NOTIFICATION_ID_ALERT = 4002

        fun start(context: Context) {
            val intent = Intent(context, BandWatchdogService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BandWatchdogService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
