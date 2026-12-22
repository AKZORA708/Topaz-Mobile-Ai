package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.TopazApp
import com.example.data.db.VideoProjectEntity
import com.example.data.model.AiModelInfo
import com.example.data.model.DeviceTelemetry
import com.example.data.model.EngineBackend
import com.example.data.model.EnhancementConfig
import com.example.data.model.FrameRateTarget
import com.example.data.model.OutputCodec
import com.example.data.model.OutputResolution
import com.example.data.model.ProcessingProgress
import com.example.data.model.ProcessingStatus
import com.example.data.model.QualityPreset
import com.example.data.model.UpscalePreset
import com.example.data.model.VideoMetadata
import com.example.data.settings.AppSettings
import com.example.engine.AiModelManager
import com.example.engine.CloudAiClient
import com.example.engine.DeviceCapabilities
import com.example.engine.VideoMetadataExtractor
import com.example.engine.VideoProcessingWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

data class StorageStats(
    val cacheBytes: Long = 0L,
    val exportsBytes: Long = 0L,
    val modelsBytes: Long = 0L
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TopazApp
    private val projectRepo = app.projectRepository
    private val settingsRepo = app.settingsRepository
    private val workManager = WorkManager.getInstance(application)
    private val cloudClient = CloudAiClient()

    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val projects: StateFlow<List<VideoProjectEntity>> = projectRepo.allProjects.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _telemetry = MutableStateFlow(DeviceCapabilities.inspect(application))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _selectedVideo = MutableStateFlow<VideoMetadata?>(null)
    val selectedVideo: StateFlow<VideoMetadata?> = _selectedVideo.asStateFlow()

    private val _activeProjectId = MutableStateFlow<Long?>(null)
    val activeProjectId: StateFlow<Long?> = _activeProjectId.asStateFlow()

    private val _enhancementConfig = MutableStateFlow(EnhancementConfig())
    val enhancementConfig: StateFlow<EnhancementConfig> = _enhancementConfig.asStateFlow()

    private val _processingProgress = MutableStateFlow(ProcessingProgress())
    val processingProgress: StateFlow<ProcessingProgress> = _processingProgress.asStateFlow()

    private val _installedModel = MutableStateFlow<AiModelInfo?>(null)
    val installedModel: StateFlow<AiModelInfo?> = _installedModel.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _cloudTestResult = MutableStateFlow<String?>(null)
    val cloudTestResult: StateFlow<String?> = _cloudTestResult.asStateFlow()

    private val _isTestingCloud = MutableStateFlow(false)
    val isTestingCloud: StateFlow<Boolean> = _isTestingCloud.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private var activeWorkId: UUID? = null

    init {
        viewModelScope.launch {
            settings.collect { current ->
                _installedModel.value = AiModelManager.inspectInstalledModel(current.customModelPath)
            }
        }
        refreshStorageStats()
        observeExistingProcessingWork()
    }

    fun consumeMessage() {
        _userMessage.value = null
    }

    fun refreshTelemetry() {
        viewModelScope.launch(Dispatchers.Default) {
            _telemetry.value = DeviceCapabilities.inspect(app)
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val cacheSize = folderSize(app.cacheDir)
            val exportsSize = folderSize(File(app.filesDir, "exports"))
            val modelsSize = folderSize(File(app.filesDir, "ai_models"))
            _storageStats.value = StorageStats(cacheSize, exportsSize, modelsSize)
        }
    }

    fun importVideo(uri: Uri, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            _isImporting.value = true
            // Try persisting read permission for URIs opened with ACTION_OPEN_DOCUMENT
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val result = VideoMetadataExtractor.extract(app, uri)
            _isImporting.value = false
            result.fold(
                onSuccess = { meta ->
                    _selectedVideo.value = meta
                    val currentSettings = settings.value
                    _enhancementConfig.value = _enhancementConfig.value.copy(
                        outputResolution = currentSettings.defaultResolution,
                        qualityPreset = currentSettings.defaultQuality,
                        preferHardwareAcceleration = currentSettings.hardwareAcceleration
                    )
                    // Create a draft project entry in Room immediately
                    val id = projectRepo.insert(
                        VideoProjectEntity(
                            title = meta.displayName.substringBeforeLast('.').ifBlank { "Untitled Video" },
                            sourceUri = meta.uriString,
                            thumbnailPath = meta.thumbnailPath,
                            sourceWidth = meta.displayWidth,
                            sourceHeight = meta.displayHeight,
                            durationMs = meta.durationMs,
                            sourceFps = meta.frameRate,
                            sourceSizeBytes = meta.fileSizeBytes,
                            containerFormat = meta.containerFormat,
                            presetSummary = _enhancementConfig.value.summaryTags().joinToString(" · "),
                            engineBackend = _enhancementConfig.value.engineBackend.shortLabel,
                            status = ProcessingStatus.DRAFT.name
                        )
                    )
                    _activeProjectId.value = id
                    _processingProgress.value = ProcessingProgress(projectId = id)
                    refreshTelemetry()
                    refreshStorageStats()
                    onReady()
                },
                onFailure = { error ->
                    _userMessage.value = error.message
                        ?: "Could not read video stream. Ensure the file format is supported."
                }
            )
        }
    }

    fun openProject(project: VideoProjectEntity, onOpened: () -> Unit = {}) {
        _activeProjectId.value = project.id
        _selectedVideo.value = VideoMetadata(
            uriString = project.sourceUri,
            displayName = project.title,
            durationMs = project.durationMs,
            width = project.sourceWidth,
            height = project.sourceHeight,
            rotationDegrees = 0,
            frameRate = project.sourceFps,
            fileSizeBytes = project.sourceSizeBytes,
            mimeType = "video/${project.containerFormat.lowercase()}",
            containerFormat = project.containerFormat,
            videoCodec = "Source",
            hasAudio = true,
            audioCodec = "AAC",
            thumbnailPath = project.thumbnailPath
        )
        _processingProgress.value = ProcessingProgress(
            projectId = project.id,
            status = runCatching { ProcessingStatus.valueOf(project.status) }
                .getOrDefault(ProcessingStatus.DRAFT),
            progressFraction = project.progressPercent / 100f,
            outputPath = project.outputPath,
            errorMessage = project.errorMessage
        )
        onOpened()
    }

    fun applyUpscalePreset(preset: UpscalePreset) {
        _enhancementConfig.value = _enhancementConfig.value.copy(
            upscalePreset = preset,
            outputResolution = preset.targetResolution,
            sharpenStrength = preset.defaultSharpen,
            denoiseStrength = preset.defaultDenoise
        )
    }

    fun updateConfig(transform: (EnhancementConfig) -> EnhancementConfig) {
        _enhancementConfig.value = transform(_enhancementConfig.value)
    }

    fun startProcessing() {
        val video = _selectedVideo.value
        if (video == null) {
            _userMessage.value = "Import a video before rendering."
            return
        }
        val config = _enhancementConfig.value

        // Enforce transparent honest behavior for unavailable neural/cloud engines
        if (config.engineBackend == EngineBackend.CLOUD_GPU &&
            !cloudClient.isConfigured(settings.value.cloudEndpointUrl)
        ) {
            _userMessage.value = "Cloud GPU endpoint is not configured. Set a live HTTPS URL in Settings."
            return
        }
        if (config.engineBackend == EngineBackend.CUSTOM_TFLITE && _installedModel.value == null) {
            _userMessage.value = "No .tflite model loaded. Import one in Settings or switch to GPU Shader Engine."
            return
        }
        if (config.engineBackend == EngineBackend.CLOUD_GPU) {
            _userMessage.value = "Remote Cloud GPU job submission requires matching backend API. Switching tip: GPU Shader Engine runs directly on-device."
            return
        }

        // Refresh device thermal & RAM check
        val currentTelemetry = DeviceCapabilities.inspect(app)
        _telemetry.value = currentTelemetry
        if (settings.value.thermalThrottleGuard && currentTelemetry.isThermalThrottling) {
            _userMessage.value = "Thermal warning: device is hot (${currentTelemetry.thermalStatusLabel}). Rendering will proceed cautiously."
        }

        viewModelScope.launch {
            val existingId = _activeProjectId.value
            val projectId = if (existingId != null) {
                val existing = projectRepo.getById(existingId)
                if (existing != null) {
                    projectRepo.update(
                        existing.copy(
                            presetSummary = config.summaryTags().joinToString(" · "),
                            engineBackend = config.engineBackend.shortLabel,
                            status = ProcessingStatus.QUEUED.name,
                            progressPercent = 0,
                            errorMessage = null,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    existing.id
                } else createNewProject(video, config)
            } else {
                createNewProject(video, config)
            }
            _activeProjectId.value = projectId

            val inputData = workDataOf(
                VideoProcessingWorker.KEY_PROJECT_ID to projectId,
                VideoProcessingWorker.KEY_INPUT_URI to video.uriString,
                VideoProcessingWorker.KEY_UPSCALE_PRESET to config.upscalePreset.name,
                VideoProcessingWorker.KEY_OUTPUT_RESOLUTION to config.outputResolution.name,
                VideoProcessingWorker.KEY_DENOISE to config.denoiseStrength,
                VideoProcessingWorker.KEY_SHARPEN to config.sharpenStrength,
                VideoProcessingWorker.KEY_FACE_ENHANCE to config.faceEnhancementStrength,
                VideoProcessingWorker.KEY_TARGET_FPS to config.targetFrameRate.name,
                VideoProcessingWorker.KEY_BRIGHTNESS to config.brightness,
                VideoProcessingWorker.KEY_CONTRAST to config.contrast,
                VideoProcessingWorker.KEY_SATURATION to config.saturation,
                VideoProcessingWorker.KEY_WHITE_BALANCE to config.whiteBalance,
                VideoProcessingWorker.KEY_OUTPUT_CODEC to config.outputCodec.name,
                VideoProcessingWorker.KEY_QUALITY_PRESET to config.qualityPreset.name,
                VideoProcessingWorker.KEY_BITRATE_MBPS to (config.customBitrateMbps ?: 0),
                VideoProcessingWorker.KEY_PREFER_HW to config.preferHardwareAcceleration,
                VideoProcessingWorker.KEY_ENGINE_BACKEND to config.engineBackend.name
            )

            val request = OneTimeWorkRequestBuilder<VideoProcessingWorker>()
                .setInputData(inputData)
                .addTag(WORK_TAG_ENHANCE)
                .build()

            activeWorkId = request.id
            _processingProgress.value = ProcessingProgress(
                workId = request.id.toString(),
                projectId = projectId,
                status = ProcessingStatus.QUEUED,
                stageLabel = "Queued for GPU processing..."
            )

            workManager.enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
            observeWork(request.id)
        }
    }

    private suspend fun createNewProject(video: VideoMetadata, config: EnhancementConfig): Long {
        return projectRepo.insert(
            VideoProjectEntity(
                title = video.displayName.substringBeforeLast('.').ifBlank { "Untitled Video" },
                sourceUri = video.uriString,
                thumbnailPath = video.thumbnailPath,
                sourceWidth = video.displayWidth,
                sourceHeight = video.displayHeight,
                durationMs = video.durationMs,
                sourceFps = video.frameRate,
                sourceSizeBytes = video.fileSizeBytes,
                containerFormat = video.containerFormat,
                presetSummary = config.summaryTags().joinToString(" · "),
                engineBackend = config.engineBackend.shortLabel,
                status = ProcessingStatus.QUEUED.name
            )
        )
    }

    fun cancelProcessing() {
        val id = activeWorkId
        if (id != null) {
            workManager.cancelWorkById(id)
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
        _processingProgress.value = _processingProgress.value.copy(
            status = ProcessingStatus.CANCELLED,
            stageLabel = "Render cancelled"
        )
    }

    private fun observeExistingProcessingWork() {
        viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME).collect { list ->
                val info = list.firstOrNull() ?: return@collect
                activeWorkId = info.id
                applyWorkInfo(info)
            }
        }
    }

    private fun observeWork(workId: UUID) {
        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workId).collect { info ->
                if (info != null) applyWorkInfo(info)
            }
        }
    }

    private fun applyWorkInfo(info: WorkInfo) {
        val prog = info.progress
        val out = info.outputData
        val projectId = out.getLong(VideoProcessingWorker.KEY_PROJECT_ID, 0L)
            .takeIf { it > 0L }
            ?: prog.getLong(VideoProcessingWorker.KEY_PROJECT_ID, _activeProjectId.value ?: 0L)

        when (info.state) {
            WorkInfo.State.ENQUEUED -> {
                _processingProgress.value = _processingProgress.value.copy(
                    workId = info.id.toString(),
                    projectId = projectId,
                    status = ProcessingStatus.QUEUED,
                    stageLabel = "Waiting for hardware codec..."
                )
            }
            WorkInfo.State.RUNNING -> {
                _processingProgress.value = ProcessingProgress(
                    workId = info.id.toString(),
                    projectId = projectId,
                    status = ProcessingStatus.PROCESSING,
                    progressFraction = prog.getFloat(VideoProcessingWorker.KEY_PROGRESS_FRACTION, 0f),
                    framesProcessed = prog.getInt(VideoProcessingWorker.KEY_FRAMES_PROCESSED, 0),
                    estimatedTotalFrames = prog.getInt(VideoProcessingWorker.KEY_ESTIMATED_FRAMES, 0),
                    processingFps = prog.getFloat(VideoProcessingWorker.KEY_PROCESSING_FPS, 0f),
                    etaSeconds = prog.getLong(VideoProcessingWorker.KEY_ETA_SECONDS, 0L),
                    stageLabel = prog.getString(VideoProcessingWorker.KEY_STAGE_LABEL) ?: "Processing video..."
                )
            }
            WorkInfo.State.SUCCEEDED -> {
                val outPath = out.getString(VideoProcessingWorker.KEY_OUTPUT_PATH)
                _processingProgress.value = ProcessingProgress(
                    workId = info.id.toString(),
                    projectId = projectId,
                    status = ProcessingStatus.COMPLETED,
                    progressFraction = 1f,
                    framesProcessed = out.getInt(VideoProcessingWorker.KEY_FRAMES_PROCESSED, 0),
                    stageLabel = "Export complete",
                    outputPath = outPath
                )
                refreshStorageStats()
            }
            WorkInfo.State.FAILED -> {
                _processingProgress.value = _processingProgress.value.copy(
                    workId = info.id.toString(),
                    projectId = projectId,
                    status = ProcessingStatus.FAILED,
                    errorMessage = out.getString(VideoProcessingWorker.KEY_ERROR) ?: "Processing failed.",
                    stageLabel = "Render failed"
                )
            }
            WorkInfo.State.CANCELLED -> {
                _processingProgress.value = _processingProgress.value.copy(
                    workId = info.id.toString(),
                    projectId = projectId,
                    status = ProcessingStatus.CANCELLED,
                    stageLabel = "Cancelled"
                )
            }
            else -> Unit
        }
    }

    fun deleteProject(project: VideoProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            project.outputPath?.let { runCatching { File(it).delete() } }
            project.thumbnailPath?.let { runCatching { File(it).delete() } }
            projectRepo.delete(project.id)
            refreshStorageStats()
        }
    }

    fun saveExportToUri(sourcePath: String, destinationUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(sourcePath)
                    require(src.exists()) { "Exported video file no longer exists." }
                    app.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        FileInputStream(src).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: error("Unable to open destination folder for writing.")
                }
            }
            _userMessage.value = result.fold(
                onSuccess = { "Video saved to your selected folder." },
                onFailure = { "Save failed: ${it.message}" }
            )
        }
    }

    fun shareExport(context: Context, path: String) {
        runCatching {
            val file = File(path)
            require(file.exists()) { "Exported video file not found." }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Enhanced Video"))
        }.onFailure {
            _userMessage.value = "Could not share video: ${it.message}"
        }
    }

    // --- Settings Actions ---
    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDarkTheme(enabled) }
    fun setDefaultResolution(res: OutputResolution) = viewModelScope.launch { settingsRepo.setDefaultResolution(res) }
    fun setDefaultQuality(q: QualityPreset) = viewModelScope.launch { settingsRepo.setDefaultQuality(q) }
    fun setHardwareAcceleration(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setHardwareAcceleration(enabled)
        _enhancementConfig.value = _enhancementConfig.value.copy(preferHardwareAcceleration = enabled)
    }
    fun setThermalGuard(enabled: Boolean) = viewModelScope.launch { settingsRepo.setThermalThrottleGuard(enabled) }
    fun setCloudEndpoint(url: String) = viewModelScope.launch {
        settingsRepo.setCloudEndpointUrl(url)
        _cloudTestResult.value = null
    }

    fun testCloudEndpoint(url: String) {
        viewModelScope.launch {
            _isTestingCloud.value = true
            _cloudTestResult.value = null
            val res = cloudClient.checkHealth(url)
            _isTestingCloud.value = false
            _cloudTestResult.value = res.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message}" }
            )
        }
    }

    fun importAiModel(uri: Uri) {
        viewModelScope.launch {
            val res = AiModelManager.importTfliteModel(app, uri)
            res.fold(
                onSuccess = { model ->
                    settingsRepo.setCustomModel(model.filePath, model.fileName)
                    _installedModel.value = model
                    _userMessage.value = "Loaded model: ${model.fileName}"
                    refreshStorageStats()
                },
                onFailure = { err ->
                    _userMessage.value = err.message ?: "Failed to import model."
                }
            )
        }
    }

    fun removeAiModel() {
        viewModelScope.launch {
            val current = _installedModel.value
            if (current != null) AiModelManager.removeModel(current.filePath)
            settingsRepo.clearCustomModel()
            _installedModel.value = null
            if (_enhancementConfig.value.engineBackend == EngineBackend.CUSTOM_TFLITE) {
                _enhancementConfig.value = _enhancementConfig.value.copy(engineBackend = EngineBackend.GPU_SHADER)
            }
            refreshStorageStats()
            _userMessage.value = "Custom AI model removed."
        }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            refreshStorageStats()
            _userMessage.value = "Thumbnail & temporary cache cleared."
        }
    }

    fun clearExports() {
        viewModelScope.launch(Dispatchers.IO) {
            File(app.filesDir, "exports").listFiles()?.forEach { it.deleteRecursively() }
            refreshStorageStats()
            _userMessage.value = "Exported files removed from app storage."
        }
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "topaz_video_enhance_work"
        const val WORK_TAG_ENHANCE = "topaz_enhance_tag"
    }
}
