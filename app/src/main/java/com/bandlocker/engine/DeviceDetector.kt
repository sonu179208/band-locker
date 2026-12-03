package com.bandlocker.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.bandlocker.model.ChipsetFamily
import com.bandlocker.model.DeviceCapabilities

object DeviceDetector {

    private val candidateAtNodes = listOf(
        "/dev/radio/pttycmd1",
        "/dev/radio/pttycmd2",
        "/dev/smd7",
        "/dev/smd0",
        "/dev/at_mdm0",
        "/dev/umts_router"
    )

    fun inspect(context: Context): DeviceCapabilities {
        val hardware = RootShell.getProp("ro.hardware").ifBlank { Build.HARDWARE }
        val boardPlatform = RootShell.getProp("ro.board.platform")
            .ifBlank { RootShell.getProp("ro.mediatek.platform") }
            .ifBlank { Build.BOARD }
        val baseband = RootShell.getProp("gsm.version.baseband")
            .ifBlank { Build.getRadioVersion().orEmpty() }

        val chipset = classifyChipset(hardware, boardPlatform, baseband, Build.MANUFACTURER)
        val (hasRoot, rootIdentity) = RootShell.checkRoot()

        val detectedAtNodes = if (hasRoot) {
            val probeCmd = candidateAtNodes.joinToString(" ") { path ->
                "[ -e $path ] && echo $path;"
            }
            val out = RootShell.runSu(probeCmd, timeoutSeconds = 3)
            out.stdout.lines().map { it.trim() }.filter { it.startsWith("/dev/") }
        } else {
            emptyList()
        }

        val pm = context.packageManager
        val hasRadioInfo = canResolve(pm, "com.android.phone", "com.android.phone.settings.RadioInfo") ||
            canResolve(pm, "com.android.settings", "com.android.settings.RadioInfo")
        val hasSamsungMode = canResolve(pm, "com.sec.android.RilServiceModeApp", "com.sec.android.RilServiceModeApp.ServiceModeApp") ||
            canResolve(pm, "com.samsung.android.app.telephonyui", "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity")
        val hasMtkMode = canResolve(pm, "com.mediatek.engineermode", "com.mediatek.engineermode.EngineerMode") ||
            isPackageInstalled(pm, "com.mediatek.engineermode")
        val hasOplusMode = isPackageInstalled(pm, "com.oplus.engineermode") ||
            isPackageInstalled(pm, "com.oppo.engineermode")

        val mfgBrand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        val isOplus = mfgBrand.contains("oppo") || mfgBrand.contains("realme") || mfgBrand.contains("oneplus")

        val shizukuStatusEnum = ShizukuBridge.getStatus(context)
        val hasShizukuReady = shizukuStatusEnum == ShizukuBridge.Status.READY

        return DeviceCapabilities(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            hardware = hardware,
            boardPlatform = boardPlatform,
            basebandVersion = baseband.ifBlank { "Unavailable" },
            chipsetFamily = chipset,
            isOplusColorOs = isOplus,
            hasRoot = hasRoot,
            rootIdentity = rootIdentity,
            shizukuStatus = shizukuStatusEnum.name,
            hasShizukuReady = hasShizukuReady,
            detectedAtNodes = detectedAtNodes,
            hasRadioInfoActivity = hasRadioInfo,
            hasSamsungServiceMode = hasSamsungMode,
            hasMtkEngineerMode = hasMtkMode,
            hasOplusEngineerMode = hasOplusMode
        )
    }

    internal fun classifyChipset(
        hardware: String,
        platform: String,
        baseband: String,
        manufacturer: String
    ): ChipsetFamily {
        val combined = "$hardware $platform $baseband $manufacturer".lowercase()
        return when {
            combined.contains("qcom") ||
                combined.contains("qualcomm") ||
                combined.contains("msm") ||
                combined.contains("sdm") ||
                combined.contains("sm8") ||
                combined.contains("sm7") ||
                combined.contains("sm6") ||
                combined.contains("lahaina") ||
                combined.contains("taro") ||
                combined.contains("kalama") ||
                combined.contains("pineapple") ||
                combined.contains("sun") -> ChipsetFamily.QUALCOMM

            combined.contains("mt") ||
                combined.contains("mediatek") ||
                combined.contains("moly") ||
                combined.contains("dimensity") ||
                combined.contains("helio") -> ChipsetFamily.MEDIATEK

            combined.contains("exynos") ||
                combined.contains("s5e") ||
                combined.contains("universal") ||
                combined.contains("tensor") ||
                combined.contains("gs1") ||
                combined.contains("gs2") ||
                combined.contains("zuma") ||
                combined.contains("shannon") -> ChipsetFamily.EXYNOS_SHANNON

            combined.contains("unisoc") ||
                combined.contains("sprd") ||
                combined.contains("ums") ||
                combined.contains("sc9") -> ChipsetFamily.UNISOC

            else -> ChipsetFamily.UNKNOWN
        }
    }

    @Suppress("DEPRECATION")
    private fun canResolve(pm: PackageManager, pkg: String, cls: String): Boolean {
        return try {
            val intent = Intent().setComponent(ComponentName(pkg, cls))
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
