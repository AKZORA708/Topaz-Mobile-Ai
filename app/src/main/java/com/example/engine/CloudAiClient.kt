package com.example.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Real HTTPS client architecture for optional remote GPU enhancement servers.
 *
 * Strictly enforces HTTPS and never simulates fake uploads or processing statuses.
 * Expected backend API contract:
 *  - GET  {baseUrl}/health            -> 200 OK
 *  - POST {baseUrl}/v1/enhance        -> multipart upload (video, config_json) -> JSON {"job_id": "..."}
 *  - GET  {baseUrl}/v1/jobs/{jobId}   -> JSON {"status": "processing|completed|failed", "progress": 0..100}
 *  - GET  {baseUrl}/v1/jobs/{jobId}/download -> MP4 binary stream
 */
class CloudAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    fun isConfigured(endpointUrl: String): Boolean {
        val trimmed = endpointUrl.trim()
        return trimmed.startsWith("https://") && trimmed.length > 12
    }

    suspend fun checkHealth(endpointUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured(endpointUrl)) {
                "Enter a valid HTTPS server endpoint (e.g., https://gpu.yourdomain.com)."
            }
            val base = endpointUrl.trimEnd('/')
            val request = Request.Builder()
                .url("$base/health")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                require(response.isSuccessful) {
                    "Server returned HTTP ${response.code}"
                }
                "Connected (HTTP ${response.code})"
            }
        }
    }

    suspend fun uploadVideo(
        context: Context,
        endpointUrl: String,
        videoUri: Uri,
        configJson: String,
        onUploadProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured(endpointUrl)) {
                "Cloud GPU endpoint is not configured."
            }
            val base = endpointUrl.trimEnd('/')
            val cr = context.contentResolver
            val totalBytes = cr.openFileDescriptor(videoUri, "r")?.use { it.statSize } ?: -1L
            val mimeType = (cr.getType(videoUri) ?: "video/mp4").toMediaTypeOrNull()

            val streamingBody = object : RequestBody() {
                override fun contentType() = mimeType
                override fun contentLength() = totalBytes
                override fun writeTo(sink: BufferedSink) {
                    cr.openInputStream(videoUri)?.use { input ->
                        val source = input.source()
                        var written = 0L
                        val bufferSize = 64L * 1024L
                        while (true) {
                            val read = source.read(sink.buffer, bufferSize)
                            if (read == -1L) break
                            written += read
                            sink.emitCompleteSegments()
                            if (totalBytes > 0L) {
                                onUploadProgress((written.toFloat() / totalBytes).coerceIn(0f, 1f))
                            }
                        }
                    } ?: error("Failed to open video stream for upload.")
                }
            }

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("config_json", configJson)
                .addFormDataPart("video", "input.mp4", streamingBody)
                .build()

            val request = Request.Builder()
                .url("$base/v1/enhance")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                require(response.isSuccessful) { "Upload failed: HTTP ${response.code} $text" }
                text
            }
        }
    }

    suspend fun downloadResult(
        endpointUrl: String,
        jobId: String,
        destinationFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured(endpointUrl)) { "Cloud GPU endpoint is not configured." }
            val base = endpointUrl.trimEnd('/')
            val request = Request.Builder()
                .url("$base/v1/jobs/$jobId/download")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                require(response.isSuccessful) { "Download failed: HTTP ${response.code}" }
                val stream = response.body?.byteStream() ?: error("Empty response stream")
                FileOutputStream(destinationFile).use { out ->
                    stream.copyTo(out)
                }
                destinationFile
            }
        }
    }
}
