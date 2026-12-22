package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.data.model.DeviceTelemetry

object DeviceCapabilities {

    fun inspect(context: Context): DeviceTelemetry {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val lowRam = memInfo.lowMemory || (activityManager?.isLowRamDevice == true) || availMb < 600L

        var supports4kAvc = false
        var supports4kHevc = false
        var supports1440pAvc = false
        var maxW = 1920
        var maxH = 1080
        var bestEncoder = "Software / Default AVC"

        runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                val isHardware = isHardwareAcceleratedEncoder(info)
                for (type in info.supportedTypes) {
                    if (!type.equals("video/avc", ignoreCase = true) &&
                        !type.equals("video/hevc", ignoreCase = true)
                    ) continue

                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                    val videoCaps = caps.videoCapabilities ?: continue
                    val wRange = videoCaps.supportedWidths
                    val hRange = videoCaps.supportedHeights

                    val can4k = videoCaps.isSizeSupported(3840, 2160) || videoCaps.isSizeSupported(2160, 3840)
                    val can1440p = videoCaps.isSizeSupported(2560, 1440) || videoCaps.isSizeSupported(1440, 2560)

                    if (type.equals("video/avc", ignoreCase = true)) {
                        if (can4k) supports4kAvc = true
                        if (can1440p) supports1440pAvc = true
                        if (isHardware && bestEncoder.startsWith("Software")) {
                            bestEncoder = info.name
                        }
                    }
                    if (type.equals("video/hevc", ignoreCase = true)) {
                        if (can4k) supports4kHevc = true
                        if (isHardware && bestEncoder.startsWith("Software")) {
                            bestEncoder = info.name
                        }
                    }

                    if (wRange.upper > maxW && wRange.upper <= 8192) {
                        maxW = wRange.upper
                        maxH = hRange.upper.coerceAtMost(4320)
                    }
                }
            }
        }

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val (thermalLabel, isThrottling) = inspectThermal(context)

        return DeviceTelemetry(
            availableRamMb = availMb,
            totalRamMb = totalMb,
            isLowMemoryDevice = lowRam,
            supports4kAvc = supports4kAvc,
            supports4kHevc = supports4kHevc,
            supports1440pAvc = supports1440pAvc,
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            hardwareEncoderName = bestEncoder,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            thermalStatusLabel = thermalLabel,
            isThermalThrottling = isThrottling
        )
    }

    private fun isHardwareAcceleratedEncoder(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            val name = info.name.lowercase()
            !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
        }
    }

    private fun inspectThermal(context: Context): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "Nominal" to false
        }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return "Nominal" to false
        return when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Cool" to false
            PowerManager.THERMAL_STATUS_LIGHT -> "Light" to false
            PowerManager.THERMAL_STATUS_MODERATE -> "Warm" to false
            PowerManager.THERMAL_STATUS_SEVERE -> "Hot (Throttling)" to true
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical" to true
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Overheat" to true
            else -> "Nominal" to false
        }
    }

    fun selectBestEncoder(mimeType: String, width: Int, height: Int, preferHardware: Boolean): String? {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var fallbackSoftware: String? = null
        var fallbackHardware: String? = null

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }) continue
            val videoCaps = runCatching { info.getCapabilitiesForType(mimeType).videoCapabilities }.getOrNull()
                ?: continue
            if (!videoCaps.isSizeSupported(width, height)) continue

            val isHw = isHardwareAcceleratedEncoder(info)
            if (isHw && preferHardware) return info.name
            if (isHw && fallbackHardware == null) fallbackHardware = info.name
            if (!isHw && fallbackSoftware == null) fallbackSoftware = info.name
        }
        return if (preferHardware) fallbackHardware ?: fallbackSoftware else fallbackSoftware ?: fallbackHardware
    }
}
