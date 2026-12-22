package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.Deblur
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.VideoProjectEntity
import com.example.data.model.DeviceTelemetry
import com.example.data.model.ProcessingStatus
import com.example.data.model.UpscalePreset
import com.example.data.model.formatBytes
import com.example.ui.components.GradientActionButton
import com.example.ui.components.SpecBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.TopazPrismLogo
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.io.File

@Composable
fun HomeScreen(
    projects: List<VideoProjectEntity>,
    telemetry: DeviceTelemetry,
    isImporting: Boolean,
    onImportClick: () -> Unit,
    onSelectUpscalePreset: (UpscalePreset) -> Unit,
    onOpenEnhanceModule: () -> Unit,
    onOpenProject: (VideoProjectEntity) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TopazPrismLogo(size = 40.dp)
                    Column {
                        Text(
                            text = "Topaz Mobile AI",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "VIDEO ENHANCEMENT STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Open Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Cinematic Hero Banner + Primary Import CTA
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(248.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(ElectricViolet.copy(alpha = 0.6f), ElectricBlue.copy(alpha = 0.35f))
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_studio),
                    contentDescription = "Cinematic studio preview frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Deep obsidian cinematic scrim for crisp typography contrast
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xF009090D),
                                    Color(0xB809090D),
                                    Color(0x4509090D)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xD909090D)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecBadge(
                            text = if (telemetry.supports4kHevc || telemetry.supports4kAvc) "4K READY" else "1080P READY",
                            accentColor = ElectricCyan,
                            backgroundColor = Color(0xCC0C2233)
                        )
                        SpecBadge(
                            text = "GPU SHADER",
                            accentColor = ElectricVioletBright,
                            backgroundColor = Color(0xCC1E1438)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Restore & Upscale\nEvery Frame",
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Hardware MediaCodec + OpenGL pipeline supporting MP4, MOV, MKV & AVI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC8CFE2)
                        )
                        Spacer(Modifier.height(4.dp))
                        if (isImporting) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xCC181A26),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricBlue
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Inspecting video stream...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        } else {
                            GradientActionButton(
                                text = "Import Video",
                                icon = Icons.Rounded.UploadFile,
                                onClick = onImportClick,
                                modifier = Modifier.testTag("import_video_button")
                            )
                        }
                    }
                }
            }
        }

        // Live Device Telemetry Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryChip(
                    icon = Icons.Rounded.Memory,
                    label = "RAM FREE",
                    value = "${telemetry.availableRamMb} MB",
                    accent = if (telemetry.isLowMemoryDevice) StudioWarning else ElectricBlue,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    icon = Icons.Rounded.Thermostat,
                    label = "THERMAL",
                    value = telemetry.thermalStatusLabel,
                    accent = if (telemetry.isThermalThrottling) StudioWarning else StudioSuccess,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = "BATTERY",
                    value = "${telemetry.batteryPercent}%",
                    accent = ElectricVioletBright,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // AI Enhancement Suite Showcase Banner
        item {
            StudioSectionHeader(
                title = "AI Enhancement Suite",
                subtitle = "Real-time GPU shaders & pluggable LiteRT model slots",
                actionLabel = "Open Studio",
                onActionClick = onOpenEnhanceModule
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenEnhanceModule)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_enhance_banner),
                    contentDescription = "Optical enhancement hardware banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE609090D), Color(0x8809090D), Color(0x3309090D))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Optical Clarity Pipeline",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Upscale · Bilateral Denoise · Unsharp Mask · Color Grade",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCAD1E6)
                        )
                    }
                    Surface(
                        color = ElectricViolet,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open Enhancement Studio",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleQuickCard(
                        icon = Icons.Rounded.HighQuality,
                        title = "AI Upscaling",
                        subtitle = "Up to 4K UHD",
                        accent = ElectricVioletBright,
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleQuickCard(
                        icon = Icons.Rounded.BlurOff,
                        title = "AI Denoising",
                        subtitle = "Low-light clean",
                        accent = ElectricBlue,
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleQuickCard(
                        icon = Icons.Rounded.Deblur,
                        title = "Sharpening",
                        subtitle = "Halo-clamped",
                        accent = ElectricCyan,
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleQuickCard(
                        icon = Icons.Rounded.FaceRetouchingNatural,
                        title = "Face Clarity",
                        subtitle = "Skin-tone mask",
                        accent = Color(0xFFE879F9),
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleQuickCard(
                        icon = Icons.Rounded.Speed,
                        title = "Frame Rate",
                        subtitle = "24→30 · 30→60",
                        accent = StudioSuccess,
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleQuickCard(
                        icon = Icons.Rounded.Palette,
                        title = "Color Grade",
                        subtitle = "WB · Sat · Con",
                        accent = StudioWarning,
                        onClick = onOpenEnhanceModule,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Video Upscaling Presets
        item {
            StudioSectionHeader(
                title = "Video Upscaling Presets",
                subtitle = "Jump directly into a target resolution workflow"
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    listOf(UpscalePreset.SD_TO_HD, UpscalePreset.HD_TO_FHD, UpscalePreset.FHD_TO_4K)
                ) { preset ->
                    val supported = telemetry.isResolutionSupported(preset.targetResolution)
                    StudioCard(
                        onClick = { onSelectUpscalePreset(preset) },
                        modifier = Modifier.width(176.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (supported) ElectricBlue else StudioWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                SpecBadge(
                                    text = if (supported) "HW" else "FALLBACK",
                                    accentColor = if (supported) StudioSuccess else StudioWarning
                                )
                            }
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // Recent Projects
        item {
            StudioSectionHeader(
                title = "Recent Projects",
                subtitle = if (projects.isEmpty()) "Your imported clips appear here" else "${projects.size} saved in local library",
                actionLabel = if (projects.isNotEmpty()) "History" else null,
                onActionClick = onOpenHistory
            )
            Spacer(Modifier.height(10.dp))

            if (projects.isEmpty()) {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = ElectricVioletBright,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No videos imported yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap Import Video above to inspect codecs, preview enhancements, and export in HD or 4K.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(projects.take(6), key = { it.id }) { project ->
                        RecentProjectCard(
                            project = project,
                            onClick = { onOpenProject(project) }
                        )
                    }
                }
            }
        }

        // History Quick Link
        item {
            StudioCard(
                onClick = onOpenHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_history_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = ElectricBlue.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = ElectricBlue
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Processing History",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val completed = projects.count { it.status == ProcessingStatus.COMPLETED.name }
                        Text(
                            text = "$completed completed · ${projects.size} total projects",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModuleQuickCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StudioCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecentProjectCard(
    project: VideoProjectEntity,
    onClick: () -> Unit
) {
    val status = runCatching { ProcessingStatus.valueOf(project.status) }
        .getOrDefault(ProcessingStatus.DRAFT)
    StudioCard(
        onClick = onClick,
        modifier = Modifier.width(204.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            ) {
                val thumbFile = project.thumbnailPath?.let { File(it) }
                if (thumbFile != null && thumbFile.exists()) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = project.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoFile,
                            contentDescription = null,
                            tint = ElectricVioletBright,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                StatusPill(
                    status = status,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
                SpecBadge(
                    text = "${project.sourceWidth}×${project.sourceHeight}",
                    accentColor = Color.White,
                    backgroundColor = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.containerFormat} · ${formatBytes(project.sourceSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
