package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CaptionBoxStyleOption
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.RenderProgress
import com.example.model.SubtitleCue
import com.example.model.VideoProject
import com.example.model.VideoTemplate
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinzelDisplayFont
import com.example.ui.theme.JakartaSansFont
import com.example.ui.theme.JetBrainsMonoFont

private val CAPTION_COLORS = listOf(
    "#FFF7E6" to "Gading",
    "#FFE082" to "Emas",
    "#FFFFFF" to "Putih",
    "#A8E6CF" to "Giok",
)

@Composable
fun AutoCaptionsScreen(
    activeProject: VideoProject?,
    renderProgress: RenderProgress,
    onSplitNarration: (String, Long) -> List<SubtitleCue>,
    onApplyAndRerender: (
        project: VideoProject,
        updatedTitle: String,
        updatedNarration: String,
        updatedCues: List<SubtitleCue>,
        font: CaptionFontOption,
        position: CaptionPositionOption,
        sizeSp: Int,
        colorHex: String,
        boxStyle: CaptionBoxStyleOption,
    ) -> Unit,
    onGoToVideoTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBusy = renderProgress is RenderProgress.Running

    if (activeProject == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.widthIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ClosedCaption,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "Belum Ada Video untuk Diedit Teksnya",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Buat video sejarah terlebih dahulu di menu Video atau pilih proyek dari Galeri.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onGoToVideoTab,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text("Buka Studio Video")
                    }
                }
            }
        }
        return
    }

    var titleText by remember(activeProject.id) { mutableStateOf(activeProject.title) }
    var narrationText by remember(activeProject.id) { mutableStateOf(activeProject.narrationScript) }
    var selectedFont by remember(activeProject.id) {
        mutableStateOf(CaptionFontOption.fromId(activeProject.captionFont))
    }
    var selectedPosition by remember(activeProject.id) {
        mutableStateOf(CaptionPositionOption.fromId(activeProject.captionPosition))
    }
    var selectedBoxStyle by remember(activeProject.id) {
        mutableStateOf(CaptionBoxStyleOption.fromId(activeProject.captionBoxStyle))
    }
    var selectedSizeSp by remember(activeProject.id) {
        mutableIntStateOf(activeProject.captionSizeSp.toInt().coerceIn(14, 28))
    }
    var selectedColorHex by remember(activeProject.id) {
        mutableStateOf(activeProject.captionColorHex.ifBlank { "#FFF7E6" })
    }
    val cues = remember(activeProject.id) { mutableStateListOf<SubtitleCue>() }

    LaunchedEffect(activeProject.id, activeProject.subtitles) {
        cues.clear()
        if (activeProject.subtitles.isNotEmpty()) {
            cues.addAll(activeProject.subtitles)
        } else {
            cues.addAll(onSplitNarration(activeProject.narrationScript, activeProject.durationMs))
        }
    }

    val previewTemplate = VideoTemplate.fromId(activeProject.templateId)
    val previewFontFamily = when (selectedFont) {
        CaptionFontOption.CINZEL -> CinzelDisplayFont
        CaptionFontOption.JAKARTA -> JakartaSansFont
        CaptionFontOption.MONO -> JetBrainsMonoFont
    }
    val parsedColor = runCatching {
        Color(android.graphics.Color.parseColor(selectedColorHex))
    }.getOrDefault(Color(0xFFFFF7E6))

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Teks Otomatis & Subtitle",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Atur narasi, gaya huruf, posisi teks, dan sinkronisasi waktu sebelum merender ulang MP4.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Live Subtitle Preview Box (tanpa garis pinggir)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "PRATINJAU GAYA TEKS (${previewTemplate.title})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(previewTemplate.primaryHex),
                                        Color(0xFF3A2416),
                                        Color(0xFF140D09),
                                    )
                                )
                            )
                            .padding(14.dp),
                    ) {
                        val align = when (selectedPosition) {
                            CaptionPositionOption.TOP -> Alignment.TopCenter
                            CaptionPositionOption.CENTER -> Alignment.Center
                            CaptionPositionOption.BOTTOM -> Alignment.BottomCenter
                        }
                        val sampleLine = cues.firstOrNull()?.text ?: narrationText.take(75)
                        Box(
                            modifier = Modifier.align(align),
                        ) {
                            val boxBg = when (selectedBoxStyle) {
                                CaptionBoxStyleOption.PILL_DARK -> Color(0xCC120E0B)
                                CaptionBoxStyleOption.HIGHLIGHT_GOLD -> Color(0xCC5C4200)
                                CaptionBoxStyleOption.MINIMAL_SHADOW -> Color.Transparent
                            }
                            val borderColor = if (selectedBoxStyle == CaptionBoxStyleOption.HIGHLIGHT_GOLD) {
                                Color(0xFFE8B84E)
                            } else {
                                Color.Transparent
                            }
                            Surface(
                                color = boxBg,
                                shape = RoundedCornerShape(10.dp),
                                border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
                            ) {
                                Text(
                                    text = sampleLine,
                                    style = TextStyle(
                                        fontFamily = previewFontFamily,
                                        fontSize = selectedSizeSp.sp,
                                        color = parsedColor,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        shadow = if (selectedBoxStyle == CaptionBoxStyleOption.MINIMAL_SHADOW) {
                                            Shadow(Color.Black, blurRadius = 8f)
                                        } else null,
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Font, Position, Box Style, Size, Color controls (tanpa garis pinggir)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Gaya Huruf", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CaptionFontOption.entries.forEach { fontOpt ->
                            FilterChip(
                                selected = selectedFont == fontOpt,
                                onClick = { selectedFont = fontOpt },
                                label = { Text(fontOpt.id, maxLines = 1) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Text("Posisi Teks di Video", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CaptionPositionOption.entries.forEach { posOpt ->
                            FilterChip(
                                selected = selectedPosition == posOpt,
                                onClick = { selectedPosition = posOpt },
                                label = { Text(posOpt.label) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Text("Latar Kotak Subtitle", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CaptionBoxStyleOption.entries.forEach { boxOpt ->
                            FilterChip(
                                selected = selectedBoxStyle == boxOpt,
                                onClick = { selectedBoxStyle = boxOpt },
                                label = { Text(boxOpt.label, maxLines = 1) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ukuran Teks: ${selectedSizeSp}sp", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CAPTION_COLORS.forEach { (hex, label) ->
                                val c = Color(android.graphics.Color.parseColor(hex))
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (selectedColorHex == hex) 2.5.dp else 1.dp,
                                            color = if (selectedColorHex == hex) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape,
                                        )
                                        .clickable { selectedColorHex = hex },
                                )
                            }
                        }
                    }

                    Slider(
                        value = selectedSizeSp.toFloat(),
                        onValueChange = { selectedSizeSp = it.toInt() },
                        valueRange = 14f..26f,
                        steps = 11,
                    )
                }
            }

            // Narration & Synchronized Cue Editor (tanpa garis pinggir)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text("Judul Video") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = narrationText,
                        onValueChange = { narrationText = it },
                        label = { Text("Naskah Narasi Lengkap") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedButton(
                        onClick = {
                            val generated = onSplitNarration(narrationText, activeProject.durationMs)
                            cues.clear()
                            cues.addAll(generated)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sinkronkan Ulang Segmen Waktu Otomatis")
                    }

                    Text(
                        text = "Segmen Subtitle (${cues.size} baris)",
                        style = MaterialTheme.typography.titleSmall,
                    )

                    cues.forEachIndexed { index, cue ->
                        OutlinedTextField(
                            value = cue.text,
                            onValueChange = { newText ->
                                cues[index] = cue.copy(text = newText)
                            },
                            label = {
                                Text(
                                    "${formatDuration(cue.startMs)} - ${formatDuration(cue.endMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onApplyAndRerender(
                        activeProject,
                        titleText,
                        narrationText,
                        cues.toList(),
                        selectedFont,
                        selectedPosition,
                        selectedSizeSp,
                        selectedColorHex,
                        selectedBoxStyle,
                    )
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("rerender_captions_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Merender Ulang MP4...")
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Terapkan & Render Ulang MP4",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
