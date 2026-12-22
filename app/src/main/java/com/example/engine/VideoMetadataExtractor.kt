package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object VideoMetadataExtractor {

    suspend fun extract(context: Context, uri: Uri): Result<VideoMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val (displayName, fileSize) = queryDisplayInfo(context, uri)
            val mimeType = cr.getType(uri) ?: guessMimeFromName(displayName)

            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            var width = 0
            var height = 0
            var rotation = 0
            var frameRate = 0f
            var videoCodec = "Unknown"
            var audioCodec = "None"
            var hasAudio = false
            var thumbPath: String? = null

            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                    ?.toLongOrNull() ?: 0L
                if (frameCount > 0L && durationMs > 0L) {
                    frameRate = (frameCount * 1000f / durationMs).coerceIn(1f, 240f)
                }

                // Extract crisp preview thumbnail to cacheDir
                val bitmap = retriever.getFrameAtTime(
                    minOf(durationMs * 500L, 1_000_000L),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.frameAtTime
                if (bitmap != null) {
                    thumbPath = saveThumbnail(context, bitmap, uri.hashCode())
                    bitmap.recycle()
                }
            } finally {
                runCatching { retriever.release() }
            }

            // Use MediaExtractor for authoritative codec & frame rate info
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (trackMime.startsWith("video/") && videoCodec == "Unknown") {
                        videoCodec = friendlyCodecName(trackMime)
                        if (width <= 0 && format.containsKey(MediaFormat.KEY_WIDTH)) {
                            width = format.getInteger(MediaFormat.KEY_WIDTH)
                        }
                        if (height <= 0 && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                            height = format.getInteger(MediaFormat.KEY_HEIGHT)
                        }
                        if (frameRate <= 0f && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            frameRate = runCatching {
                                format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                            }.getOrElse {
                                runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f)
                            }
                        }
                        if (durationMs <= 0L && format.containsKey(MediaFormat.KEY_DURATION)) {
                            durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                        }
                    } else if (trackMime.startsWith("audio/") && !hasAudio) {
                        hasAudio = true
                        audioCodec = friendlyCodecName(trackMime)
                    }
                }
            } finally {
                runCatching { extractor.release() }
            }

            require(width > 0 && height > 0) {
                "No decodable video stream found in this file."
            }

            val finalFps = if (frameRate > 0f) frameRate else 30f
            val containerFormat = displayName.substringAfterLast('.', "")
                .uppercase()
                .ifBlank { mimeType.substringAfterLast('/').uppercase() }

            VideoMetadata(
                uriString = uri.toString(),
                displayName = displayName,
                durationMs = durationMs,
                width = width,
                height = height,
                rotationDegrees = rotation,
                frameRate = finalFps,
                fileSizeBytes = fileSize,
                mimeType = mimeType,
                containerFormat = containerFormat,
                videoCodec = videoCodec,
                hasAudio = hasAudio,
                audioCodec = audioCodec,
                thumbnailPath = thumbPath
            )
        }
    }

    private fun queryDisplayInfo(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        if (size <= 0L) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    if (pfd.statSize > 0L) size = pfd.statSize
                }
            }
        }
        return name to size
    }

    private fun saveThumbnail(context: Context, source: Bitmap, key: Int): String? {
        return runCatching {
            val dir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
            val file = File(dir, "thumb_${key}_${System.currentTimeMillis()}.jpg")
            val scaled = if (source.width > 640) {
                val ratio = 640f / source.width
                Bitmap.createScaledBitmap(
                    source,
                    640,
                    (source.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                source
            }
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            if (scaled !== source) scaled.recycle()
            file.absolutePath
        }.getOrNull()
    }

    private fun guessMimeFromName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            else -> "video/mp4"
        }
    }

    private fun friendlyCodecName(mime: String): String = when (mime.lowercase()) {
        "video/avc" -> "H.264 / AVC"
        "video/hevc" -> "H.265 / HEVC"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"
        "video/mp4v-es" -> "MPEG-4"
        "audio/mp4a-latm" -> "AAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/mpeg" -> "MP3"
        "audio/ac3" -> "AC-3"
        else -> mime.substringAfterLast('/').uppercase()
    }
}
