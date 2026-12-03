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

    private fun runPrivileged(caps: DeviceCapabilities, cmd: String): Pair<String, RootShell.ShellOutput> {
        return when {
            caps.hasRoot -> "Root" to RootShell.runSu(cmd)
            caps.hasShizukuReady -> "Shizuku" to ShizukuBridge.runCommand(context, cmd)
            else -> "None" to RootShell.ShellOutput(-1, "", "Neither Root nor Shizuku is active")
        }
    }

    fun openRadioInfoMenu(caps: DeviceCapabilities): LockActionResult {
        if (caps.hasPrivilegedShell) {
            val privComponents = listOf(
                "com.android.phone/.settings.RadioInfo",
                "com.android.settings/.RadioInfo",
                "com.android.settings/.TestingSettings",
                "com.android.settings/.Settings\$TestingSettingsActivity"
            )
            for (comp in privComponents) {
                val (mode, res) = runPrivileged(caps, "am start -n $comp")
                if (res.isSuccess && !res.stderr.contains("Error", ignoreCase = true) &&
                    !res.stdout.contains("Error", ignoreCase = true)
                ) {
                    return LockActionResult(
                        success = true,
                        methodUsed = "$mode Activity Launch",
                        message = "Opened RadioInfo ($comp). Choose 'Set Preferred Network Type' to lock NR/LTE.",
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
            }
        }

        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%234636%23*%23*")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            LockActionResult(
                success = true,
                methodUsed = "Dialer Code (*#*#4636#*#*)",
                message = if (caps.isOplusColorOs) {
                    "Opened Dialer with *#*#4636#*#*. Note: Many OPPO/ColorOS phones hide *#*#4636#*#* — use Shizuku above to lock 5G/4G directly."
                } else {
                    "Opened Dialer with *#*#4636#*#*. Tap 'Phone information' to set preferred network type."
                }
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
        if (caps.hasPrivilegedShell) {
            val privTargets = buildList {
                if (caps.isOplusColorOs) {
                    add("com.oplus.engineermode/.EngineerModeMain")
                    add("com.oppo.engineermode/.EngineerModeMain")
                }
                if (caps.chipsetFamily == ChipsetFamily.MEDIATEK || caps.hasMtkEngineerMode) {
                    add("com.mediatek.engineermode/.bandselect.BandSelect")
                    add("com.mediatek.engineermode/.EngineerMode")
                }
                add("com.samsung.android.app.telephonyui/.hiddennetworksetting.MainActivity")
                add("com.sec.android.RilServiceModeApp/.ServiceModeApp")
            }
            for (target in privTargets) {
                val (mode, res) = runPrivileged(caps, "am start -n $target")
                if (res.isSuccess && !res.stderr.contains("Error", ignoreCase = true) &&
                    !res.stdout.contains("Error", ignoreCase = true)
                ) {
                    return LockActionResult(
                        success = true,
                        methodUsed = "$mode OEM Launch",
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
                        message = "Dialer opened with *#2263# (Samsung Band Selection)."
                    )
                } catch (_: Exception) {
                }
            }
        }

        // Handle OPPO / Realme / OnePlus (ColorOS) explicitly before generic MTK dialer code
        if (caps.isOplusColorOs) {
            val oplusCandidates = listOf(
                ComponentName("com.mediatek.engineermode", "com.mediatek.engineermode.bandselect.BandSelect"),
                ComponentName("com.mediatek.engineermode", "com.mediatek.engineermode.EngineerMode"),
                ComponentName("com.oplus.engineermode", "com.oplus.engineermode.EngineerModeMain"),
                ComponentName("com.oppo.engineermode", "com.oppo.engineermode.EngineerModeMain")
            )
            for (comp in oplusCandidates) {
                try {
                    val intent = Intent().apply {
                        component = comp
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    return LockActionResult(
                        success = true,
                        methodUsed = "OEM Activity Launch",
                        message = "Opened ${comp.shortClassName}."
                    )
                } catch (_: Exception) {
                }
            }

            // Open OPPO Mobile Network Settings instead of dead *#*#3646633#*#*
            return try {
                val intent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                LockActionResult(
                    success = false,
                    methodUsed = "ColorOS Restriction Notice",
                    message = "OPPO/ColorOS removes or locks MediaTek EngineerMode (*#*#3646633#*#*) on non-root firmware. " +
                        "Opened Mobile Network Settings. For 5G Only / 4G Only locking on this OPPO device without root, enable Shizuku above!"
                )
            } catch (e: Exception) {
                LockActionResult(
                    success = false,
                    methodUsed = "ColorOS Restriction Notice",
                    message = "OPPO/ColorOS blocks MTK EngineerMode without Root. Enable Shizuku to lock 5G/4G network modes."
                )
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
                    message = "Opened MediaTek EngineerMode -> Telephony -> BandMode."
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
                        message = "Dialer opened with *#*#3646633#*#*."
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
                message = "Opened Android Mobile Network Settings."
            )
        } catch (e: Exception) {
            LockActionResult(
                success = false,
                methodUsed = "OEM Menu Launch",
                message = "Failed to open OEM or System network menu: ${e.message}"
            )
        }
    }

    fun applyNetworkMode(
        slotIndex: Int,
        subId: Int,
        preset: NetworkModePreset,
        caps: DeviceCapabilities
    ): LockActionResult {
        if (!caps.hasPrivilegedShell) {
            return LockActionResult(
                success = false,
                methodUsed = "Permission Required (No Root / No Shizuku)",
                message = "Your phone is Non-Root and Shizuku is ${caps.shizukuStatus}. " +
                    "Install & start Shizuku (using Wireless Debugging, no PC/root needed), grant permission, and tap Apply again!"
            )
        }

        val logs = StringBuilder()
        var succeeded = false
        var backendUsed = if (caps.hasRoot) "Root" else "Shizuku"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val safeSlot = slotIndex.coerceAtLeast(0)
            val binaryMask = preset.binaryBitmask
            val cmd = "cmd phone set-allowed-network-types-for-users -s $safeSlot $binaryMask"
            val (mode, res) = runPrivileged(caps, cmd)
            backendUsed = mode
            logs.appendLine("$ $cmd")
            logs.appendLine(res.combined.ifBlank { "(exit ${res.exitCode})" })

            val hasError = res.stderr.contains("Error", ignoreCase = true) ||
                res.stdout.contains("Error", ignoreCase = true) ||
                res.stdout.contains("Unknown command", ignoreCase = true) ||
                res.stdout.contains("Exception", ignoreCase = true)
            if (res.isSuccess && !hasError) {
                succeeded = true
                // Verify by querying active allowed network types
                val verifyCmd = "cmd phone get-allowed-network-types-for-users -s $safeSlot"
                val (_, verifyRes) = runPrivileged(caps, verifyCmd)
                logs.appendLine("$ $verifyCmd")
                logs.appendLine(verifyRes.combined.ifBlank { "(exit ${verifyRes.exitCode})" })
            }
        }

        // Legacy / supplementary global setting update
        if (caps.hasRoot || !succeeded) {
            val settingsCmd = buildString {
                if (subId > 0) {
                    append("settings put global preferred_network_mode$subId ${preset.rilPreferredMode}; ")
                }
                append("settings put global preferred_network_mode ${preset.rilPreferredMode}")
            }
            val (_, settingsRes) = runPrivileged(caps, settingsCmd)
            logs.appendLine("$ $settingsCmd")
            logs.appendLine(settingsRes.combined.ifBlank { "(exit ${settingsRes.exitCode})" })
            if (!succeeded && settingsRes.isSuccess && !settingsRes.stderr.contains("Exception", ignoreCase = true)) {
                succeeded = true
            }
        }

        return LockActionResult(
            success = succeeded,
            methodUsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                "cmd phone ($backendUsed · SIM ${slotIndex.coerceAtLeast(0) + 1})"
            } else {
                "preferred_network_mode ($backendUsed)"
            },
            message = if (succeeded) {
                "Applied ${preset.label} on SIM ${slotIndex.coerceAtLeast(0) + 1}. If signal does not switch in 5s, tap 'Refresh Radio (Airplane 2s)'."
            } else {
                "Modem/OS rejected network mode command. Check Diagnostics -> Command Log."
            },
            commandLog = logs.toString().trim()
        )
    }

    fun cycleAirplaneMode(caps: DeviceCapabilities): LockActionResult {
        if (!caps.hasPrivilegedShell) {
            return LockActionResult(
                success = false,
                methodUsed = "Radio Refresh",
                message = "Requires Root or Shizuku to toggle Airplane Mode automatically. Toggle Airplane Mode manually for 3s."
            )
        }
        val cmd = "cmd connectivity airplane-mode enable && sleep 2 && cmd connectivity airplane-mode disable"
        val (mode, res) = runPrivileged(caps, cmd)
        val ok = res.isSuccess && !res.stderr.contains("Exception", ignoreCase = true)
        return LockActionResult(
            success = ok,
            methodUsed = "Radio Refresh ($mode)",
            message = if (ok) "Cycled Airplane Mode (2s) to force cellular re-registration." else "Failed to toggle Airplane Mode: ${res.combined}",
            commandLog = "$ $cmd\n${res.combined}"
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
                message = if (caps.isOplusColorOs) {
                    "Specific LTE frequency band locking (e.g. B40-only) requires Root (/dev/radio/pttycmd1). " +
                        "On Non-Root OPPO ColorOS, use 'Live & Mode' with Shizuku for 5G/4G RAT locking + Band Guard Watchdog."
                } else {
                    "Root (su) is required to write AT+EPBSE commands to modem ports."
                }
            )
        }

        val bitmask = BandCatalog.computeBitmasks(selectedKeys)
        if (bitmask.selectedLteBands.isEmpty()) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Modem Band Lock",
                message = "Select at least one LTE band before applying a modem band lock."
            )
        }

        val atNode = caps.detectedAtNodes.firstOrNull { it.contains("pttycmd") }
            ?: caps.detectedAtNodes.firstOrNull()
        if (atNode == null) {
            return LockActionResult(
                success = false,
                methodUsed = "AT Modem Port Probe",
                message = "No accessible AT modem port (/dev/radio/pttycmd1) found on this ${caps.chipsetFamily.displayName} device. " +
                    "Use Qualcomm NV 6828 (${bitmask.qualcommNv6828Hex}) or OEM ServiceMode."
            )
        }

        val log = StringBuilder()
        val readCmd = "printf 'AT+EPBSE?\\r\\n' > $atNode; timeout 1 cat $atNode | head -n 5"
        val readRes = RootShell.runSu(readCmd, timeoutSeconds = 4)
        log.appendLine("$ $readCmd")
        log.appendLine(readRes.combined)
        if (readRes.stdout.contains("+EPBSE:")) {
            backupCallback?.invoke(readRes.stdout.trim())
        }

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
                "AT command failed or returned ERROR on $atNode."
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
