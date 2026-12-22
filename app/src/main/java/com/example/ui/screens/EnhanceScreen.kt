package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.GradientActionButton
import com.example.ui.components.SpecBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioVideoPlayer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.util.Locale

@Composable
fun EnhanceScreen(
    video: VideoMetadata?,
    config: EnhancementConfig,
    telemetry: DeviceTelemetry,
    progress: ProcessingProgress,
    installedModel: AiModelInfo?,
    cloudConfigured: Boolean,
    onImportClick: () -> Unit,
    onApplyPreset: (UpscalePreset) -> Unit,
    onUpdateConfig: ((EnhancementConfig) -> EnhancementConfig) -> Unit,
    onStartProcessing: () -> Unit,
    onCancelProcessing: () -> Unit,
    onOpenCompare: () -> Unit,
    onSaveOutput: (String) -> Unit,
    onShareOutput: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Upscale", "Restore", "Motion", "Color", "Export")

    if (video == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = ElectricVioletBright,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Enhancement Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Import an MP4, MOV, MKV, or AVI clip to inspect hardware stream metadata and run GPU enhancement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    GradientActionButton(
                        text = "Import Video",
                        icon = Icons.Rounded.UploadFile,
                        onClick = onImportClick,
                        modifier = Modifier.testTag("enhance_import_button")
                    )
                }
            }
        }
        return
    }

    val isBusy = progress.status == ProcessingStatus.PROCESSING || progress.status == ProcessingStatus.QUEUED

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Text(
                        text = "${video.containerFormat} · ${video.videoCodec} · Audio: ${if (video.hasAudio) video.audioCodec else "None"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onImportClick, enabled = !isBusy) {
                    Text("Change", color = ElectricBlue)
                }
            }
        }

        // Video Preview Player
        item {
            StudioVideoPlayer(
                uriString = video.uriString,
                configPreview = config
            )
        }

        // Real Video Metadata Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecBadge(text = "RES ${video.resolutionLabel}", accentColor = ElectricCyan)
                SpecBadge(text = video.fpsLabel, accentColor = ElectricVioletBright)
                SpecBadge(text = "DUR ${video.durationLabel}", accentColor = MaterialTheme.colorScheme.onSurface)
                SpecBadge(text = video.fileSizeLabel, accentColor = MaterialTheme.colorScheme.onSurface)
                SpecBadge(text = video.containerFormat, accentColor = ElectricBlue)
            }
        }

        // Live Real-Time Progress Card
        item {
            AnimatedVisibility(visible = isBusy || progress.status == ProcessingStatus.COMPLETED || progress.status == ProcessingStatus.FAILED) {
                ProcessingStatusCard(
                    progress = progress,
                    onCancel = onCancelProcessing,
                    onOpenCompare = onOpenCompare,
                    onSave = { path -> onSaveOutput(path) },
                    onShare = { path -> onShareOutput(path) }
                )
            }
        }

        // Processing Engine Selector (Transparent & Honest)
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Processing Engine",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EngineBackend.entries.forEach { engine ->
                            val selected = config.engineBackend == engine
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateConfig { it.copy(engineBackend = engine) } },
                                label = { Text(engine.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet.copy(alpha = 0.25f),
                                    selectedLabelColor = ElectricVioletBright
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val statusColor = when (config.engineBackend) {
                            EngineBackend.GPU_SHADER -> StudioSuccess
                            EngineBackend.CUSTOM_TFLITE -> if (installedModel != null) StudioSuccess else StudioWarning
                            EngineBackend.CLOUD_GPU -> if (cloudConfigured) ElectricBlue else StudioWarning
                        }
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 2.dp)
                        )
                        val note = when (config.engineBackend) {
                            EngineBackend.GPU_SHADER -> "Active on-device OpenGL ES 2.0 pipeline (bicubic-style resample, bilateral denoise, unsharp mask, skin-tone clarity & color grade)."
                            EngineBackend.CUSTOM_TFLITE -> if (installedModel != null) {
                                "Loaded: ${installedModel.fileName} (${installedModel.runtime}). Ready for custom inference wiring."
                            } else {
                                "No .tflite model imported yet. Load a compatible super-resolution model in Settings or use GPU Shader Engine."
                            }
                            EngineBackend.CLOUD_GPU -> if (cloudConfigured) {
                                "HTTPS endpoint configured. Requires matching /v1/enhance server API."
                            } else {
                                "Not configured. Add your HTTPS GPU server URL in Settings before submitting remote jobs."
                            }
                        }
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Enhancement Module Tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, title ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricBlue.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }
        }

        // Active Enhancement Panel
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (selectedTab) {
                        // UPSCALING
                        0 -> {
                            Text(
                                text = "AI Upscaling Presets",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                UpscalePreset.entries.forEach { preset ->
                                    val selected = config.upscalePreset == preset
                                    val supported = telemetry.isResolutionSupported(preset.targetResolution)
                                    Surface(
                                        onClick = { onApplyPreset(preset) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) ElectricViolet.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) ElectricViolet else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = preset.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = preset.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            SpecBadge(
                                                text = if (supported) "READY" else "1080P SAFE",
                                                accentColor = if (supported) StudioSuccess else StudioWarning
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // RESTORATION (Denoise, Sharpen, Face)
                        1 -> {
                            Text(
                                text = "Denoise, Sharpen & Face Clarity",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            EnhancementSlider(
                                label = "Edge-Preserving Denoise",
                                value = config.denoiseStrength,
                                displayValue = "${(config.denoiseStrength * 100).toInt()}%",
                                onValueChange = { v -> onUpdateConfig { it.copy(denoiseStrength = v) } },
                                hint = "Bilateral luma/chroma filter reduces low-light grain while keeping edges intact."
                            )
                            EnhancementSlider(
                                label = "Adaptive Sharpening",
                                value = config.sharpenStrength,
                                displayValue = "${(config.sharpenStrength * 100).toInt()}%",
                                onValueChange = { v -> onUpdateConfig { it.copy(sharpenStrength = v) } },
                                hint = "Halo-clamped unsharp mask restores crispness without ringing artifacts."
                            )
                            EnhancementSlider(
                                label = "Face & Skin-Tone Clarity",
                                value = config.faceEnhancementStrength,
                                displayValue = "${(config.faceEnhancementStrength * 100).toInt()}%",
                                onValueChange = { v -> onUpdateConfig { it.copy(faceEnhancementStrength = v) } },
                                hint = "YCbCr skin-region smoothing & midtone lift. Import a neural face model for full reconstruction."
                            )
                        }
                        // MOTION / FRAME RATE
                        2 -> {
                            Text(
                                text = "Frame Rate Conversion",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "On-device GPU pipeline resamples frame cadence cleanly (24→30, 30→60). True optical-flow neural interpolation requires a custom RIFE .tflite model or Cloud GPU backend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FrameRateTarget.entries.forEach { target ->
                                    FilterChip(
                                        selected = config.targetFrameRate == target,
                                        onClick = { onUpdateConfig { it.copy(targetFrameRate = target) } },
                                        label = { Text(target.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricViolet.copy(alpha = 0.25f),
                                            selectedLabelColor = ElectricVioletBright
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        // COLOR GRADING
                        3 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Color Enhancement",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(onClick = {
                                    onUpdateConfig {
                                        it.copy(brightness = 0f, contrast = 1f, saturation = 1f, whiteBalance = 0f)
                                    }
                                }) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                            EnhancementSlider(
                                label = "Brightness",
                                value = config.brightness,
                                valueRange = -0.4f..0.4f,
                                displayValue = String.format(Locale.US, "%+.2f", config.brightness),
                                onValueChange = { v -> onUpdateConfig { it.copy(brightness = v) } }
                            )
                            EnhancementSlider(
                                label = "Contrast",
                                value = config.contrast,
                                valueRange = 0.6f..1.5f,
                                displayValue = String.format(Locale.US, "%.2fx", config.contrast),
                                onValueChange = { v -> onUpdateConfig { it.copy(contrast = v) } }
                            )
                            EnhancementSlider(
                                label = "Saturation",
                                value = config.saturation,
                                valueRange = 0.0f..1.8f,
                                displayValue = "${(config.saturation * 100).toInt()}%",
                                onValueChange = { v -> onUpdateConfig { it.copy(saturation = v) } }
                            )
                            EnhancementSlider(
                                label = "White Balance",
                                value = config.whiteBalance,
                                valueRange = -0.5f..0.5f,
                                displayValue = if (config.whiteBalance > 0.02f) "Warm" else if (config.whiteBalance < -0.02f) "Cool" else "Neutral",
                                onValueChange = { v -> onUpdateConfig { it.copy(whiteBalance = v) } }
                            )
                        }
                        // EXPORT SETTINGS
                        4 -> {
                            Text(
                                text = "Export Configuration",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text("Output Resolution", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutputResolution.entries.forEach { res ->
                                    val supported = telemetry.isResolutionSupported(res)
                                    FilterChip(
                                        selected = config.outputResolution == res,
                                        onClick = { onUpdateConfig { it.copy(outputResolution = res) } },
                                        label = {
                                            Text(
                                                if (supported) res.label else "${res.label}*",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                            selectedLabelColor = ElectricCyan
                                        )
                                    )
                                }
                            }

                            Text("Codec & Format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutputCodec.entries.forEach { codec ->
                                    FilterChip(
                                        selected = config.outputCodec == codec,
                                        onClick = { onUpdateConfig { it.copy(outputCodec = codec) } },
                                        label = { Text(codec.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricViolet.copy(alpha = 0.25f),
                                            selectedLabelColor = ElectricVioletBright
                                        )
                                    )
                                }
                            }

                            Text("Quality Preset", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QualityPreset.entries.forEach { q ->
                                    FilterChip(
                                        selected = config.qualityPreset == q,
                                        onClick = { onUpdateConfig { it.copy(qualityPreset = q) } },
                                        label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                            selectedLabelColor = ElectricCyan
                                        )
                                    )
                                }
                            }

                            val effectiveMbps = config.effectiveBitrateBps(video.displayWidth, video.displayHeight) / 1_000_000
                            SpecBadge(
                                text = "EST. BITRATE: $effectiveMbps Mbps",
                                accentColor = ElectricCyan
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hardware Acceleration", style = MaterialTheme.typography.bodyLarge)
                                    Text("Use device MediaCodec GPU encoder", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = config.preferHardwareAcceleration,
                                    onCheckedChange = { checked ->
                                        onUpdateConfig { it.copy(preferHardwareAcceleration = checked) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCompare,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("open_compare_button")
                ) {
                    Icon(Icons.Rounded.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compare")
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (isBusy) {
                        Button(
                            onClick = onCancelProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("cancel_processing_button")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel Render")
                        }
                    } else {
                        GradientActionButton(
                            text = "Render Video",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = onStartProcessing,
                            modifier = Modifier.testTag("render_video_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnhancementSlider(
    label: String,
    value: Float,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    hint: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            SpecBadge(text = displayValue, accentColor = ElectricCyan)
        }
        Slider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = ElectricBlue,
                activeTrackColor = ElectricViolet
            )
        )
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProcessingStatusCard(
    progress: ProcessingProgress,
    onCancel: () -> Unit,
    onOpenCompare: () -> Unit,
    onSave: (String) -> Unit,
    onShare: (String) -> Unit
) {
    val accent = when (progress.status) {
        ProcessingStatus.COMPLETED -> StudioSuccess
        ProcessingStatus.FAILED -> StudioError
        else -> ElectricBlue
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when (progress.status) {
                            ProcessingStatus.COMPLETED -> Icons.Rounded.CheckCircle
                            ProcessingStatus.FAILED -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = progress.stageLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (progress.status == ProcessingStatus.PROCESSING) {
                    Text(
                        text = "${(progress.progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ElectricCyan
                    )
                }
            }

            if (progress.status == ProcessingStatus.PROCESSING || progress.status == ProcessingStatus.QUEUED) {
                if (progress.progressFraction > 0f) {
                    LinearProgressIndicator(
                        progress = { progress.progressFraction.coerceIn(0f, 1f) },
                        color = ElectricBlue,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        color = ElectricViolet,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Frames: ${progress.framesProcessed} / ${progress.estimatedTotalFrames.coerceAtLeast(progress.framesProcessed)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val speedText = if (progress.processingFps > 0f) {
                        String.format(Locale.US, "%.1f fps · ETA %ds", progress.processingFps, progress.etaSeconds)
                    } else "Starting..."
                    Text(
                        text = speedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (progress.status == ProcessingStatus.FAILED && !progress.errorMessage.isNullOrBlank()) {
                Text(
                    text = progress.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioError
                )
            }

            if (progress.status == ProcessingStatus.COMPLETED && !progress.outputPath.isNullOrBlank()) {
                val outPath = progress.outputPath
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCompare,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compare")
                    }
                    OutlinedButton(
                        onClick = { onSave(outPath) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = { onShare(outPath) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share enhanced video", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
