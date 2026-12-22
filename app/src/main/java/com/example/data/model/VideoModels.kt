package com.example.data.model

import java.util.Locale

enum class OutputResolution(val label: String, val shortSide: Int, val longSide: Int, val defaultBitrateMbps: Int) {
    ORIGINAL("Original", 0, 0, 0),
    HD_720P("720p HD", 720, 1280, 8),
    FHD_1080P("1080p Full HD", 1080, 1920, 16),
    QHD_1440P("1440p QHD", 1440, 2560, 28),
    UHD_4K("4K UHD", 2160, 3840, 48)
}

enum class UpscalePreset(
    val title: String,
    val subtitle: String,
    val targetResolution: OutputResolution,
    val defaultSharpen: Float,
    val defaultDenoise: Float
) {
    NONE("Native", "Keep source dimensions", OutputResolution.ORIGINAL, 0.2f, 0.1f),
    SD_TO_HD("480p → 720p", "Restore SD clips to crisp HD", OutputResolution.HD_720P, 0.45f, 0.35f),
    HD_TO_FHD("720p → 1080p", "Adaptive 16-tap upscale + clarity", OutputResolution.FHD_1080P, 0.40f, 0.25f),
    FHD_TO_4K("1080p → 4K", "Cinema detail & edge reconstruction", OutputResolution.UHD_4K, 0.35f, 0.20f)
}

enum class OutputCodec(val label: String, val mimeType: String, val extension: String) {
    H264_MP4("MP4 (H.264)", "video/avc", "mp4"),
    HEVC_MP4("MP4 (H.265 / HEVC)", "video/hevc", "mp4")
}

enum class QualityPreset(val label: String, val bitrateMultiplier: Float, val iFrameIntervalSec: Int) {
    FAST("Fast", 0.75f, 2),
    BALANCED("Balanced", 1.0f, 1),
    HIGH("Studio High", 1.35f, 1),
    MASTER("Master", 1.75f, 1)
}

enum class FrameRateTarget(val label: String, val fps: Int) {
    ORIGINAL("Original", 0),
    FPS_24("24 fps", 24),
    FPS_30("30 fps", 30),
    FPS_60("60 fps", 60)
}

enum class EngineBackend(val label: String, val shortLabel: String, val description: String) {
    GPU_SHADER(
        "GPU Shader Engine",
        "GPU",
        "Hardware OpenGL ES 2.0 real-time pipeline running bicubic-style resampling, edge-aware denoising, unsharp mask, skin-tone clarity, and color grading."
    ),
    CUSTOM_TFLITE(
        "Custom TFLite Model",
        "TFLite",
        "Pluggable LiteRT / TensorFlow Lite super-resolution model slot. Requires importing a compatible .tflite model file in Settings."
    ),
    CLOUD_GPU(
        "Cloud GPU Server",
        "Cloud",
        "Remote neural processing architecture for heavy models (Real-ESRGAN / RIFE). Requires configuring a live HTTPS server endpoint."
    )
}

