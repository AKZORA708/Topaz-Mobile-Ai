package com.example.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.model.EnhancementConfig
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private class HorizontalSplitClipShape(private val splitFraction: Float) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val x = (size.width * splitFraction).coerceIn(0f, size.width)
        return Outline.Rectangle(androidx.compose.ui.geometry.Rect(x, 0f, size.width, size.height))
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StudioVideoPlayer(
    uriString: String,
    modifier: Modifier = Modifier,
    configPreview: EnhancementConfig? = null,
    aspectRatio: Float = 16f / 9f
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }

    val exoPlayer = remember(uriString) {
        ExoPlayer.Builder(context).build().apply {
            val uri = if (uriString.startsWith("/")) Uri.fromFile(File(uriString)) else Uri.parse(uriString)
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(1L)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (isPlaying) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(1L)
            delay(150L)
        }
    }

    val colorEffectModifier = if (configPreview != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val androidMatrix = remember(
            configPreview.brightness,
            configPreview.contrast,
            configPreview.saturation,
            configPreview.whiteBalance
        ) {
            buildColorMatrix(configPreview)
        }
        Modifier.graphicsLayer {
            renderEffect = RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(androidMatrix)
            ).asComposeRenderEffect()
        }
    } else Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clipToBounds()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(colorEffectModifier)
            )
            if (configPreview != null) {
                SpecBadge(
                    text = "LIVE PREVIEW",
                    accentColor = Color.White,
                    backgroundColor = ElectricViolet.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
            }
        }

        // Compact Pro Transport Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                modifier = Modifier.testTag("player_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause video",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = formatTimeMs(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Slider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac ->
                    val target = (frac * durationMs).toLong()
                    positionMs = target
                    exoPlayer.seekTo(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = ElectricBlue,
                    activeTrackColor = ElectricViolet
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )

            Text(
                text = formatTimeMs(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            IconButton(
                onClick = {
                    isMuted = !isMuted
                    exoPlayer.volume = if (isMuted) 0f else 1f
                }
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute video" else "Mute video",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun BeforeAfterVideoComparator(
    originalUriString: String,
    enhancedPathOrNull: String?,
    configPreview: EnhancementConfig,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }

    val hasRenderedFile = !enhancedPathOrNull.isNullOrBlank() && File(enhancedPathOrNull).exists()

    val originalPlayer = remember(originalUriString) {
        ExoPlayer.Builder(context).build().apply {
            val uri = if (originalUriString.startsWith("/")) Uri.fromFile(File(originalUriString)) else Uri.parse(originalUriString)
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
        }
    }

    val enhancedPlayer = remember(originalUriString, enhancedPathOrNull) {
        ExoPlayer.Builder(context).build().apply {
            val targetUri = if (hasRenderedFile) {
                Uri.fromFile(File(enhancedPathOrNull!!))
            } else {
                if (originalUriString.startsWith("/")) Uri.fromFile(File(originalUriString)) else Uri.parse(originalUriString)
            }
            setMediaItem(MediaItem.fromUri(targetUri))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f // Keep audio from original player to prevent double echo
            prepare()
        }
    }

    DisposableEffect(originalPlayer, enhancedPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = originalPlayer.duration.coerceAtLeast(1L)
                }
            }
        }
        originalPlayer.addListener(listener)
        onDispose {
            originalPlayer.removeListener(listener)
            originalPlayer.release()
            enhancedPlayer.release()
        }
    }

    LaunchedEffect(originalPlayer, enhancedPlayer, isPlaying) {
        while (isPlaying) {
            val pos = originalPlayer.currentPosition.coerceAtLeast(0L)
            positionMs = pos
            durationMs = originalPlayer.duration.coerceAtLeast(1L)
            // Keep both players tightly synchronized within 80ms drift
            if (kotlin.math.abs(enhancedPlayer.currentPosition - pos) > 80L) {
                enhancedPlayer.seekTo(pos)
            }
            delay(120L)
        }
    }

    val previewFilterModifier = if (!hasRenderedFile && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val matrix = remember(
            configPreview.brightness,
            configPreview.contrast,
            configPreview.saturation,
            configPreview.whiteBalance
        ) { buildColorMatrix(configPreview) }
        Modifier.graphicsLayer {
            renderEffect = RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(matrix)
            ).asComposeRenderEffect()
        }
    } else Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clipToBounds()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                    }
                }
                .semantics { contentDescription = "Before and After comparison divider" }
                .testTag("before_after_viewport")
        ) {
            val maxWpx = with(LocalDensity.current) { maxWidth.toPx() }

            // Base Layer: ORIGINAL
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { view ->
                    if (view.player !== originalPlayer) view.player = originalPlayer
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top Clipped Layer: ENHANCED (Right side of slider)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = true
                        shape = HorizontalSplitClipShape(splitFraction)
                    }
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { view ->
                        if (view.player !== enhancedPlayer) view.player = enhancedPlayer
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(previewFilterModifier)
                )
            }

            // Corner Badges
            SpecBadge(
                text = "BEFORE",
                accentColor = Color.White,
                backgroundColor = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
            SpecBadge(
                text = if (hasRenderedFile) "AFTER · RENDERED" else "AFTER · LIVE FILTER",
                accentColor = Color.White,
                backgroundColor = ElectricViolet.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            )

            // Draggable Vertical Divider Line + Handle
            val lineOffsetPx = (maxWpx * splitFraction).roundToInt()
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .offset { IntOffset(lineOffsetPx - 1, 0) }
                    .background(Color.White.copy(alpha = 0.92f))
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(lineOffsetPx - with(this) { 20.dp.roundToPx() }, 0) }
                    .size(40.dp),
                shape = CircleShape,
                color = ElectricViolet,
                shadowElevation = 6.dp
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CompareArrows,
                        contentDescription = "Drag to compare before and after",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Transport Controls + Seekbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (originalPlayer.isPlaying) {
                        originalPlayer.pause()
                        enhancedPlayer.pause()
                    } else {
                        enhancedPlayer.seekTo(originalPlayer.currentPosition)
                        originalPlayer.play()
                        enhancedPlayer.play()
                    }
                },
                modifier = Modifier.testTag("compare_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause comparison",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = {
                    originalPlayer.seekTo(0L)
                    enhancedPlayer.seekTo(0L)
                    positionMs = 0L
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = "Restart comparison",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Slider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac ->
                    val target = (frac * durationMs).toLong()
                    positionMs = target
                    originalPlayer.seekTo(target)
                    enhancedPlayer.seekTo(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = ElectricBlue,
                    activeTrackColor = ElectricViolet
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )

            Text(
                text = "${(splitFraction * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    }
}

private fun buildColorMatrix(config: EnhancementConfig): ColorMatrix {
    val result = ColorMatrix()

    // 1. Saturation
    val satMatrix = ColorMatrix().apply { setSaturation(config.saturation.coerceIn(0f, 1.8f)) }
    result.postConcat(satMatrix)

    // 2. Contrast & Brightness
    val c = config.contrast.coerceIn(0.5f, 1.6f)
    val b = config.brightness.coerceIn(-0.5f, 0.5f) * 255f
    val translate = (-0.5f * c + 0.5f) * 255f + b
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, translate,
            0f, c, 0f, 0f, translate,
            0f, 0f, c, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    result.postConcat(contrastMatrix)

    // 3. White Balance (warm/cool)
    val wb = config.whiteBalance.coerceIn(-0.5f, 0.5f) * 42f
    val wbMatrix = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, wb,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, -wb,
            0f, 0f, 0f, 1f, 0f
        )
    )
    result.postConcat(wbMatrix)

    return result
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}
