package id.voca.audio.core.audio.model

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.util.Locale

data class DeviceSpec(
    val totalRamBytes: Long,
    val cpuCores: Int,
    val is64Bit: Boolean,
) {
    val totalRamGb: Double
        get() = totalRamBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
}

data class ModelDeviceWarning(
    val title: String,
    val message: String,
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
        val deviceRamFormatted = String.format(Locale.US, "%.1f GB", device.totalRamGb)
        val archLabel = if (device.is64Bit) "64-bit" else "32-bit"

        val reasons = buildList {
            if (!device.is64Bit) {
                add("Perangkat ini terdeteksi $archLabel; model berat dapat kehabisan memori.")
            }
            if (ramBelowMinimum) {
                add("RAM terdeteksi $deviceRamFormatted, di bawah rekomendasi ${spec.minRecommendedRamGb} GB.")
            }
            if (spec.requiresHeavyDeviceWarning) {
                add(
                    "Model ini berukuran ${String.format(Locale.US, "%.1f MB", sizeMb)} " +
                        "dan membutuhkan komputasi intensif (${spec.estimatedRtfNote}).",
                )
            }
        }

        return ModelDeviceWarning(
            title = "Peringatan Ukuran & Performa Model",
            message = reasons.joinToString(separator = "\n") +
                "\n\nSpesifikasi perangkat: RAM $deviceRamFormatted, ${device.cpuCores} core CPU ($archLabel).",
            isHardRecommendedLimit = ramBelowMinimum || !device.is64Bit,
        )
    }
}
