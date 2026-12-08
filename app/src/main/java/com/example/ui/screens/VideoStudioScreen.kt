package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropLandscape
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BatchOutputMode
import com.example.model.CharacterAction
import com.example.model.CollageGridPreset
import com.example.model.CustomVoiceEntry
import com.example.model.ImportedSceneMedia
import com.example.model.LocalApiConfig
import com.example.model.NarrationMusicMood
import com.example.model.NarrationVoiceOption
import com.example.model.OverlayFontOption
import com.example.model.ParsedPromptScene
import com.example.model.PromptAssistState
import com.example.model.RenderProgress
import com.example.model.StoryGifMood
import com.example.model.VideoAspectRatio
import com.example.model.VideoProject
import com.example.model.VideoTemplate
import com.example.model.VideoTextOverlay
import com.example.ui.components.DraggableZoomableTextOverlayLayer
import com.example.ui.components.Mp4PreviewPlayer
import com.example.ui.components.formatDuration
import com.example.ui.components.overlayFontFamily
import java.io.File
import java.util.Locale

private val HISTORICAL_PROMPT_SUGGESTIONS = listOf(
    "Malin Kundang",
    "Sumpah Palapa Gajah Mada",
    "Legenda Roro Jonggrang",
    "Perang Diponegoro 1825",
    "Kerajaan Sriwijaya Maritim",
)

private val TEXT_OVERLAY_COLOR_SWATCHES = listOf(
    "#FFFFFF" to "Putih",
    "#FFD54F" to "Emas",
    "#22C55E" to "Hijau",
    "#FF5252" to "Merah",
    "#38BDF8" to "Biru",
    "#FACC15" to "Kuning",
    "#C084FC" to "Ungu",
    "#111827" to "Hitam",
)

private enum class VoiceSourceFilter(val label: String) {
    ALL("Semua"),
    WAV("WAV"),
    MP3("MP3"),
    CUSTOM("Tambahan"),
}

private enum class VideoToolTab(
    val label: String,
    val icon: ImageVector,
) {
    TEXT("Teks", Icons.Filled.TextFields),
    VOICE("Suara", Icons.Filled.RecordVoiceOver),
    MUSIC("Musik", Icons.Filled.MusicNote),
    RATIO("Rasio", Icons.Filled.AspectRatio),
    MEDIA("Kolase", Icons.Filled.GridView),
    STYLE("Gaya", Icons.Filled.Style),
}

