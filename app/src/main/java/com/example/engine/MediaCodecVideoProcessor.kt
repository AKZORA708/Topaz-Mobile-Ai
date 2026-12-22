package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.data.model.EnhancementConfig
import com.example.data.model.FrameRateTarget
import com.example.data.model.OutputResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class ProcessingResult(
    val outputFile: File,
    val outputWidth: Int,
    val outputHeight: Int,
    val outputFps: Float,
    val outputSizeBytes: Long,
    val framesProcessed: Int
)

data class LiveProgressUpdate(
    val fraction: Float,
    val framesProcessed: Int,
    val estimatedTotalFrames: Int,
    val processingFps: Float,
    val etaSeconds: Long,
    val stageLabel: String
)

/**
 * Hardware-accelerated frame-by-frame video transcode & GPU enhancement engine.
 *
 * Pipeline stages:
 *  1. Inspect source video & audio tracks via MediaExtractor.
 *  2. Compute safe even-aligned target dimensions respecting device codec & RAM limits.
 *  3. Configure hardware MediaCodec encoder + OpenGL ES 2.0 enhancement shader surface.
 *  4. Decode frames one-by-one into SurfaceTexture, apply GPU shaders, encode to MP4.
 *  5. Copy original audio track directly into MediaMuxer preserving exact A/V sync.
 *  6. Honor coroutine cancellation & clean up all native codecs/EGL handles safely.
 */
object MediaCodecVideoProcessor {

    private const val TIMEOUT_US = 10_000L

    suspend fun processVideo(
        context: Context,
        inputUri: Uri,
        outputFile: File,
        config: EnhancementConfig,
        onProgress: (LiveProgressUpdate) -> Unit
    ): Result<ProcessingResult> {
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var glPipeline: OpenGlEnhancementPipeline? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        return try {
            onProgress(LiveProgressUpdate(0f, 0, 0, 0f, 0L, "Analyzing video streams..."))
            videoExtractor.setDataSource(context, inputUri, null)

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrackIndex == -1) {
                    videoTrackIndex = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/") && audioTrackIndex == -1) {
                    audioTrackIndex = i
                    audioFormat = fmt
                }
            }

            require(videoTrackIndex >= 0 && videoFormat != null) {
                "No decodable video track found in this file."
            }

