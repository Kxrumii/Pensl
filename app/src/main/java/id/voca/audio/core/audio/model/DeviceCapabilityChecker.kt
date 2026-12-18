package id.voca.audio.core.audio.model

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import android.app.ActivityManager
import android.content.Context
import android.os.Build

data class DeviceSpec(
    val totalRamBytes: Long,
    val cpuCores: Int,
    val is64Bit: Boolean,
) {
    val totalRamGb: Double
        get() = totalRamBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
}

data class ModelDeviceWarning(
    val reasons: List<UiText>,
    val deviceSummary: UiText,
    val isHardRecommendedLimit: Boolean,
)

/**
 * Memeriksa kesesuaian spesifikasi perangkat (RAM, CPU cores, 64-bit) sebelum mengunduh model AI berat.
 */
class DeviceCapabilityChecker {

    fun readDeviceSpec(context: Context): DeviceSpec {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        return DeviceSpec(
            totalRamBytes = memoryInfo.totalMem.coerceAtLeast(0L),
            cpuCores = cores,
            is64Bit = is64Bit,
        )
    }

    fun evaluateWarning(spec: AiModelSpec, device: DeviceSpec): ModelDeviceWarning? {
        val ramBelowMinimum = device.totalRamGb < spec.minRecommendedRamGb.toDouble()
        val needsWarning = spec.requiresHeavyDeviceWarning || ramBelowMinimum || !device.is64Bit
        if (!needsWarning) return null

        val sizeMb = spec.expectedSizeBytes.toDouble() / (1024.0 * 1024.0)
        val archLabel = if (device.is64Bit) "64-bit" else "32-bit"

        val reasons = buildList {
            if (!device.is64Bit) {
                add(UiText.of(R.string.model_warn_32bit))
            }
            if (ramBelowMinimum) {
                add(UiText.of(R.string.model_warn_ram_fmt, device.totalRamGb, spec.minRecommendedRamGb))
            }
            if (spec.requiresHeavyDeviceWarning) {
                add(UiText.of(R.string.model_warn_heavy_fmt, sizeMb, UiText.of(spec.estimatedRtfNoteRes)))
            }
        }

        return ModelDeviceWarning(
            reasons = reasons,
            deviceSummary = UiText.of(R.string.model_warn_device_fmt, device.totalRamGb, device.cpuCores, archLabel),
            isHardRecommendedLimit = ramBelowMinimum || !device.is64Bit,
        )
    }
}
