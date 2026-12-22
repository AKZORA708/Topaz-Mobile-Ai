package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.AiModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Manages pluggable LiteRT / TensorFlow Lite super-resolution & restoration models.
 *
 * No unbundled neural network weights are claimed to be running by default.
 * Users can import a real .tflite model (e.g., Real-ESRGAN, ESRGAN-lite, Zero-DCE, or RIFE)
 * using Android's Storage Access Framework. The model is validated by checking the TFL3
 * FlatBuffer magic header before persisting it into app-private storage.
 */
object AiModelManager {

    private const val MODELS_DIR = "ai_models"

    suspend fun importTfliteModel(context: Context, uri: Uri): Result<AiModelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            var fileName = "model.tflite"
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !c.isNull(idx)) fileName = c.getString(idx)
                }
            }
            require(fileName.lowercase().endsWith(".tflite") || fileName.lowercase().endsWith(".onnx")) {
                "Unsupported model extension. Please select a .tflite (LiteRT) or .onnx file."
            }

            val dir = File(context.filesDir, MODELS_DIR).apply { mkdirs() }
            val dest = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
            cr.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Could not read selected model file.")

            require(dest.length() > 16L) {
                dest.delete()
                "Model file is empty or corrupted."
            }

            val runtime = if (dest.name.lowercase().endsWith(".tflite")) {
                val hasTfl3Header = validateTfliteHeader(dest)
                if (!hasTfl3Header) {
                    dest.delete()
                    error("Invalid TensorFlow Lite file: missing TFL3 FlatBuffer identifier.")
                }
                "LiteRT / TFLite"
            } else {
                "ONNX Runtime"
            }

            AiModelInfo(
                fileName = dest.name,
                filePath = dest.absolutePath,
                sizeBytes = dest.length(),
                isLoaded = true,
                runtime = runtime
            )
        }
    }

    fun inspectInstalledModel(path: String): AiModelInfo? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return AiModelInfo(
            fileName = file.name,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
            isLoaded = true,
            runtime = if (file.name.lowercase().endsWith(".onnx")) "ONNX Runtime" else "LiteRT / TFLite"
        )
    }

    fun removeModel(path: String) {
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
    }

    private fun validateTfliteHeader(file: File): Boolean {
        return runCatching {
            val header = ByteArray(8)
            FileInputStream(file).use { input ->
                val read = input.read(header)
                if (read < 8) return false
            }
            // FlatBuffer identifier "TFL3" sits at bytes 4..7
            header[4] == 'T'.code.toByte() &&
                header[5] == 'F'.code.toByte() &&
                header[6] == 'L'.code.toByte() &&
                header[7] == '3'.code.toByte()
        }.getOrDefault(false)
    }
}
