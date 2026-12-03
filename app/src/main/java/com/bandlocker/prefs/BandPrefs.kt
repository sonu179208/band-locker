package com.bandlocker.prefs

import android.content.Context
import android.content.SharedPreferences
import com.bandlocker.model.NetworkModePreset

class BandPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("band_locker_prefs", Context.MODE_PRIVATE)

    var selectedSubId: Int
        get() = prefs.getInt(KEY_SUB_ID, -1)
        set(value) = prefs.edit().putInt(KEY_SUB_ID, value).apply()

    var selectedModePreset: NetworkModePreset
        get() = NetworkModePreset.fromId(prefs.getString(KEY_MODE_PRESET, NetworkModePreset.AUTO_ALL.id))
        set(value) = prefs.edit().putString(KEY_MODE_PRESET, value.id).apply()

    var selectedBandKeys: Set<String>
        get() = prefs.getStringSet(KEY_SELECTED_BANDS, setOf("LTE:3", "LTE:40", "NR:78"))?.toSet()
            ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_SELECTED_BANDS, value.toSet()).apply()

    var watchdogEnabled: Boolean
        get() = prefs.getBoolean(KEY_WATCHDOG_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WATCHDOG_ENABLED, value).apply()

    var watchdogIntervalSec: Int
        get() = prefs.getInt(KEY_WATCHDOG_INTERVAL_SEC, 5).coerceIn(2, 60)
        set(value) = prefs.edit().putInt(KEY_WATCHDOG_INTERVAL_SEC, value.coerceIn(2, 60)).apply()

    var watchdogAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_WATCHDOG_ALERT, true)
        set(value) = prefs.edit().putBoolean(KEY_WATCHDOG_ALERT, value).apply()

    var mtkBackupResponse: String?
        get() = prefs.getString(KEY_MTK_BACKUP, null)
        set(value) = prefs.edit().putString(KEY_MTK_BACKUP, value).apply()

    companion object {
        private const val KEY_SUB_ID = "selected_sub_id"
        private const val KEY_MODE_PRESET = "selected_mode_preset"
        private const val KEY_SELECTED_BANDS = "selected_band_keys"
        private const val KEY_WATCHDOG_ENABLED = "watchdog_enabled"
        private const val KEY_WATCHDOG_INTERVAL_SEC = "watchdog_interval_sec"
        private const val KEY_WATCHDOG_ALERT = "watchdog_alert_enabled"
        private const val KEY_MTK_BACKUP = "mtk_backup_response"
    }
}