enum class ProcessingStatus {
    DRAFT,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class VideoMetadata(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val frameRate: Float,
    val fileSizeBytes: Long,
    val mimeType: String,
    val containerFormat: String,
    val videoCodec: String,
    val hasAudio: Boolean,
    val audioCodec: String,
    val thumbnailPath: String? = null
) {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val resolutionLabel: String
        get() = if (displayWidth > 0 && displayHeight > 0) "${displayWidth}×${displayHeight}" else "Unknown"

    val fpsLabel: String
        get() = if (frameRate > 0f) String.format(Locale.US, "%.1f fps", frameRate) else "Unknown"

    val durationLabel: String
        get() {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return String.format(Locale.US, "%02d:%02d", mins, secs)
        }

    val fileSizeLabel: String
        get() = formatBytes(fileSizeBytes)
}

data class EnhancementConfig(
    val upscalePreset: UpscalePreset = UpscalePreset.HD_TO_FHD,
    val outputResolution: OutputResolution = OutputResolution.FHD_1080P,
    val denoiseStrength: Float = 0.25f,
    val sharpenStrength: Float = 0.35f,
    val faceEnhancementStrength: Float = 0.0f,
    val targetFrameRate: FrameRateTarget = FrameRateTarget.ORIGINAL,
    val brightness: Float = 0.0f,       // -0.5 to +0.5
    val contrast: Float = 1.0f,         // 0.5 to 1.6
    val saturation: Float = 1.0f,       // 0.0 to 1.8
    val whiteBalance: Float = 0.0f,     // -0.5 (cool) to +0.5 (warm)
    val outputCodec: OutputCodec = OutputCodec.H264_MP4,
    val qualityPreset: QualityPreset = QualityPreset.BALANCED,
    val customBitrateMbps: Int? = null,
    val preferHardwareAcceleration: Boolean = true,
    val engineBackend: EngineBackend = EngineBackend.GPU_SHADER
) {
    fun effectiveBitrateBps(sourceWidth: Int, sourceHeight: Int): Int {
        customBitrateMbps?.let { return (it.coerceIn(2, 100) * 1_000_000) }
        val baseMbps = when {
            outputResolution != OutputResolution.ORIGINAL -> outputResolution.defaultBitrateMbps
            maxOf(sourceWidth, sourceHeight) >= 3840 -> 44
            maxOf(sourceWidth, sourceHeight) >= 2560 -> 24
            maxOf(sourceWidth, sourceHeight) >= 1920 -> 14
            else -> 8
        }
        return (baseMbps * qualityPreset.bitrateMultiplier * 1_000_000f).toInt().coerceIn(2_000_000, 90_000_000)
    }

    fun summaryTags(): List<String> {
        val tags = mutableListOf<String>()
        if (outputResolution != OutputResolution.ORIGINAL) tags += outputResolution.label
        if (denoiseStrength > 0.05f) tags += "Denoise ${(denoiseStrength * 100).toInt()}%"
        if (sharpenStrength > 0.05f) tags += "Sharpen ${(sharpenStrength * 100).toInt()}%"
        if (faceEnhancementStrength > 0.05f) tags += "Face ${(faceEnhancementStrength * 100).toInt()}%"
        if (targetFrameRate != FrameRateTarget.ORIGINAL) tags += targetFrameRate.label
        return tags.ifEmpty { listOf("Color Pass") }
    }
}

data class DeviceTelemetry(
    val availableRamMb: Long = 0,
    val totalRamMb: Long = 0,
    val isLowMemoryDevice: Boolean = false,
    val supports4kAvc: Boolean = false,
    val supports4kHevc: Boolean = false,
    val supports1440pAvc: Boolean = true,
    val maxSupportedWidth: Int = 1920,
    val maxSupportedHeight: Int = 1080,
    val hardwareEncoderName: String = "Checking...",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val thermalStatusLabel: String = "Nominal",
    val isThermalThrottling: Boolean = false
) {
    fun isResolutionSupported(res: OutputResolution): Boolean = when (res) {
        OutputResolution.ORIGINAL, OutputResolution.HD_720P, OutputResolution.FHD_1080P -> true
        OutputResolution.QHD_1440P -> supports1440pAvc || supports4kHevc
        OutputResolution.UHD_4K -> supports4kAvc || supports4kHevc
    }
}

data class ProcessingProgress(
    val workId: String = "",
    val projectId: Long = 0L,
    val status: ProcessingStatus = ProcessingStatus.DRAFT,
    val progressFraction: Float = 0f,
    val framesProcessed: Int = 0,
    val estimatedTotalFrames: Int = 0,
    val processingFps: Float = 0f,
    val etaSeconds: Long = 0L,
    val stageLabel: String = "Idle",
    val outputPath: String? = null,
    val errorMessage: String? = null
)

data class AiModelInfo(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val isLoaded: Boolean,
    val runtime: String = "LiteRT / TFLite"
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
