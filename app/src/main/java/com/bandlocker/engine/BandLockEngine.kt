package com.bandlocker.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.bandlocker.band.BandCatalog
import com.bandlocker.model.ChipsetFamily
import com.bandlocker.model.DeviceCapabilities
import com.bandlocker.model.LockActionResult
import com.bandlocker.model.NetworkModePreset

class BandLockEngine(private val context: Context) {

    fun openRadioInfoMenu(caps: DeviceCapabilities): LockActionResult {
        if (caps.hasRoot) {
            val rootComponents = listOf(
                "com.android.phone/.settings.RadioInfo",
                "com.android.settings/.RadioInfo",
                "com.android.settings/.TestingSettings"
            )
            for (comp in rootComponents) {
                val res = RootShell.runSu("am start -n $comp")
                if (res.isSuccess && !res.stderr.contains("Error", ignoreCase = true)) {
                    return LockActionResult(
                        success = true,
                        methodUsed = "Root Activity Launch",
                        message = "Opened RadioInfo ($comp). Select 'Set Preferred Network Type' to lock NR/LTE.",
                        commandLog = "am start -n $comp\n${res.combined}"
                    )
                }
            }
        }

        val directComponents = listOf(
            ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.TestingSettings")
        )
        for (component in directComponents) {
            try {
                val intent = Intent().apply {
                    setComponent(component)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return LockActionResult(
                    success = true,
                    methodUsed = "Direct RadioInfo Intent",
                    message = "Opened ${component.shortClassName}."
                )
            } catch (_: Exception) {
                // Restricted on modern Android for non-system apps
            }
        }

        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%234636%23*%23*")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            LockActionResult(
                success = true,
                methodUsed = "Dialer Secret Code (*#*#4636#*#*)",
                message = "Opened Dialer with *#*#4636#*#*. Tap 'Phone information' to set preferred network type (e.g., LTE only or NR only)."
            )
        } catch (e: Exception) {
            LockActionResult(
                success = false,
                methodUsed = "RadioInfo Fallback",
                message = "Could not open RadioInfo or Dialer: ${e.message}"
            )
        }
    }

    fun openOemBandMenu(caps: DeviceCapabilities): LockActionResult {
        if (caps.hasRoot) {
            val rootOemTargets = when (caps.chipsetFamily) {
                ChipsetFamily.MEDIATEK -> listOf(
                    "com.mediatek.engineermode/.bandselect.BandSelect",
                    "com.mediatek.engineermode/.EngineerMode"
                )
                else -> listOf(
                    "com.samsung.android.app.telephonyui/.hiddennetworksetting.MainActivity",
                    "com.sec.android.RilServiceModeApp/.ServiceModeApp",
                    "com.mediatek.engineermode/.bandselect.BandSelect",
                    "com.mediatek.engineermode/.EngineerMode"
                )
            }
            for (target in rootOemTargets) {
                val res = RootShell.runSu("am start -n $target")
                if (res.isSuccess && !res.stderr.contains("Error", ignoreCase = true)) {
                    return LockActionResult(
                        success = true,
                        methodUsed = "Root OEM Activity Launch",
                        message = "Launched OEM engineering screen: $target",
                        commandLog = "am start -n $target\n${res.combined}"
                    )
                }
            }
        }

        val isSamsung = caps.manufacturer.equals("samsung", ignoreCase = true) ||
            caps.brand.equals("samsung", ignoreCase = true)
        if (isSamsung) {
            try {
                val intent = Intent().apply {
                    component = ComponentName(
                        "com.samsung.android.app.telephonyui",
                        "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity"
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return LockActionResult(
                    success = true,
                    methodUsed = "Samsung Hidden Network Settings",
                    message = "Opened Samsung Hidden Network Settings."
                )
            } catch (_: Exception) {
                try {
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%232263%23")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                    return LockActionResult(
                        success = true,
                        methodUsed = "Samsung ServiceMode (*#2263#)",
                        message = "Dialer opened with *#2263# (Samsung Band Selection). Tap call if your carrier allows ServiceMode."
                    )
                } catch (_: Exception) {
                }
            }
        }

        if (caps.chipsetFamily == ChipsetFamily.MEDIATEK || caps.hasMtkEngineerMode) {
            try {
                val intent = Intent().apply {
                    component = ComponentName("com.mediatek.engineermode", "com.mediatek.engineermode.EngineerMode")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return LockActionResult(
                    success = true,
                    methodUsed = "MediaTek EngineerMode",
                    message = "Opened MediaTek EngineerMode. Navigate to Telephony -> BandMode."
                )
            } catch (_: Exception) {
                try {
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%233646633%23*%23*")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                    return LockActionResult(
                        success = true,
                        methodUsed = "MTK EngineerMode Code (*#*#3646633#*#*)",
                        message = "Dialer opened with *#*#3646633#*#* for MediaTek EngineerMode -> BandMode."
                    )
                } catch (_: Exception) {
                }
            }
        }

        return try {
            val intent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            LockActionResult(
                success = true,
                methodUsed = "System Mobile Network Settings",
                message = "Opened Android Mobile Network Settings (OEM Band menu was unavailable on this device)."
            )
        } catch (e: Exception) {
            LockActionResult(
                success = false,
                methodUsed = "OEM Menu Launch",
                message = "Failed to open OEM or System network menu: ${e.message}"
            )
        }
    }

    fun applyNetworkModeRoot(
        subId: Int,
        preset: NetworkModePreset,
        caps: DeviceCapabilities
    ): LockActionResult {
        if (!caps.hasRoot) {
            return LockActionResult(
                success = false,
                methodUsed = "Root Check",
                message = "Root (su) not available. Use 'Open Phone Testing (*#*#4636#*#*)' for non-root RAT locking."
            )
        }

        val logs = StringBuilder()
        var succeeded = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val subArg = if (subId > 0) "-s $subId " else ""
            val cmd = "cmd phone set-allowed-network-types-for-users ${subArg}${preset.allowedNetworkTypeBitmask}"
            val res = RootShell.runSu(cmd)
            logs.appendLine("$ $cmd")
            logs.appendLine(res.combined.ifBlank { "(exit ${res.exitCode})" })
            if (res.isSuccess && !res.stderr.contains("Error", ignoreCase = true) &&
                !res.stdout.contains("Unknown command", ignoreCase = true)
            ) {
                succeeded = true
            }
        }

        // Also update global preferred_network_mode for compatibility on older/custom ROMs
        val settingsCmd = buildString {
            if (subId > 0) {
                append("settings put global preferred_network_mode$subId ${preset.rilPreferredMode}; ")
            }
            append("settings put global preferred_network_mode ${preset.rilPreferredMode}")
        }
        val settingsRes = RootShell.runSu(settingsCmd)
        logs.appendLine("$ $settingsCmd")
        logs.appendLine(settingsRes.combined.ifBlank { "(exit ${settingsRes.exitCode})" })

        if (!succeeded && settingsRes.isSuccess) {
            succeeded = true
        }

        return LockActionResult(
            success = succeeded,
            methodUsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "cmd phone + settings (Root)" else "settings global preferred_network_mode (Root)",
            message = if (succeeded) {
                "Applied ${preset.label} on subId=$subId. If radio doesn't switch within 5s, toggle Airplane Mode briefly."
            } else {
                "Modem rejected root network mode command. Try RadioInfo (*#*#4636#*#*) or check log."
            },
            commandLog = logs.toString().trim()
        )
    }

    fun applyMtkAtBandLock(
        selectedKeys: Set<String>,
        caps: DeviceCapabilities,
        backupCallback: ((String) -> Unit)? = null
    ): LockActionResult {
        if (!caps.hasRoot) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Modem Band Lock",
                message = "Root access is required to send AT+EPBSE commands to modem ports."
            )
        }

        val bitmask = BandCatalog.computeBitmasks(selectedKeys)
        if (bitmask.selectedLteBands.isEmpty()) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Modem Band Lock",
                message = "Select at least one LTE band before applying a modem band lock (to avoid losing all service)."
            )
        }

        val atNode = caps.detectedAtNodes.firstOrNull { it.contains("pttycmd") }
            ?: caps.detectedAtNodes.firstOrNull()
        if (atNode == null) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Modem Port Probe",
                message = "No accessible AT modem port (/dev/radio/pttycmd1) found on this ${caps.chipsetFamily.displayName} device. " +
                    "Use the Qualcomm NV 6828 bitmask (${bitmask.qualcommNv6828Hex}) or OEM ServiceMode instead."
            )
        }

        val log = StringBuilder()
        // Read current mask as backup first
        val readCmd = "printf 'AT+EPBSE?\\r\\n' > $atNode; timeout 1 cat $atNode | head -n 5"
        val readRes = RootShell.runSu(readCmd, timeoutSeconds = 4)
        log.appendLine("$ $readCmd")
        log.appendLine(readRes.combined)
        if (readRes.stdout.contains("+EPBSE:")) {
            backupCallback?.invoke(readRes.stdout.trim())
        }

        // Write validated AT+EPBSE command
        val epbse = bitmask.mtkEpbsCommand
        val writeCmd = "printf '%s\\r\\n' '$epbse' > $atNode; timeout 1 cat $atNode | head -n 5"
        val writeRes = RootShell.runSu(writeCmd, timeoutSeconds = 4)
        log.appendLine("$ $writeCmd")
        log.appendLine(writeRes.combined)

        val ok = writeRes.isSuccess && !writeRes.stdout.contains("ERROR", ignoreCase = true)
        return LockActionResult(
            success = ok,
            methodUsed = "MediaTek AT ($atNode)",
            message = if (ok) {
                "Sent $epbse to $atNode for LTE bands ${bitmask.selectedLteBands.joinToString(",") { "B$it" }}."
            } else {
                "AT command failed or returned ERROR on $atNode. Check log below."
            },
            commandLog = log.toString().trim()
        )
    }

    fun restoreMtkAllBands(caps: DeviceCapabilities, savedBackup: String?): LockActionResult {
        if (!caps.hasRoot) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Restore",
                message = "Root access is required."
            )
        }
        val atNode = caps.detectedAtNodes.firstOrNull { it.contains("pttycmd") }
            ?: caps.detectedAtNodes.firstOrNull()
            ?: return LockActionResult(
                success = false,
                methodUsed = "AT Restore",
                message = "No AT modem node detected."
            )

        // Default full mask or restore parsed +EPBSE: values if available
        val restoreCmdStr = parseBackupToSetCommand(savedBackup)
            ?: "AT+EPBSE=255,65535,4294967295,4294967295"

        val cmd = "printf '%s\\r\\n' '$restoreCmdStr' > $atNode; timeout 1 cat $atNode | head -n 5"
        val res = RootShell.runSu(cmd, timeoutSeconds = 4)
        return LockActionResult(
            success = res.isSuccess && !res.stdout.contains("ERROR", ignoreCase = true),
            methodUsed = "MediaTek AT Restore ($atNode)",
            message = "Executed $restoreCmdStr on $atNode.",
            commandLog = "$ $cmd\n${res.combined}"
        )
    }

    internal fun parseBackupToSetCommand(backup: String?): String? {
        if (backup.isNullOrBlank()) return null
        val match = Regex("""\+EPBSE:\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""").find(backup)
            ?: return null
        val (g, u, l1, l2) = match.destructured
        return "AT+EPBSE=$g,$u,$l1,$l2"
    }
}
