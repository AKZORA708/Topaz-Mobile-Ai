package com.example.engine

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.TopazApp
import com.example.data.model.EngineBackend
import com.example.data.model.EnhancementConfig
import com.example.data.model.FrameRateTarget
import com.example.data.model.OutputCodec
import com.example.data.model.OutputResolution
import com.example.data.model.ProcessingStatus
import com.example.data.model.QualityPreset
import com.example.data.model.UpscalePreset
import kotlinx.coroutines.CancellationException
import java.io.File

class VideoProcessingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(KEY_PROJECT_ID, 0L)
        val inputUriString = inputData.getString(KEY_INPUT_URI)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Missing input video URI."))

        val app = applicationContext as TopazApp
        val repo = app.projectRepository

        val config = EnhancementConfig(
            upscalePreset = inputData.getString(KEY_UPSCALE_PRESET)
                ?.let { runCatching { UpscalePreset.valueOf(it) }.getOrNull() }
                ?: UpscalePreset.HD_TO_FHD,
            outputResolution = inputData.getString(KEY_OUTPUT_RESOLUTION)
                ?.let { runCatching { OutputResolution.valueOf(it) }.getOrNull() }
                ?: OutputResolution.FHD_1080P,
            denoiseStrength = inputData.getFloat(KEY_DENOISE, 0.25f),
            sharpenStrength = inputData.getFloat(KEY_SHARPEN, 0.35f),
            faceEnhancementStrength = inputData.getFloat(KEY_FACE_ENHANCE, 0f),
            targetFrameRate = inputData.getString(KEY_TARGET_FPS)
                ?.let { runCatching { FrameRateTarget.valueOf(it) }.getOrNull() }
                ?: FrameRateTarget.ORIGINAL,
            brightness = inputData.getFloat(KEY_BRIGHTNESS, 0f),
            contrast = inputData.getFloat(KEY_CONTRAST, 1f),
            saturation = inputData.getFloat(KEY_SATURATION, 1f),
            whiteBalance = inputData.getFloat(KEY_WHITE_BALANCE, 0f),
            outputCodec = inputData.getString(KEY_OUTPUT_CODEC)
                ?.let { runCatching { OutputCodec.valueOf(it) }.getOrNull() }
                ?: OutputCodec.H264_MP4,
            qualityPreset = inputData.getString(KEY_QUALITY_PRESET)
                ?.let { runCatching { QualityPreset.valueOf(it) }.getOrNull() }
                ?: QualityPreset.BALANCED,
            customBitrateMbps = inputData.getInt(KEY_BITRATE_MBPS, 0).takeIf { it > 0 },
            preferHardwareAcceleration = inputData.getBoolean(KEY_PREFER_HW, true),
            engineBackend = inputData.getString(KEY_ENGINE_BACKEND)
                ?.let { runCatching { EngineBackend.valueOf(it) }.getOrNull() }
                ?: EngineBackend.GPU_SHADER
        )

        val exportsDir = File(applicationContext.filesDir, "exports").apply { mkdirs() }
        val outputFile = File(exportsDir, "topaz_${projectId}_${System.currentTimeMillis()}.mp4")

        runCatching { setForeground(createForegroundInfo(0, "Preparing GPU video engine...")) }
        if (projectId > 0L) {
            repo.updateProgress(projectId, ProcessingStatus.PROCESSING.name, 0)
        }

        return try {
            val result = MediaCodecVideoProcessor.processVideo(
                context = applicationContext,
                inputUri = Uri.parse(inputUriString),
                outputFile = outputFile,
                config = config,
                onProgress = { update ->
                    val pct = (update.fraction * 100f).toInt().coerceIn(0, 100)
                    setProgressAsync(
                        workDataOf(
                            KEY_PROGRESS_FRACTION to update.fraction,
                            KEY_FRAMES_PROCESSED to update.framesProcessed,
                            KEY_ESTIMATED_FRAMES to update.estimatedTotalFrames,
                            KEY_PROCESSING_FPS to update.processingFps,
                            KEY_ETA_SECONDS to update.etaSeconds,
                            KEY_STAGE_LABEL to update.stageLabel,
                            KEY_PROJECT_ID to projectId
                        )
                    )
                    runCatching {
                        setForegroundAsync(createForegroundInfo(pct, update.stageLabel))
                    }
                    if (projectId > 0L) {
                        kotlinx.coroutines.runBlocking {
                            runCatching {
                                repo.updateProgress(projectId, ProcessingStatus.PROCESSING.name, pct)
                            }
                        }
                    }
                }
            )

            result.fold(
                onSuccess = { done ->
                    if (projectId > 0L) {
                        repo.markCompleted(
                            id = projectId,
                            status = ProcessingStatus.COMPLETED.name,
                            outputPath = done.outputFile.absolutePath,
                            outputWidth = done.outputWidth,
                            outputHeight = done.outputHeight,
                            outputFps = done.outputFps,
                            outputSizeBytes = done.outputSizeBytes
                        )
                    }
                    Result.success(
                        workDataOf(
                            KEY_OUTPUT_PATH to done.outputFile.absolutePath,
                            KEY_PROJECT_ID to projectId,
                            KEY_FRAMES_PROCESSED to done.framesProcessed
                        )
                    )
                },
                onFailure = { error ->
                    val msg = error.message ?: "Video processing failed."
                    if (projectId > 0L) {
                        repo.markFailed(projectId, ProcessingStatus.FAILED.name, msg)
                    }
                    Result.failure(workDataOf(KEY_ERROR to msg, KEY_PROJECT_ID to projectId))
                }
            )
        } catch (ce: CancellationException) {
            if (projectId > 0L) {
                repo.markFailed(projectId, ProcessingStatus.CANCELLED.name, "Cancelled by user.")
            }
            throw ce
        }
    }

    private fun createForegroundInfo(progressPercent: Int, stageLabel: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, TopazApp.PROCESSING_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Topaz Mobile AI · Enhancing Video")
            .setContentText(stageLabel)
            .setProgress(100, progressPercent, progressPercent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val NOTIFICATION_ID = 4205
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_INPUT_URI = "input_uri"
        const val KEY_UPSCALE_PRESET = "upscale_preset"
        const val KEY_OUTPUT_RESOLUTION = "output_resolution"
        const val KEY_DENOISE = "denoise"
        const val KEY_SHARPEN = "sharpen"
        const val KEY_FACE_ENHANCE = "face_enhance"
        const val KEY_TARGET_FPS = "target_fps"
        const val KEY_BRIGHTNESS = "brightness"
        const val KEY_CONTRAST = "contrast"
        const val KEY_SATURATION = "saturation"
        const val KEY_WHITE_BALANCE = "white_balance"
        const val KEY_OUTPUT_CODEC = "output_codec"
        const val KEY_QUALITY_PRESET = "quality_preset"
        const val KEY_BITRATE_MBPS = "bitrate_mbps"
        const val KEY_PREFER_HW = "prefer_hw"
        const val KEY_ENGINE_BACKEND = "engine_backend"

        const val KEY_PROGRESS_FRACTION = "progress_fraction"
        const val KEY_FRAMES_PROCESSED = "frames_processed"
        const val KEY_ESTIMATED_FRAMES = "estimated_frames"
        const val KEY_PROCESSING_FPS = "processing_fps"
        const val KEY_ETA_SECONDS = "eta_seconds"
        const val KEY_STAGE_LABEL = "stage_label"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_ERROR = "error"
    }
}
