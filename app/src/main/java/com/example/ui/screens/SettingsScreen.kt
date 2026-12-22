package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelInfo
import com.example.data.model.DeviceTelemetry
import com.example.data.model.OutputResolution
import com.example.data.model.QualityPreset
import com.example.data.model.formatBytes
import com.example.data.settings.AppSettings
import com.example.ui.components.SpecBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.TopazPrismLogo
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import com.example.ui.viewmodel.StorageStats

@Composable
fun SettingsScreen(
    settings: AppSettings,
    telemetry: DeviceTelemetry,
    installedModel: AiModelInfo?,
    storageStats: StorageStats,
    cloudTestResult: String?,
    isTestingCloud: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectDefaultResolution: (OutputResolution) -> Unit,
    onSelectDefaultQuality: (QualityPreset) -> Unit,
    onToggleHardwareAccel: (Boolean) -> Unit,
    onToggleThermalGuard: (Boolean) -> Unit,
    onImportModelClick: () -> Unit,
    onRemoveModelClick: () -> Unit,
    onSaveCloudEndpoint: (String) -> Unit,
    onTestCloudEndpoint: (String) -> Unit,
    onClearCache: () -> Unit,
    onClearExports: () -> Unit,
    modifier: Modifier = Modifier
) {
    var endpointDraft by remember(settings.cloudEndpointUrl) { mutableStateOf(settings.cloudEndpointUrl) }
    var showModelDocs by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Preferences, AI models, hardware codecs, and storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Appearance & Default Export
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Appearance & Export Defaults",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dark Cinema Theme", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Obsidian workspace recommended for color grading",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.darkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("settings_dark_theme_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Default Export Resolution", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            OutputResolution.HD_720P,
                            OutputResolution.FHD_1080P,
                            OutputResolution.QHD_1440P,
                            OutputResolution.UHD_4K
                        ).forEach { res ->
                            FilterChip(
                                selected = settings.defaultResolution == res,
                                onClick = { onSelectDefaultResolution(res) },
                                label = { Text(res.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet.copy(alpha = 0.25f),
                                    selectedLabelColor = ElectricVioletBright
                                )
                            )
                        }
                    }

                    Text("Default Processing Quality", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QualityPreset.entries.forEach { q ->
                            FilterChip(
                                selected = settings.defaultQuality == q,
                                onClick = { onSelectDefaultQuality(q) },
                                label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }
                }
            }
        }

        // Hardware & Performance
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = ElectricBlue)
                        Text("Hardware & Performance", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hardware Acceleration", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Primary encoder: ${telemetry.hardwareEncoderName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.hardwareAcceleration,
                            onCheckedChange = onToggleHardwareAccel
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Thermal Throttle Guard", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Alert when device temperature rises (${telemetry.thermalStatusLabel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.thermalThrottleGuard,
                            onCheckedChange = onToggleThermalGuard
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecBadge(
                            text = if (telemetry.supports4kHevc) "4K HEVC ✓" else "4K HEVC —",
                            accentColor = if (telemetry.supports4kHevc) StudioSuccess else StudioWarning
                        )
                        SpecBadge(
                            text = if (telemetry.supports4kAvc) "4K AVC ✓" else "4K AVC —",
                            accentColor = if (telemetry.supports4kAvc) StudioSuccess else StudioWarning
                        )
                        SpecBadge(
                            text = "RAM ${telemetry.totalRamMb} MB",
                            accentColor = ElectricCyan
                        )
                    }
                }
            }
        }

        // AI Model Integration (LiteRT / TFLite / ONNX)
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = ElectricVioletBright)
                        Text("AI Model Manager", style = MaterialTheme.typography.titleMedium)
                    }

                    if (installedModel != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SpecBadge(text = "MODEL IMPORTED · ${installedModel.runtime}", accentColor = StudioSuccess)
                            Text(installedModel.fileName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Size: ${formatBytes(installedModel.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onRemoveModelClick) {
                                Text("Remove Model", color = StudioError)
                            }
                        }
                    } else {
                        SpecBadge(text = "NO .TFLITE MODEL LOADED", accentColor = StudioWarning)
                        Text(
                            "The app currently runs its real-time Hardware GPU Shader Engine (OpenGL ES 2.0). Import a verified .tflite (TFL3 FlatBuffer) or .onnx model to attach custom neural weights.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = onImportModelClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_tflite_model_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import .tflite / .onnx Model")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showModelDocs = !showModelDocs }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Developer Integration Guide",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricBlue
                        )
                        Icon(
                            imageVector = if (showModelDocs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = ElectricBlue
                        )
                    }

                    AnimatedVisibility(visible = showModelDocs) {
                        Text(
                            text = "1. Add LiteRT dependency: com.google.ai.edge.litert:litert:1.x (or onnxruntime-android).\n" +
                                "2. Export Real-ESRGAN-x2plus, Zero-DCE (low-light), or RIFE-lite to FP16 .tflite.\n" +
                                "3. In MediaCodecVideoProcessor, route decoded frames through an offscreen ByteBuffer/ImageReader into your Interpreter with GpuDelegate.\n" +
                                "4. Write the restored Bitmap/HardwareBuffer back into the encoder EGL surface.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Optional Cloud GPU Server
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val configured = settings.cloudEndpointUrl.startsWith("https://")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (configured) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (configured) ElectricBlue else StudioWarning
                        )
                        Text("Cloud GPU Processing (Optional)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Connect a compatible HTTPS backend (/health, /v1/enhance, /v1/jobs/{id}/download) for server-side Real-ESRGAN / RIFE inference.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = endpointDraft,
                        onValueChange = { endpointDraft = it },
                        label = { Text("HTTPS Server Base URL") },
                        placeholder = { Text("https://gpu.yourdomain.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveCloudEndpoint(endpointDraft) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save URL")
                        }
                        OutlinedButton(
                            onClick = {
                                onSaveCloudEndpoint(endpointDraft)
                                onTestCloudEndpoint(endpointDraft)
                            },
                            enabled = !isTestingCloud,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isTestingCloud) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Test Health")
                            }
                        }
                    }
                    if (!cloudTestResult.isNullOrBlank()) {
                        Text(
                            text = cloudTestResult,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cloudTestResult.startsWith("Connected")) StudioSuccess else StudioError
                        )
                    }
                }
            }
        }

        // Storage & Cache Management
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = ElectricCyan)
                        Text("Storage & Cache", style = MaterialTheme.typography.titleMedium)
                    }
                    StorageRow("Temporary Cache & Thumbnails", formatBytes(storageStats.cacheBytes))
                    StorageRow("App-Internal Video Exports", formatBytes(storageStats.exportsBytes))
                    StorageRow("Imported AI Models", formatBytes(storageStats.modelsBytes))
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearCache,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear Cache")
                        }
                        OutlinedButton(
                            onClick = onClearExports,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Exports", color = StudioError)
                        }
                    }
                }
            }
        }

        // About Section
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TopazPrismLogo(size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Topaz Mobile AI", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "Version 1.0 · Native Kotlin & Compose · Min API 26",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Hardware MediaCodec + OpenGL ES 2.0 frame-by-frame processing engine with WorkManager background exports and SAF zero-permission file access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageRow(label: String, sizeLabel: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(sizeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