@Composable
fun VideoStudioScreen(
    promptInput: String,
    selectedTemplate: VideoTemplate,
    selectedVoice: NarrationVoiceOption,
    selectedCustomVoice: CustomVoiceEntry? = null,
    selectedBatchMode: BatchOutputMode,
    selectedAspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    selectedMusicMood: NarrationMusicMood = NarrationMusicMood.NONE,
    selectedGifMood: StoryGifMood = StoryGifMood.AUTO,
    targetVideoCount: Int = 5,
    textOverlay: VideoTextOverlay = VideoTextOverlay(),
    parsedPromptScenes: List<ParsedPromptScene> = emptyList(),
    autoSliceCollage: Boolean = true,
    promptAssistState: PromptAssistState,
    importedMedia: List<ImportedSceneMedia>,
    activeProject: VideoProject?,
    batchProjects: List<VideoProject>,
    playableFile: File?,
    renderProgress: RenderProgress,
    localConfig: LocalApiConfig,
    isRefreshingCredits: Boolean = false,
    onRefreshCredits: () -> Unit = {},
    onOpenSettingsTab: () -> Unit = {},
    onPromptChange: (String) -> Unit,
    onSplitPromptManual: () -> Unit = {},
    onTargetVideoCountChange: (Int) -> Unit = {},
    onGeminiAssistClick: () -> Unit,
    onUpdateDraftNarration: (String) -> Unit,
    onDismissAssist: () -> Unit,
    onVoiceSelect: (NarrationVoiceOption) -> Unit,
    onPreviewVoice: (NarrationVoiceOption) -> Unit,
    onImportCustomVoiceUris: (List<Uri>) -> Unit = {},
    onSelectCustomVoice: (CustomVoiceEntry) -> Unit = {},
    onPreviewCustomVoice: (CustomVoiceEntry) -> Unit = {},
    onRemoveCustomVoice: (String) -> Unit = {},
    onBatchModeSelect: (BatchOutputMode) -> Unit,
    onSelectAspectRatio: (VideoAspectRatio) -> Unit = {},
    onSelectMusicMood: (NarrationMusicMood) -> Unit = {},
    onSelectGifMood: (StoryGifMood) -> Unit = {},
    onToggleAutoSliceCollage: (Boolean) -> Unit = {},
    onSliceMediaCollage: (String, CollageGridPreset, Int, Int) -> Unit = { _, _, _, _ -> },
    onRunSmartMediaMatch: () -> Unit = {},
    onTextOverlayTextChange: (String) -> Unit = {},
    onTextOverlayColorChange: (String) -> Unit = {},
    onTextOverlayFontChange: (OverlayFontOption) -> Unit = {},
    onTextOverlayBackdropToggle: (Boolean) -> Unit = {},
    onTextOverlayTransform: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onTextOverlayResetPosition: () -> Unit = {},
    onSelectBatchProject: (VideoProject) -> Unit,
    onDownloadAllBatch: () -> Unit,
    onImportMediaUris: (List<Uri>) -> Unit,
    onRemoveImportedMedia: (String) -> Unit,
    onClearImportedMedia: () -> Unit,
    onSendPromptToGemini: () -> Unit,
    onTemplateSelect: (VideoTemplate) -> Unit,
    onGenerateClick: () -> Unit,
    onDownloadMp4: (VideoProject) -> Unit,
    onShareMp4: (VideoProject) -> Unit,
    onOpenCaptionsTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGenerating = renderProgress is RenderProgress.Running
    val isAssisting = promptAssistState is PromptAssistState.Loading
    var activeTool by remember { mutableStateOf<VideoToolTab?>(null) }
    var voiceSourceFilter by remember { mutableStateOf(VoiceSourceFilter.ALL) }
    var selectedCollageTargetId by remember { mutableStateOf<String?>(null) }
    var customGridRowsText by remember { mutableStateOf("4") }
    var customGridColsText by remember { mutableStateOf("5") }

    val safeVideoCount = targetVideoCount.coerceAtLeast(1)
    var countFieldText by remember { mutableStateOf(safeVideoCount.toString()) }

    LaunchedEffect(safeVideoCount) {
        if (countFieldText.toIntOrNull() != safeVideoCount) {
            countFieldText = safeVideoCount.toString()
        }
    }

    LaunchedEffect(importedMedia) {
        val currentTarget = selectedCollageTargetId
        if (currentTarget != null && importedMedia.none { it.id == currentTarget && !it.isVideo }) {
            selectedCollageTargetId = null
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onImportMediaUris(uris)
            }
        }
    )

    val audioVoicePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onImportCustomVoiceUris(uris)
            }
        }
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. KOTAK PERTINJAUAN VIDEO + TEKS OVERLAY INTERAKTIF (GESER & CUBIT JARI)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preview_box"),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "PERTINJAUAN (${selectedAspectRatio.shortLabel})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            if (activeTool == VideoToolTab.TEXT && textOverlay.text.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Geser / Cubit Teks",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }

                        if (activeProject != null) {
                            Text(
                                text = "${VideoTemplate.fromId(activeProject.templateId).title} • ${formatDuration(activeProject.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val previewFrameModifier = if (selectedAspectRatio == VideoAspectRatio.PORTRAIT_9_16) {
                        Modifier
                            .heightIn(max = 295.dp)
                            .aspectRatio(9f / 16f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }

                    when {
                        renderProgress is RenderProgress.Running -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0A120E)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = previewFrameModifier
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF0D1E15),
                                                    Color(0xFF152A1F),
                                                )
                                            )
                                        )
                                        .padding(14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { renderProgress.progress.coerceIn(0.05f, 1f) },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.size(42.dp),
                                        )
                                        Text(
                                            text = renderProgress.stageTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = renderProgress.stageDetail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                        LinearProgressIndicator(
                                            progress = { renderProgress.progress.coerceIn(0f, 1f) },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth(0.85f)
                                                .height(5.dp)
                                                .clip(CircleShape),
                                        )
                                        Text(
                                            text = "${(renderProgress.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        playableFile != null -> {
                            key(playableFile.absolutePath) {
                                Mp4PreviewPlayer(
                                    mp4File = playableFile,
                                    textOverlay = textOverlay,
                                    isTextEditingActive = activeTool == VideoToolTab.TEXT,
                                    onTextOverlayTransform = onTextOverlayTransform,
                                )
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF09110D)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = previewFrameModifier
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.BottomStart,
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_login_hero),
                                        contentDescription = "Pratinjau studio sejarah",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color(0x330B1410),
                                                        Color(0xDD0B1410),
                                                    )
                                                )
                                            )
                                    )
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "Siap Merakit Video ($safeVideoCount Adegan)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Ketuk Generate di kanan atas atau pilih ikon alat di bawah.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    if (textOverlay.text.isNotBlank()) {
                                        DraggableZoomableTextOverlayLayer(
                                            overlay = textOverlay,
                                            isEditing = activeTool == VideoToolTab.TEXT,
                                            onTransform = onTextOverlayTransform,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Render Completion / Error Banner inside Preview Card
                    AnimatedVisibility(visible = renderProgress is RenderProgress.Completed) {
                        if (renderProgress is RenderProgress.Completed) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Column {
                                        Text(
                                            text = renderProgress.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (!renderProgress.fallbackNote.isNullOrBlank()) {
                                            Text(
                                                text = renderProgress.fallbackNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = renderProgress is RenderProgress.Failed) {
                        if (renderProgress is RenderProgress.Failed) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = renderProgress.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }

                    // Batch Episode Switcher
                    if (batchProjects.size > 1 && !isGenerating) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Pilih Video Hasil (${batchProjects.size} File)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(
                                    onClick = onDownloadAllBatch,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("download_all_batch_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Unduh Semua (${batchProjects.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("batch_switcher_row"),
                            ) {
                                itemsIndexed(batchProjects, key = { idx, p -> p.id.ifBlank { "batch_$idx" } }) { idx, proj ->
                                    val isCurrent = activeProject?.id == proj.id &&
                                        activeProject.localFileName == proj.localFileName
                                    val chipLabel = when {
                                        proj.title.startsWith("[Gabungan") -> "Gabungan"
                                        proj.title.startsWith("[") -> "Video ${proj.title.substringAfter("[").substringBefore("/")}"
                                        else -> "Video ${idx + 1}"
                                    }
                                    FilterChip(
                                        selected = isCurrent,
                                        onClick = { onSelectBatchProject(proj) },
                                        label = {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier.testTag("batch_chip_$idx"),
                                    )
                                }
                            }
                        }
                    }

                    // Active Project quick action row
                    if (activeProject != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { onDownloadMp4(activeProject) },
                                enabled = playableFile != null && !isGenerating,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(42.dp)
                                    .testTag("download_mp4_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Download MP4",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            FilledTonalButton(
                                onClick = onOpenCaptionsTab,
                                enabled = !isGenerating,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ClosedCaption,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Subtitle",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            IconButton(
                                onClick = { onShareMp4(activeProject) },
                                enabled = playableFile != null && !isGenerating,
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(10.dp),
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Bagikan MP4",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. BAR IKON MENU EDITOR VIDEO (Teks, Suara, Musik, Rasio, Kolase, Gaya)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_editor_icon_bar"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VideoToolTab.entries.forEach { tab ->
                            val isSelected = activeTool == tab
                            val hasBadge = when (tab) {
                                VideoToolTab.TEXT -> textOverlay.text.isNotBlank()
                                VideoToolTab.VOICE -> selectedCustomVoice != null
                                VideoToolTab.MUSIC -> selectedMusicMood != NarrationMusicMood.NONE
                                VideoToolTab.RATIO -> selectedAspectRatio == VideoAspectRatio.PORTRAIT_9_16
                                VideoToolTab.MEDIA -> importedMedia.isNotEmpty()
                                VideoToolTab.STYLE -> false
                            }
                            Surface(
                                onClick = { activeTool = if (isSelected) null else tab },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("tool_icon_${tab.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (isSelected || hasBadge) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (tab == VideoToolTab.MEDIA && importedMedia.isNotEmpty()) {
                                                "${tab.label}(${importedMedia.size})"
                                            } else if (tab == VideoToolTab.RATIO) {
                                                selectedAspectRatio.shortLabel
                                            } else {
                                                tab.label
                                            },
                                            fontSize = 9.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    if (hasBadge && !isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // DRAWER ALAT AKTIF DARI IKON YANG DIPILIH
                    AnimatedVisibility(visible = activeTool != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when (activeTool) {
                                VideoToolTab.TEXT -> {
                                    TextOverlayToolPanel(
                                        textOverlay = textOverlay,
                                        isGenerating = isGenerating,
                                        onTextChange = onTextOverlayTextChange,
                                        onColorChange = onTextOverlayColorChange,
                                        onFontChange = onTextOverlayFontChange,
                                        onBackdropToggle = onTextOverlayBackdropToggle,
                                        onResetPosition = onTextOverlayResetPosition,
                                        onOpenCaptionsTab = onOpenCaptionsTab,
                                    )
                                }

                                VideoToolTab.VOICE -> {
                                    VoiceToolPanel(
                                        selectedVoice = selectedVoice,
                                        selectedCustomVoice = selectedCustomVoice,
                                        customVoices = localConfig.customVoices,
                                        voiceSourceFilter = voiceSourceFilter,
                                        isGenerating = isGenerating,
                                        onFilterChange = { voiceSourceFilter = it },
                                        onPickCustomAudio = { audioVoicePickerLauncher.launch(arrayOf("audio/*")) },
                                        onVoiceSelect = onVoiceSelect,
                                        onPreviewVoice = onPreviewVoice,
                                        onSelectCustomVoice = onSelectCustomVoice,
                                        onPreviewCustomVoice = onPreviewCustomVoice,
                                        onRemoveCustomVoice = onRemoveCustomVoice,
                                    )
                                }

                                VideoToolTab.MUSIC -> {
                                    MusicToolPanel(
                                        selectedMusicMood = selectedMusicMood,
                                        isGenerating = isGenerating,
                                        onSelectMusicMood = onSelectMusicMood,
                                    )
                                }

                                VideoToolTab.RATIO -> {
                                    AspectRatioToolPanel(
                                        selectedAspectRatio = selectedAspectRatio,
                                        isGenerating = isGenerating,
                                        onSelectAspectRatio = onSelectAspectRatio,
                                    )
                                }

                                VideoToolTab.MEDIA -> {
                                    CollageAndMediaToolPanel(
                                        importedMedia = importedMedia,
                                        selectedGifMood = selectedGifMood,
                                        autoSliceCollage = autoSliceCollage,
                                        selectedCollageTargetId = selectedCollageTargetId,
                                        customGridRowsText = customGridRowsText,
                                        customGridColsText = customGridColsText,
                                        isGenerating = isGenerating,
                                        onPickGallery = {
                                            mediaPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        },
                                        onSendPromptToGemini = onSendPromptToGemini,
                                        onToggleAutoSlice = onToggleAutoSliceCollage,
                                        onRunSmartMatch = onRunSmartMediaMatch,
                                        onSelectCollageTarget = { id ->
                                            selectedCollageTargetId = if (selectedCollageTargetId == id) null else id
                                        },
                                        onCustomRowsChange = { customGridRowsText = it.filter { c -> c.isDigit() }.take(2) },
                                        onCustomColsChange = { customGridColsText = it.filter { c -> c.isDigit() }.take(2) },
                                        onSliceCollage = onSliceMediaCollage,
                                        onRemoveMedia = onRemoveImportedMedia,
                                        onClearMedia = onClearImportedMedia,
                                        onSelectGifMood = onSelectGifMood,
                                    )
                                }

                                VideoToolTab.STYLE -> {
                                    StyleAndCreditsToolPanel(
                                        selectedTemplate = selectedTemplate,
                                        selectedBatchMode = selectedBatchMode,
                                        safeVideoCount = safeVideoCount,
                                        localConfig = localConfig,
                                        isGenerating = isGenerating,
                                        isRefreshingCredits = isRefreshingCredits,
                                        onTemplateSelect = onTemplateSelect,
                                        onBatchModeSelect = onBatchModeSelect,
                                        onRefreshCredits = onRefreshCredits,
                                        onOpenSettingsTab = onOpenSettingsTab,
                                    )
                                }

                                null -> Unit
                            }
                        }
                    }
                }
            }

            // 3. PANEL PROMPT TEXT TO VIDEO + PEMOTONG PROMPT OTOMATIS + NOMINAL VIDEO TANPA BATAS
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "PROMPT & PEMOTONG ADEGAN",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        FilledTonalButton(
                            onClick = onSplitPromptManual,
                            enabled = !isGenerating && !isAssisting && promptInput.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("split_prompt_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = "Potong Prompt",
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Potong Jadi $safeVideoCount",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = onPromptChange,
                        label = { Text("Tempel 1 tema atau banyak adegan prompt (otomatis terpotong)") },
                        placeholder = { Text("Contoh: 1. Malin pamit merantau... 2. Kapal berlayar... atau 20 adegan dari Gemini...") },
                        minLines = 3,
                        maxLines = 7,
                        enabled = !isGenerating && !isAssisting,
                        trailingIcon = {
                            Surface(
                                onClick = { if (!isGenerating && !isAssisting) onGeminiAssistClick() },
                                enabled = !isGenerating && !isAssisting,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(42.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("gemini_prompt_assist_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isAssisting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        GeminiStarLogo(modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prompt_input"),
                    )

                    // Hasil deteksi otomatis pemotongan multi-prompt
                    AnimatedVisibility(visible = parsedPromptScenes.size >= 2) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auto_parsed_prompt_banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCut,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Otomatis terpotong menjadi ${parsedPromptScenes.size} adegan video!",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(parsedPromptScenes, key = { "parsed_${it.index}" }) { sc ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.widthIn(min = 120.dp, max = 185.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "Adegan ${sc.index + 1} • ${actionLabelId(sc.characterAction)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    text = sc.title,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Draft Naskah & Alur Adegan dari Gemini (jika tombol logo Gemini diklik)
                    AnimatedVisibility(visible = promptAssistState is PromptAssistState.Ready) {
                        val ready = promptAssistState as? PromptAssistState.Ready
                        if (ready != null) {
                            val draft = ready.draft
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gemini_draft_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${draft.scenes.size} Prompt Gemini: ${draft.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            if (draft.eraLabel.isNotBlank()) {
                                                Text(
                                                    text = draft.eraLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Row {
                                            IconButton(
                                                onClick = onGeminiAssistClick,
                                                enabled = !isGenerating && !isAssisting,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = "Buat ulang prompt Gemini",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            IconButton(onClick = onDismissAssist) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Tutup pratinjau naskah",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = draft.fullNarration,
                                        onValueChange = onUpdateDraftNarration,
                                        label = { Text("Naskah Narasi Gabungan (bisa diedit)") },
                                        minLines = 2,
                                        maxLines = 4,
                                        enabled = !isGenerating,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = promptAssistState is PromptAssistState.Error) {
                        val err = (promptAssistState as? PromptAssistState.Error)?.message
                        if (!err.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                    }

                    // KOLOM NOMINAL JUMLAH VIDEO TANPA BATAS
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_video_count_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Jumlah Video (Tanpa Batas)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Bebas Nominal",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val next = (safeVideoCount - 1).coerceAtLeast(1)
                                        countFieldText = next.toString()
                                        onTargetVideoCountChange(next)
                                    },
                                    enabled = !isGenerating && safeVideoCount > 1,
                                    contentPadding = PaddingValues(0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("decrease_video_count_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "Kurangi jumlah video",
                                    )
                                }

                                OutlinedTextField(
                                    value = countFieldText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(4)
                                        countFieldText = digits
                                        digits.toIntOrNull()?.let { parsed ->
                                            if (parsed >= 1) {
                                                onTargetVideoCountChange(parsed)
                                            }
                                        }
                                    },
                                    enabled = !isGenerating && !isAssisting,
                                    singleLine = true,
                                    label = { Text("Nominal Video") },
                                    placeholder = { Text("20") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("target_video_count_input"),
                                )

                                FilledTonalButton(
                                    onClick = {
                                        val next = safeVideoCount + 1
                                        countFieldText = next.toString()
                                        onTargetVideoCountChange(next)
                                    },
                                    enabled = !isGenerating,
                                    contentPadding = PaddingValues(0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("increase_video_count_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Tambah jumlah video",
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(3, 5, 10, 20, 30, 50, 100).forEach { preset ->
                                    FilterChip(
                                        selected = safeVideoCount == preset,
                                        onClick = {
                                            if (!isGenerating) {
                                                countFieldText = preset.toString()
                                                onTargetVideoCountChange(preset)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = "$preset Video",
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier.testTag("preset_video_count_$preset"),
                                    )
                                }
                            }
                        }
                    }

                    // Quick Historical Prompt Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HISTORICAL_PROMPT_SUGGESTIONS.forEach { idea ->
                            AssistChip(
                                onClick = { if (!isGenerating) onPromptChange(idea) },
                                label = {
                                    Text(
                                        text = idea,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (promptInput.equals(idea, ignoreCase = true)) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                            )
                        }
                    }

                    // Bottom Generate Video Button (mengikuti tombol kanan atas)
                    Button(
                        onClick = onGenerateClick,
                        enabled = !isGenerating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("generate_video_button"),
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sedang Merakit Video MP4...",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (selectedBatchMode) {
                                    BatchOutputMode.BOTH -> "Generate $safeVideoCount Video + Gabungan"
                                    BatchOutputMode.SEPARATE_FIVE -> "Generate $safeVideoCount Video Bersambung"
                                    BatchOutputMode.COMBINED_ONE -> "Generate 1 Video Gabungan ($safeVideoCount Part)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextOverlayToolPanel(
    textOverlay: VideoTextOverlay,
    isGenerating: Boolean,
    onTextChange: (String) -> Unit,
    onColorChange: (String) -> Unit,
    onFontChange: (OverlayFontOption) -> Unit,
    onBackdropToggle: (Boolean) -> Unit,
    onResetPosition: () -> Unit,
    onOpenCaptionsTab: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tambah Teks di Video",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onResetPosition,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Reset Posisi", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = onOpenCaptionsTab,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("Subtitle", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        OutlinedTextField(
            value = textOverlay.text,
            onValueChange = onTextChange,
            label = { Text("Teks judul / watermark video") },
            placeholder = { Text("Ketik teks lalu geser & cubit di pratinjau...") },
            singleLine = false,
            maxLines = 2,
            enabled = !isGenerating,
            trailingIcon = if (textOverlay.text.isNotBlank()) {
                {
                    IconButton(onClick = { onTextChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Hapus teks",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_overlay_text_input"),
        )

        Text(
            text = "Di pratinjau atas: geser posisi pakai 1 jari, kecil-besarkan pakai cubitan 2 jari (${(textOverlay.scale * 100).toInt()}%).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Pilihan Warna Teks
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Warna Teks",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TEXT_OVERLAY_COLOR_SWATCHES.forEach { (hex, name) ->
                    val isSelected = textOverlay.colorHex.equals(hex, ignoreCase = true)
                    val swatchColor = Color(android.graphics.Color.parseColor(hex))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x55FFFFFF),
                                shape = CircleShape,
                            )
                            .clickable(enabled = !isGenerating) { onColorChange(hex) }
                            .testTag("overlay_color_${name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = name,
                                tint = if (hex == "#111827") Color.White else Color.Black,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Pilihan Font Teks
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Gaya Font",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OverlayFontOption.entries.forEach { fontOpt ->
                    val isFontSelected = textOverlay.font == fontOpt
                    FilterChip(
                        selected = isFontSelected,
                        onClick = { if (!isGenerating) onFontChange(fontOpt) },
                        label = {
                            Text(
                                text = fontOpt.label,
                                fontFamily = overlayFontFamily(fontOpt),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("overlay_font_${fontOpt.id.lowercase()}"),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Kotak Latar Belakang Gelap",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Switch(
                checked = textOverlay.hasBoxBackdrop,
                onCheckedChange = { if (!isGenerating) onBackdropToggle(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun VoiceToolPanel(
    selectedVoice: NarrationVoiceOption,
    selectedCustomVoice: CustomVoiceEntry?,
    customVoices: List<CustomVoiceEntry>,
    voiceSourceFilter: VoiceSourceFilter,
    isGenerating: Boolean,
    onFilterChange: (VoiceSourceFilter) -> Unit,
    onPickCustomAudio: () -> Unit,
    onVoiceSelect: (NarrationVoiceOption) -> Unit,
    onPreviewVoice: (NarrationVoiceOption) -> Unit,
    onSelectCustomVoice: (CustomVoiceEntry) -> Unit,
    onPreviewCustomVoice: (CustomVoiceEntry) -> Unit,
    onRemoveCustomVoice: (String) -> Unit,
) {
    val wavCount = NarrationVoiceOption.entries.count { it.formatLabel == "WAV" }
    val mp3Count = NarrationVoiceOption.entries.count { it.formatLabel == "MP3" }
    val filteredVoices = when (voiceSourceFilter) {
        VoiceSourceFilter.ALL -> NarrationVoiceOption.entries
        VoiceSourceFilter.WAV -> NarrationVoiceOption.entries.filter { it.formatLabel == "WAV" }
        VoiceSourceFilter.MP3 -> NarrationVoiceOption.entries.filter { it.formatLabel == "MP3" }
        VoiceSourceFilter.CUSTOM -> emptyList()
    }
    val showCustomVoices = voiceSourceFilter == VoiceSourceFilter.ALL ||
        voiceSourceFilter == VoiceSourceFilter.CUSTOM

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Suara Narasi (${NarrationVoiceOption.entries.size + customVoices.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = onPickCustomAudio,
                    enabled = !isGenerating,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("import_custom_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Kirim Suara", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = {
                        if (selectedCustomVoice != null) {
                            onPreviewCustomVoice(selectedCustomVoice)
                        } else {
                            onPreviewVoice(selectedVoice)
                        }
                    },
                    enabled = !isGenerating,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("preview_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Tes", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                VoiceSourceFilter.ALL to "Semua (${NarrationVoiceOption.entries.size + customVoices.size})",
                VoiceSourceFilter.WAV to "WAV ($wavCount)",
                VoiceSourceFilter.MP3 to "MP3 ($mp3Count)",
                VoiceSourceFilter.CUSTOM to "Tambahan (${customVoices.size})",
            ).forEach { (filterOpt, filterLabel) ->
                FilterChip(
                    selected = voiceSourceFilter == filterOpt,
                    onClick = { onFilterChange(filterOpt) },
                    label = {
                        Text(
                            text = filterLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("voice_filter_${filterOpt.name.lowercase()}"),
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("voice_selector_row"),
        ) {
            if (showCustomVoices) {
                items(customVoices, key = { "custom_${it.id}" }) { entry ->
                    val isCustomSelected = selectedCustomVoice?.id == entry.id
                    Card(
                        onClick = { if (!isGenerating) onSelectCustomVoice(entry) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCustomSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(175.dp)
                            .testTag("custom_voice_card_${entry.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { if (!isGenerating) onPreviewCustomVoice(entry) },
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.VolumeUp,
                                            contentDescription = "Putar ${entry.label}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (!isGenerating) onRemoveCustomVoice(entry.id) },
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Hapus ${entry.label}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Kiriman • ${formatDuration(entry.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            items(filteredVoices, key = { it.id }) { voice ->
                val isVoiceSelected = selectedCustomVoice == null && voice == selectedVoice
                Card(
                    onClick = { if (!isGenerating) onVoiceSelect(voice) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isVoiceSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .width(165.dp)
                        .testTag("voice_card_${voice.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = voice.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { if (!isGenerating) onPreviewVoice(voice) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VolumeUp,
                                    contentDescription = "Putar ${voice.label}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = "${voice.formatLabel} • ${voice.subtitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicToolPanel(
    selectedMusicMood: NarrationMusicMood,
    isGenerating: Boolean,
    onSelectMusicMood: (NarrationMusicMood) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Musik Latar Narasi (${selectedMusicMood.label})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = selectedMusicMood.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NarrationMusicMood.entries.forEach { mood ->
                FilterChip(
                    selected = selectedMusicMood == mood,
                    onClick = { if (!isGenerating) onSelectMusicMood(mood) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (mood == NarrationMusicMood.NONE) {
                                Icons.Filled.MusicOff
                            } else {
                                Icons.Filled.MusicNote
                            },
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    label = {
                        Text(
                            text = mood.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("music_mood_${mood.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun AspectRatioToolPanel(
    selectedAspectRatio: VideoAspectRatio,
    isGenerating: Boolean,
    onSelectAspectRatio: (VideoAspectRatio) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Ukuran Layar Video",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_ratio_selector_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VideoAspectRatio.entries.forEach { ratioOpt ->
                val isSelected = selectedAspectRatio == ratioOpt
                Card(
                    onClick = { if (!isGenerating) onSelectAspectRatio(ratioOpt) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ratio_button_${ratioOpt.shortLabel}"),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (ratioOpt == VideoAspectRatio.PORTRAIT_9_16) {
                                Icons.Filled.CropPortrait
                            } else {
                                Icons.Filled.CropLandscape
                            },
                            contentDescription = ratioOpt.label,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = ratioOpt.shortLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (ratioOpt == VideoAspectRatio.PORTRAIT_9_16) "Shorts / Reels" else "YouTube / Lanskap",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollageAndMediaToolPanel(
    importedMedia: List<ImportedSceneMedia>,
    selectedGifMood: StoryGifMood,
    autoSliceCollage: Boolean,
    selectedCollageTargetId: String?,
    customGridRowsText: String,
    customGridColsText: String,
    isGenerating: Boolean,
    onPickGallery: () -> Unit,
    onSendPromptToGemini: () -> Unit,
    onToggleAutoSlice: (Boolean) -> Unit,
    onRunSmartMatch: () -> Unit,
    onSelectCollageTarget: (String) -> Unit,
    onCustomRowsChange: (String) -> Unit,
    onCustomColsChange: (String) -> Unit,
    onSliceCollage: (String, CollageGridPreset, Int, Int) -> Unit,
    onRemoveMedia: (String) -> Unit,
    onClearMedia: () -> Unit,
    onSelectGifMood: (StoryGifMood) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Kolase, Gambar & GIF Pintar",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (importedMedia.isNotEmpty()) {
                TextButton(
                    onClick = onClearMedia,
                    enabled = !isGenerating,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "Hapus Semua (${importedMedia.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Otomatis Potong Gambar Kolase",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Saat upload kolase, pecah jadi panel & cocokkan ke narasi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoSliceCollage,
                onCheckedChange = { if (!isGenerating) onToggleAutoSlice(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilledTonalButton(
                onClick = onPickGallery,
                enabled = !isGenerating,
                contentPadding = PaddingValues(horizontal = 8.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("pick_media_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Pilih Galeri",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }

            FilledTonalButton(
                onClick = onSendPromptToGemini,
                enabled = !isGenerating,
                contentPadding = PaddingValues(horizontal = 8.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("gemini_prompt_button"),
            ) {
                GeminiStarLogo(modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Prompt Gemini",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }

        if (importedMedia.isNotEmpty()) {
            OutlinedButton(
                onClick = onRunSmartMatch,
                enabled = !isGenerating,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("smart_match_media_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoFixHigh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Cocokkan Pintar Gambar ke Narasi",
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(importedMedia, key = { _, m -> m.id }) { idx, media ->
                    val isTargetForSlice = selectedCollageTargetId == media.id
                    Column(
                        modifier = Modifier.width(116.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isTargetForSlice) 2.dp else 0.dp,
                                    color = if (isTargetForSlice) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable(enabled = !isGenerating && !media.isVideo) {
                                    onSelectCollageTarget(media.id)
                                },
                        ) {
                            AsyncImage(
                                model = File(media.localPath),
                                contentDescription = media.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x440B1410))
                            )
                            Surface(
                                color = Color(0xCC0C1410),
                                shape = RoundedCornerShape(5.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(3.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        append(
                                            when {
                                                media.isVideo -> "Klip ${idx + 1}"
                                                media.isFromCollage -> "Panel ${idx + 1}"
                                                else -> "GIF ${idx + 1}"
                                            }
                                        )
                                        media.matchedSceneIndex?.let { sIdx ->
                                            append(" → A${sIdx + 1}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                            Surface(
                                onClick = { if (!isGenerating) onRemoveMedia(media.id) },
                                color = Color(0xCC0C1410),
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(20.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Hapus media ${idx + 1}",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }

                        if (!media.isVideo) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = media.visualSummary.ifBlank { "Siap GIF" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (isTargetForSlice) "Tutup" else "Potong",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clickable(enabled = !isGenerating) {
                                            onSelectCollageTarget(media.id)
                                        }
                                        .padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Menu Potong Kolase Manual / Auto untuk gambar yang dipilih
            AnimatedVisibility(visible = selectedCollageTargetId != null) {
                val targetId = selectedCollageTargetId
                if (targetId != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Pilih Pola Potong Kolase:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CollageGridPreset.entries.forEach { preset ->
                                    AssistChip(
                                        onClick = {
                                            if (!isGenerating) {
                                                onSliceCollage(targetId, preset, 0, 0)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = customGridRowsText,
                                    onValueChange = onCustomRowsChange,
                                    label = { Text("Baris") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                Text("×", style = MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value = customGridColsText,
                                    onValueChange = onCustomColsChange,
                                    label = { Text("Kolom") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val r = customGridRowsText.toIntOrNull()?.coerceIn(1, 10) ?: 2
                                        val c = customGridColsText.toIntOrNull()?.coerceIn(1, 10) ?: 2
                                        if (!isGenerating) {
                                            onSliceCollage(targetId, CollageGridPreset.AUTO, r, c)
                                        }
                                    },
                                    enabled = !isGenerating,
                                ) {
                                    Text("Potong", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // Gaya Animasi GIF untuk Gambar
            Text(
                text = "Gaya Animasi GIF (${selectedGifMood.label}):",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StoryGifMood.entries.forEach { gifMood ->
                    FilterChip(
                        selected = selectedGifMood == gifMood,
                        onClick = { if (!isGenerating) onSelectGifMood(gifMood) },
                        label = {
                            Text(
                                text = gifMood.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("gif_mood_${gifMood.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleAndCreditsToolPanel(
    selectedTemplate: VideoTemplate,
    selectedBatchMode: BatchOutputMode,
    safeVideoCount: Int,
    localConfig: LocalApiConfig,
    isGenerating: Boolean,
    isRefreshingCredits: Boolean,
    onTemplateSelect: (VideoTemplate) -> Unit,
    onBatchModeSelect: (BatchOutputMode) -> Unit,
    onRefreshCredits: () -> Unit,
    onOpenSettingsTab: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Template Gaya Video",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VideoTemplate.entries) { template ->
                val isSelected = template == selectedTemplate
                Card(
                    onClick = { if (!isGenerating) onTemplateSelect(template) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .width(148.dp)
                        .testTag("template_card_${template.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(template.accentHex))
                            )
                            Text(
                                text = template.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = template.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Text(
            text = "Mode Output ($safeVideoCount Adegan)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("batch_mode_selector_row"),
        ) {
            items(BatchOutputMode.entries) { mode ->
                val isSelected = mode == selectedBatchMode
                Card(
                    onClick = { if (!isGenerating) onBatchModeSelect(mode) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .width(168.dp)
                        .testTag("batch_mode_card_${mode.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = mode.labelForCount(safeVideoCount),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mode.subtitleForCount(safeVideoCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Ringkasan Total Kredit Semua Kunci
        val activeKeysCount = localConfig.activeCreditKeys.size
        val totalPoolCredits = localConfig.totalAvailableCredits
        val requiredSceneCredits = localConfig.requiredCreditsFor(safeVideoCount)
        val hasVidoGridFree = localConfig.hasZeroCreditVidoGridKey

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("credit_pool_summary_box"),
        ) {
            Column(
                modifier = Modifier.padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${formatStudioCredits(totalPoolCredits)} Kredit ($activeKeysCount Kunci)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = if (hasVidoGridFree) "VidoGrid Free Siap" else "Butuh ${formatStudioCredits(requiredSceneCredits)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = onRefreshCredits,
                        enabled = !isRefreshingCredits && !isGenerating,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("refresh_studio_credits_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isRefreshingCredits) "Cek..." else "Cek Saldo",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenSettingsTab,
                        enabled = !isGenerating,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("manage_credit_keys_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Kelola Kunci",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeminiStarLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val path = Path().apply {
            moveTo(cx, 0f)
            quadraticTo(cx, cy, w, cy)
            quadraticTo(cx, cy, cx, h)
            quadraticTo(cx, cy, 0f, cy)
            quadraticTo(cx, cy, cx, 0f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF4E82EE),
                    Color(0xFF9B72CB),
                    Color(0xFFF2C96B),
                )
            )
        )
    }
}

private fun actionLabelId(action: CharacterAction): String = when (action) {
    CharacterAction.WALKING -> "Berjalan"
    CharacterAction.SAILING -> "Berlayar"
    CharacterAction.KNEELING -> "Bersimpuh"
    CharacterAction.BATTLE -> "Bertempur"
    CharacterAction.SPEECH -> "Berpidato"
    CharacterAction.ROYAL_COURT -> "Istana"
}

private fun formatStudioCredits(value: Double): String =
    String.format(Locale.US, "%.1f", value).removeSuffix(".0")

