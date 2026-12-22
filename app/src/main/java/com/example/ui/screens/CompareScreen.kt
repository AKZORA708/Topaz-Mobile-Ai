package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.VideoProjectEntity
import com.example.data.model.EnhancementConfig
import com.example.data.model.ProcessingProgress
import com.example.data.model.VideoMetadata
import com.example.data.model.formatBytes
import com.example.ui.components.BeforeAfterVideoComparator
import com.example.ui.components.GradientActionButton
import com.example.ui.components.SpecBadge
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.StudioSuccess
import java.io.File
import java.util.Locale

@Composable
fun CompareScreen(
    video: VideoMetadata?,
    activeProject: VideoProjectEntity?,
    config: EnhancementConfig,
    progress: ProcessingProgress,
    onImportClick: () -> Unit,
    onGoToEnhance: () -> Unit,
    onSaveExport: (String) -> Unit,
    onShareExport: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val renderedPath = progress.outputPath?.takeIf { File(it).exists() }
        ?: activeProject?.outputPath?.takeIf { File(it).exists() }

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
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Before / After Compare",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Import a video or open a completed project from History to drag the interactive comparison slider.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    GradientActionButton(
                        text = "Import Video",
                        icon = Icons.Rounded.UploadFile,
                        onClick = onImportClick
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Before & After",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (renderedPath != null) {
                        "Drag the slider to compare the raw source against your GPU-rendered export."
                    } else {
                        "Showing live color filter preview. Render the video in Enhance Studio for full pixel-level upscaling comparison."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Interactive Synchronized Before/After Video Slider
        item {
            BeforeAfterVideoComparator(
                originalUriString = video.uriString,
                enhancedPathOrNull = renderedPath,
                configPreview = config
            )
        }

        // Side-by-Side Technical Comparison Table
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stream Comparison",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SpecBadge(
                            text = if (renderedPath != null) "RENDERED" else "TARGET PREVIEW",
                            accentColor = if (renderedPath != null) StudioSuccess else ElectricVioletBright
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ComparisonRow(
                        metric = "Resolution",
                        before = video.resolutionLabel,
                        after = if (activeProject != null && activeProject.outputWidth > 0) {
                            "${activeProject.outputWidth}×${activeProject.outputHeight}"
                        } else config.outputResolution.label
                    )
                    ComparisonRow(
                        metric = "Frame Rate",
                        before = video.fpsLabel,
                        after = if (activeProject != null && activeProject.outputFps > 0f) {
                            String.format(Locale.US, "%.1f fps", activeProject.outputFps)
                        } else config.targetFrameRate.label
                    )
                    ComparisonRow(
                        metric = "File Size",
                        before = video.fileSizeLabel,
                        after = if (renderedPath != null) {
                            formatBytes(File(renderedPath).length())
                        } else "Pending render"
                    )
                    ComparisonRow(
                        metric = "Codec",
                        before = video.videoCodec,
                        after = config.outputCodec.label
                    )
                    ComparisonRow(
                        metric = "Enhancements",
                        before = "Raw Source",
                        after = config.summaryTags().joinToString(" · ")
                    )
                }
            }
        }

        // Export / Save / Share Action Buttons
        item {
            if (renderedPath != null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientActionButton(
                        text = "Save to Folder",
                        icon = Icons.Rounded.Download,
                        onClick = { onSaveExport(renderedPath) },
                        modifier = Modifier.testTag("compare_save_button")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onShareExport(renderedPath) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = onGoToEnhance,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-Edit")
                        }
                    }
                }
            } else {
                GradientActionButton(
                    text = "Open Studio to Render Export",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = onGoToEnhance,
                    modifier = Modifier.testTag("compare_render_cta")
                )
            }
        }
    }
}

@Composable
private fun ComparisonRow(metric: String, before: String, after: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = metric,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.32f)
        )
        Text(
            text = before,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.30f)
        )
        Text(
            text = after,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ElectricCyan,
            modifier = Modifier.weight(0.38f)
        )
    }
}