            val inputMime = videoFormat.getString(MediaFormat.KEY_MIME)!!
            val sourceWidth = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val sourceHeight = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val rotationDegrees = if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                videoFormat.getInteger(MediaFormat.KEY_ROTATION)
            } else 0
            val durationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val sourceFps = if (videoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                runCatching { videoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    .getOrElse { runCatching { videoFormat.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(30f) }
            } else 30f

            val telemetry = DeviceCapabilities.inspect(context)
            val targetFps = if (config.targetFrameRate != FrameRateTarget.ORIGINAL) {
                config.targetFrameRate.fps.toFloat()
            } else {
                sourceFps.coerceIn(15f, 60f)
            }

            val (rawTargetW, rawTargetH) = computeTargetDimensions(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                requested = config.outputResolution,
                isLowRam = telemetry.isLowMemoryDevice
            )

            val outputMime = config.outputCodec.mimeType
            val encoderName = DeviceCapabilities.selectBestEncoder(
                mimeType = outputMime,
                width = rawTargetW,
                height = rawTargetH,
                preferHardware = config.preferHardwareAcceleration
            )
            // Fallback to AVC/safe 1080p if device lacks requested HEVC/4K codec
            val (finalMime, finalW, finalH, finalEncoderName) = if (encoderName != null) {
                Quad(outputMime, rawTargetW, rawTargetH, encoderName)
            } else {
                val safeScale = computeTargetDimensions(sourceWidth, sourceHeight, OutputResolution.FHD_1080P, true)
                val fallbackName = DeviceCapabilities.selectBestEncoder(
                    "video/avc",
                    safeScale.first,
                    safeScale.second,
                    config.preferHardwareAcceleration
                )
                Quad("video/avc", safeScale.first, safeScale.second, fallbackName)
            }

            val bitrateBps = config.effectiveBitrateBps(sourceWidth, sourceHeight)
            val estimatedTotalFrames = if (durationUs > 0L) {
                ((durationUs / 1_000_000.0) * targetFps).roundToInt().coerceAtLeast(1)
            } else 1

            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()

            val encoderFormat = MediaFormat.createVideoFormat(finalMime, finalW, finalH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps.roundToInt().coerceIn(15, 60))
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, config.qualityPreset.iFrameIntervalSec)
            }

            encoder = if (finalEncoderName != null) {
                MediaCodec.createByCodecName(finalEncoderName)
            } else {
                MediaCodec.createEncoderByType(finalMime)
            }
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encoderInputSurface = encoder.createInputSurface()
            encoder.start()

            glPipeline = OpenGlEnhancementPipeline(
                encoderInputSurface = encoderInputSurface,
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                targetWidth = finalW,
                targetHeight = finalH,
                config = config
            )

            videoExtractor.selectTrack(videoTrackIndex)
            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(videoFormat, glPipeline.decoderSurface, null, 0)
            decoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotationDegrees != 0) {
                muxer.setOrientationHint(rotationDegrees)
            }

            var muxerVideoTrack = -1
            var muxerAudioTrack = -1
            val pendingAudioSamples = audioTrackIndex >= 0 && audioFormat != null

            val decoderBufferInfo = MediaCodec.BufferInfo()
            val encoderBufferInfo = MediaCodec.BufferInfo()

            var inputDone = false
            var decodeDone = false
            var encodeDone = false
            var framesRendered = 0
            var lastOutputPtsNs = -1L
            val targetFrameStepNs = (1_000_000_000.0 / targetFps).toLong().coerceAtLeast(16_000_000L)
            val startWallMs = System.currentTimeMillis()
            var lastUiReportMs = 0L

            onProgress(
                LiveProgressUpdate(
                    fraction = 0.01f,
                    framesProcessed = 0,
                    estimatedTotalFrames = estimatedTotalFrames,
                    processingFps = 0f,
                    etaSeconds = 0L,
                    stageLabel = "Enhancing frames on GPU (${finalW}×${finalH})..."
                )
            )

            while (!encodeDone) {
                currentCoroutineContext().ensureActive()

                // 1. Feed compressed video packets to decoder
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) videoExtractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(
                                inIdx,
                                0,
                                sampleSize,
                                videoExtractor.sampleTime,
                                0
                            )
                            videoExtractor.advance()
                        }
                    }
                }

                // 2. Drain encoded packets from encoder to muxer
                var drainingEncoder = true
                while (drainingEncoder) {
                    val outIdx = encoder.dequeueOutputBuffer(encoderBufferInfo, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            drainingEncoder = false
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!muxerStarted) { "Encoder format changed after muxer started." }
                            muxerVideoTrack = muxer.addTrack(encoder.outputFormat)
                            if (pendingAudioSamples && audioFormat != null) {
                                runCatching {
                                    muxerAudioTrack = muxer.addTrack(audioFormat)
                                }
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            if ((encoderBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                encoderBufferInfo.size = 0
                            }
                            if (encoderBufferInfo.size > 0 && outBuf != null && muxerStarted) {
                                outBuf.position(encoderBufferInfo.offset)
                                outBuf.limit(encoderBufferInfo.offset + encoderBufferInfo.size)
                                muxer.writeSampleData(muxerVideoTrack, outBuf, encoderBufferInfo)
                            }
                            val isEos = (encoderBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            encoder.releaseOutputBuffer(outIdx, false)
                            if (isEos) {
                                encodeDone = true
                                drainingEncoder = false
                            }
                        }
                    }
                }

                if (encodeDone) break

                // 3. Drain decoded frames from decoder -> OpenGL shader -> encoder input surface
                if (!decodeDone) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decoderBufferInfo, TIMEOUT_US)
                    if (decOutIdx >= 0) {
                        val isEos = (decoderBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val shouldRender = decoderBufferInfo.size > 0 && !isEos
                        decoder.releaseOutputBuffer(decOutIdx, shouldRender)

                        if (shouldRender) {
                            glPipeline.awaitNewImage()
                            val sourcePtsNs = decoderBufferInfo.presentationTimeUs * 1000L

                            // Frame-rate conversion via cadence-matched presentation timestamps
                            if (config.targetFrameRate != FrameRateTarget.ORIGINAL && targetFps > sourceFps * 1.15f) {
                                if (lastOutputPtsNs < 0L) {
                                    glPipeline.drawEnhancedFrame(sourcePtsNs)
                                    lastOutputPtsNs = sourcePtsNs
                                    framesRendered++
                                } else {
                                    var emitPts = lastOutputPtsNs + targetFrameStepNs
                                    if (emitPts > sourcePtsNs + targetFrameStepNs) {
                                        emitPts = sourcePtsNs
                                    }
                                    var emittedForThisFrame = 0
                                    while (emitPts <= sourcePtsNs && emittedForThisFrame < 3) {
                                        glPipeline.drawEnhancedFrame(emitPts)
                                        lastOutputPtsNs = emitPts
                                        framesRendered++
                                        emittedForThisFrame++
                                        emitPts += targetFrameStepNs
                                    }
                                    if (emittedForThisFrame == 0) {
                                        glPipeline.drawEnhancedFrame(sourcePtsNs)
                                        lastOutputPtsNs = sourcePtsNs
                                        framesRendered++
                                    }
                                }
                            } else {
                                val ptsNs = if (sourcePtsNs > lastOutputPtsNs) sourcePtsNs else lastOutputPtsNs + targetFrameStepNs
                                glPipeline.drawEnhancedFrame(ptsNs)
                                lastOutputPtsNs = ptsNs
                                framesRendered++
                            }

                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastUiReportMs >= 160L) {
                                lastUiReportMs = nowMs
                                val progress = if (durationUs > 0L) {
                                    (decoderBufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.94f)
                                } else {
                                    (framesRendered.toFloat() / estimatedTotalFrames.toFloat()).coerceIn(0f, 0.94f)
                                }
                                val elapsedSec = ((nowMs - startWallMs) / 1000f).coerceAtLeast(0.1f)
                                val fps = framesRendered / elapsedSec
                                val remainingFrac = (1f - progress).coerceAtLeast(0f)
                                val eta = if (progress > 0.02f) {
                                    ((elapsedSec / progress) * remainingFrac).toLong()
                                } else 0L

                                onProgress(
                                    LiveProgressUpdate(
                                        fraction = progress,
                                        framesProcessed = framesRendered,
                                        estimatedTotalFrames = estimatedTotalFrames,
                                        processingFps = fps,
                                        etaSeconds = eta,
                                        stageLabel = "GPU Enhancing ${finalW}×${finalH} · ${framesRendered} frames"
                                    )
                                )
                            }
                        }

                        if (isEos) {
                            decodeDone = true
                            encoder.signalEndOfInputStream()
                        }
                    }
                }
            }

            // 4. Mux original audio track directly without re-encoding for zero loss & exact A/V sync
            if (muxerStarted && muxerAudioTrack >= 0 && audioTrackIndex >= 0) {
                onProgress(
                    LiveProgressUpdate(
                        fraction = 0.96f,
                        framesProcessed = framesRendered,
                        estimatedTotalFrames = maxOf(framesRendered, estimatedTotalFrames),
                        processingFps = 0f,
                        etaSeconds = 1L,
                        stageLabel = "Muxing original audio stream..."
                    )
                )
                audioExtractor = MediaExtractor().apply {
                    setDataSource(context, inputUri, null)
                    selectTrack(audioTrackIndex)
                }
                val audioBufferSize = runCatching {
                    audioFormat?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) ?: (256 * 1024)
                }.getOrDefault(256 * 1024).coerceAtLeast(64 * 1024)
                val audioBuf = ByteBuffer.allocate(audioBufferSize)
                val audioInfo = MediaCodec.BufferInfo()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    audioBuf.clear()
                    val read = audioExtractor.readSampleData(audioBuf, 0)
                    if (read < 0) break
                    audioInfo.offset = 0
                    audioInfo.size = read
                    audioInfo.presentationTimeUs = audioExtractor.sampleTime
                    audioInfo.flags = audioExtractor.sampleFlags
                    if (durationUs <= 0L || audioInfo.presentationTimeUs <= durationUs + 250_000L) {
                        muxer.writeSampleData(muxerAudioTrack, audioBuf, audioInfo)
                    }
                    audioExtractor.advance()
                }
            }

            onProgress(
                LiveProgressUpdate(
                    fraction = 1f,
                    framesProcessed = framesRendered,
                    estimatedTotalFrames = framesRendered,
                    processingFps = 0f,
                    etaSeconds = 0L,
                    stageLabel = "Export complete"
                )
            )

            // Display dimensions respect rotation hint
            val displayW = if (rotationDegrees == 90 || rotationDegrees == 270) finalH else finalW
            val displayH = if (rotationDegrees == 90 || rotationDegrees == 270) finalW else finalH

            Result.success(
                ProcessingResult(
                    outputFile = outputFile,
                    outputWidth = displayW,
                    outputHeight = displayH,
                    outputFps = targetFps,
                    outputSizeBytes = outputFile.length(),
                    framesProcessed = framesRendered
                )
            )
        } catch (ce: CancellationException) {
            runCatching { outputFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            Result.failure(t)
        } finally {
            runCatching { audioExtractor?.release() }
            runCatching { videoExtractor.release() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { glPipeline?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun computeTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        requested: OutputResolution,
        isLowRam: Boolean
    ): Pair<Int, Int> {
        val isLandscape = sourceWidth >= sourceHeight
        val (targetShort, targetLong) = when {
            requested == OutputResolution.ORIGINAL -> return alignEven16(sourceWidth) to alignEven16(sourceHeight)
            isLowRam && requested == OutputResolution.UHD_4K -> 1080 to 1920
            else -> requested.shortSide to requested.longSide
        }

        val targetW: Int
        val targetH: Int
        val aspect = sourceWidth.toFloat() / sourceHeight.coerceAtLeast(1).toFloat()

        if (isLandscape) {
            targetH = targetShort
            targetW = (targetH * aspect).roundToInt().coerceAtMost(targetLong + 256)
        } else {
            targetW = targetShort
            targetH = (targetW / aspect).roundToInt().coerceAtMost(targetLong + 256)
        }
        return alignEven16(targetW.coerceAtLeast(320)) to alignEven16(targetH.coerceAtLeast(240))
    }

    private fun alignEven16(value: Int): Int {
        val aligned = ((value + 8) / 16) * 16
        return aligned.coerceAtLeast(16)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
