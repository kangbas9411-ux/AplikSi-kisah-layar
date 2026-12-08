package com.example.ui.components

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.OverlayFontOption
import com.example.model.VideoTextOverlay
import com.example.ui.theme.CinzelDisplayFont
import com.example.ui.theme.JakartaSansFont
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.OswaldFont
import com.example.ui.theme.PacificoFont
import com.example.ui.theme.PlayfairFont
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@Composable
fun Mp4PreviewPlayer(
    mp4File: File,
    modifier: Modifier = Modifier,
    textOverlay: VideoTextOverlay? = null,
    isTextEditingActive: Boolean = false,
    onTextOverlayTransform: (dxFraction: Float, dyFraction: Float, zoomFactor: Float) -> Unit = { _, _, _ -> },
) {
    var mediaPlayer by remember(mp4File.absolutePath) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(mp4File.absolutePath) { mutableStateOf(false) }
    var isPlaying by remember(mp4File.absolutePath) { mutableStateOf(false) }
    var durationMs by remember(mp4File.absolutePath) { mutableIntStateOf(0) }
    var positionMs by remember(mp4File.absolutePath) { mutableIntStateOf(0) }
    var videoRatio by remember(mp4File.absolutePath) { mutableFloatStateOf(16f / 9f) }
    var activeSurface by remember(mp4File.absolutePath) { mutableStateOf<Surface?>(null) }

    // Poll playback position smoothly while playing
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        while (isPlaying && isPrepared) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    positionMs = mp.currentPosition
                    if (!mp.isPlaying && positionMs >= (durationMs - 150).coerceAtLeast(0)) {
                        isPlaying = false
                    }
                }
            }
            delay(120L)
        }
    }

    DisposableEffect(mp4File.absolutePath) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            activeSurface?.release()
            activeSurface = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val frameModifier = if (videoRatio < 1f) {
            Modifier
                .heightIn(max = 360.dp)
                .aspectRatio(videoRatio)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(videoRatio)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = frameModifier
                    .clickable(enabled = isPrepared) {
                        val mp = mediaPlayer ?: return@clickable
                        if (isPlaying) {
                            mp.pause()
                            isPlaying = false
                        } else {
                            if (positionMs >= durationMs - 200) {
                                mp.seekTo(0)
                            }
                            mp.start()
                            isPlaying = true
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                    val surface = Surface(st)
                                    activeSurface = surface
                                    val mp = MediaPlayer().apply {
                                        setDataSource(mp4File.absolutePath)
                                        setSurface(surface)
                                        setOnVideoSizeChangedListener { _, vw, vh ->
                                            if (vw > 0 && vh > 0) {
                                                videoRatio = (vw.toFloat() / vh.toFloat()).coerceIn(0.45f, 2.2f)
                                            }
                                        }
                                        setOnPreparedListener { preparedMp ->
                                            isPrepared = true
                                            durationMs = preparedMp.duration.coerceAtLeast(1000)
                                            if (preparedMp.videoWidth > 0 && preparedMp.videoHeight > 0) {
                                                videoRatio = (preparedMp.videoWidth.toFloat() / preparedMp.videoHeight.toFloat())
                                                    .coerceIn(0.45f, 2.2f)
                                            }
                                            preparedMp.seekTo(120)
                                            positionMs = 120
                                        }
                                        setOnCompletionListener {
                                            isPlaying = false
                                            positionMs = durationMs
                                        }
                                        prepareAsync()
                                    }
                                    mediaPlayer = mp
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    runCatching {
                                        mediaPlayer?.stop()
                                        mediaPlayer?.release()
                                    }
                                    mediaPlayer = null
                                    activeSurface?.release()
                                    activeSurface = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                    },
                    update = { textureView ->
                        val currentPath = mp4File.absolutePath
                        if (textureView.tag != currentPath) {
                            textureView.tag = currentPath
                            val surface = activeSurface
                            if (surface != null) {
                                runCatching {
                                    mediaPlayer?.stop()
                                    mediaPlayer?.release()
                                }
                                isPrepared = false
                                isPlaying = false
                                positionMs = 0
                                val mp = MediaPlayer().apply {
                                    setDataSource(currentPath)
                                    setSurface(surface)
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        if (vw > 0 && vh > 0) {
                                            videoRatio = (vw.toFloat() / vh.toFloat()).coerceIn(0.45f, 2.2f)
                                        }
                                    }
                                    setOnPreparedListener { preparedMp ->
                                        isPrepared = true
                                        durationMs = preparedMp.duration.coerceAtLeast(1000)
                                        if (preparedMp.videoWidth > 0 && preparedMp.videoHeight > 0) {
                                            videoRatio = (preparedMp.videoWidth.toFloat() / preparedMp.videoHeight.toFloat())
                                                .coerceIn(0.45f, 2.2f)
                                        }
                                        preparedMp.seekTo(120)
                                        positionMs = 120
                                    }
                                    setOnCompletionListener {
                                        isPlaying = false
                                        positionMs = durationMs
                                    }
                                    prepareAsync()
                                }
                                mediaPlayer = mp
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Center Play/Pause overlay button when paused
                if (!isPlaying) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (positionMs >= durationMs - 200 && durationMs > 0) {
                                    Icons.Filled.Replay
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription = "Putar video MP4",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }

                // Live interactive Draggable & Pinch-Zoomable Text Overlay Layer
                if (textOverlay != null && textOverlay.text.isNotBlank()) {
                    DraggableZoomableTextOverlayLayer(
                        overlay = textOverlay,
                        isEditing = isTextEditingActive,
                        onTransform = onTextOverlayTransform,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Player transport controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    val mp = mediaPlayer ?: return@IconButton
                    if (!isPrepared) return@IconButton
                    if (isPlaying) {
                        mp.pause()
                        isPlaying = false
                    } else {
                        if (positionMs >= durationMs - 200) {
                            mp.seekTo(0)
                        }
                        mp.start()
                        isPlaying = true
                    }
                },
                enabled = isPrepared,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("player_play_pause_button"),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda video" else "Putar video",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Slider(
                value = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f,
                onValueChange = { frac ->
                    if (isPrepared && durationMs > 0) {
                        val target = (frac * durationMs).toInt()
                        positionMs = target
                        mediaPlayer?.seekTo(target)
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.weight(1f),
            )

            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${formatDuration(positionMs.toLong())} / ${formatDuration(durationMs.toLong())}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun overlayFontFamily(font: OverlayFontOption): FontFamily = when (font) {
    OverlayFontOption.OSWALD -> OswaldFont
    OverlayFontOption.CINZEL -> CinzelDisplayFont
    OverlayFontOption.JAKARTA -> JakartaSansFont
    OverlayFontOption.PLAYFAIR -> PlayfairFont
    OverlayFontOption.PACIFICO -> PacificoFont
    OverlayFontOption.MONO -> JetBrainsMonoFont
}

@Composable
fun DraggableZoomableTextOverlayLayer(
    overlay: VideoTextOverlay,
    isEditing: Boolean,
    onTransform: (dxFraction: Float, dyFraction: Float, zoomFactor: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (overlay.text.isBlank()) return
    val latestOnTransform by rememberUpdatedState(onTransform)
    val textColor = remember(overlay.colorHex) {
        runCatching { Color(android.graphics.Color.parseColor(overlay.colorHex)) }.getOrDefault(Color.White)
    }
    val fontFamily = remember(overlay.font) { overlayFontFamily(overlay.font) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        var textBoxSize by remember { mutableStateOf(IntSize.Zero) }

        val centerPxX = containerW * overlay.offsetXFraction.coerceIn(0.08f, 0.92f)
        val centerPxY = containerH * overlay.offsetYFraction.coerceIn(0.08f, 0.92f)
        val topLeftX = (centerPxX - textBoxSize.width / 2f)
            .roundToInt()
            .coerceIn(0, (containerW - textBoxSize.width).roundToInt().coerceAtLeast(0))
        val topLeftY = (centerPxY - textBoxSize.height / 2f)
            .roundToInt()
            .coerceIn(0, (containerH - textBoxSize.height).roundToInt().coerceAtLeast(0))

        Box(
            modifier = Modifier
                .offset { IntOffset(topLeftX, topLeftY) }
                .onSizeChanged { textBoxSize = it }
                .pointerInput(containerW, containerH) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val dxFrac = pan.x / containerW
                        val dyFrac = pan.y / containerH
                        latestOnTransform(dxFrac, dyFrac, zoom)
                    }
                }
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (overlay.hasBoxBackdrop) {
                        Modifier.background(Color(0xAA0C1410))
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (isEditing) {
                        Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                    } else {
                        Modifier
                    }
                )
                .padding(
                    horizontal = (8f * overlay.scale.coerceIn(0.6f, 2.0f)).dp,
                    vertical = (4f * overlay.scale.coerceIn(0.6f, 2.0f)).dp,
                )
                .widthIn(max = maxWidth * 0.92f)
                .testTag("preview_draggable_text_overlay"),
        ) {
            Text(
                text = overlay.text,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = (13.5f * overlay.scale.coerceIn(0.5f, 3.0f)).coerceIn(8f, 44f).sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    shadow = if (!overlay.hasBoxBackdrop) {
                        Shadow(color = Color.Black, blurRadius = 6f)
                    } else {
                        null
                    },
                ),
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%02d:%02d", min, sec)
}
