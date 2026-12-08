package com.example.viewmodel

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.script.HistoricalScriptGenerator
import com.example.api.script.MultiPromptParser
import com.example.api.tts.ModularNarrationTtsAdapter
import com.example.api.tts.NarrationTtsAdapter
import com.example.api.video.CollageSplitterAndSmartMatcher
import com.example.api.video.VideoVisualGeneratorAdapter
import com.example.data.SettingsDataStore
import com.example.data.VideoFileStorage
import com.example.data.VideoProjectRepository
import com.example.model.ApiKeyCreditEntry
import com.example.model.BatchOutputMode
import com.example.model.CaptionBoxStyleOption
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.CollageGridPreset
import com.example.model.CustomVoiceEntry
import com.example.model.GeneratedScriptResult
import com.example.model.HistoricalScene
import com.example.model.ImportedSceneMedia
import com.example.model.LocalApiConfig
import com.example.model.NarrationMusicMood
import com.example.model.NarrationVoiceOption
import com.example.model.OverlayFontOption
import com.example.model.ParsedPromptScene
import com.example.model.PromptAssistState
import com.example.model.RenderProgress
import com.example.model.StoryGifMood
import com.example.model.SubtitleCue
import com.example.model.TtsProviderOption
import com.example.model.UserPreferences
import com.example.model.VidoGridModelOption
import com.example.model.VideoAspectRatio
import com.example.model.VideoProject
import com.example.model.VideoProviderOption
import com.example.model.VideoTemplate
import com.example.model.VideoTextOverlay
import com.example.render.Mp4RenderSpec
import com.example.render.Mp4VideoAssembler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

private const val TAG = "StudioViewModel"

enum class StudioTab(val label: String) {
    VIDEO("Video"),
    CAPTIONS("Teks Otomatis"),
    GALLERY("Galeri"),
    SETTINGS("Pengaturan"),
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class StudioViewModel(
    private val currentUserId: String,
    private val repository: VideoProjectRepository,
    private val settingsDataStore: SettingsDataStore,
    private val fileStorage: VideoFileStorage,
    private val scriptGenerator: HistoricalScriptGenerator,
    private val ttsAdapter: NarrationTtsAdapter,
    private val videoVisualAdapter: VideoVisualGeneratorAdapter,
    private val mp4Assembler: Mp4VideoAssembler,
) : ViewModel() {

    val videosState: StateFlow<UiState<List<VideoProject>>> = repository.observeVideos(currentUserId)
        .map<List<VideoProject>, UiState<List<VideoProject>>> { projects ->
            if (_activeProject.value == null && projects.isNotEmpty()) {
                _activeProject.value = projects.first()
            } else if (_activeProject.value != null) {
                val activeId = _activeProject.value!!.id
                val refreshed = projects.firstOrNull { it.id == activeId }
                if (refreshed != null) {
                    _activeProject.value = refreshed
                }
            }
            UiState.Success(projects)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing videos", rootError)
            emit(UiState.Error(rootError.message ?: "Gagal memuat galeri video."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val localConfig: StateFlow<LocalApiConfig> = settingsDataStore.configFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LocalApiConfig(),
        )

    private val _selectedTab = MutableStateFlow(StudioTab.VIDEO)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _promptInput = MutableStateFlow("Malin Kundang")
    val promptInput: StateFlow<String> = _promptInput.asStateFlow()

    private val _selectedTemplate = MutableStateFlow(VideoTemplate.SINEMATIK)
    val selectedTemplate: StateFlow<VideoTemplate> = _selectedTemplate.asStateFlow()

    private val _selectedVoice = MutableStateFlow<NarrationVoiceOption?>(null)
    val selectedVoice: StateFlow<NarrationVoiceOption> = combine(localConfig, _selectedVoice) { cfg, override ->
        override ?: cfg.narrationVoice
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NarrationVoiceOption.SUARA_20261205,
    )

    private val _selectedBatchMode = MutableStateFlow<BatchOutputMode?>(null)
    val selectedBatchMode: StateFlow<BatchOutputMode> = combine(localConfig, _selectedBatchMode) { cfg, override ->
        override ?: cfg.batchOutputMode
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BatchOutputMode.BOTH,
    )

    private val _targetVideoCount = MutableStateFlow<Int?>(null)
    val targetVideoCount: StateFlow<Int> = combine(localConfig, _targetVideoCount) { cfg, override ->
        (override ?: cfg.targetVideoCount).coerceAtLeast(1)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = 5,
    )

    val selectedCustomVoice: StateFlow<CustomVoiceEntry?> = localConfig
        .map { it.selectedCustomVoice }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null,
        )

    private val _selectedAspectRatio = MutableStateFlow<VideoAspectRatio?>(null)
    val selectedAspectRatio: StateFlow<VideoAspectRatio> = combine(localConfig, _selectedAspectRatio) { cfg, override ->
        override ?: cfg.aspectRatio
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VideoAspectRatio.LANDSCAPE_16_9,
    )

    private val _selectedMusicMood = MutableStateFlow<NarrationMusicMood?>(null)
    val selectedMusicMood: StateFlow<NarrationMusicMood> = combine(localConfig, _selectedMusicMood) { cfg, override ->
        override ?: cfg.narrationMusicMood
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NarrationMusicMood.NONE,
    )

    private val _selectedGifMood = MutableStateFlow<StoryGifMood?>(null)
    val selectedGifMood: StateFlow<StoryGifMood> = combine(localConfig, _selectedGifMood) { cfg, override ->
        override ?: cfg.gifStoryMood
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StoryGifMood.AUTO,
    )

    private val _textOverlayOverride = MutableStateFlow<VideoTextOverlay?>(null)
    val textOverlay: StateFlow<VideoTextOverlay> = combine(localConfig, _textOverlayOverride) { cfg, override ->
        override ?: cfg.textOverlay
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VideoTextOverlay(),
    )

    val autoSliceCollage: StateFlow<Boolean> = localConfig
        .map { it.autoSliceCollage }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = true,
        )

    private val _parsedPromptScenes = MutableStateFlow<List<ParsedPromptScene>>(emptyList())
    val parsedPromptScenes: StateFlow<List<ParsedPromptScene>> = _parsedPromptScenes.asStateFlow()

    private val _promptAssistState = MutableStateFlow<PromptAssistState>(PromptAssistState.Idle)
    val promptAssistState: StateFlow<PromptAssistState> = _promptAssistState.asStateFlow()

    private val _importedMedia = MutableStateFlow<List<ImportedSceneMedia>>(emptyList())
    val importedMedia: StateFlow<List<ImportedSceneMedia>> = _importedMedia.asStateFlow()

    private val _activeProject = MutableStateFlow<VideoProject?>(null)
    val activeProject: StateFlow<VideoProject?> = _activeProject.asStateFlow()

    private val _lastGeneratedBatch = MutableStateFlow<List<VideoProject>>(emptyList())
    val lastGeneratedBatch: StateFlow<List<VideoProject>> = _lastGeneratedBatch.asStateFlow()

    private val _renderProgress = MutableStateFlow<RenderProgress>(RenderProgress.Idle)
    val renderProgress: StateFlow<RenderProgress> = _renderProgress.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isRefreshingCredits = MutableStateFlow(false)
    val isRefreshingCredits: StateFlow<Boolean> = _isRefreshingCredits.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var assistJob: Job? = null
    private var overlaySaveJob: Job? = null

    fun selectTab(tab: StudioTab) {
        _selectedTab.value = tab
    }

    fun updatePromptInput(value: String) {
        _promptInput.value = value
        val ready = _promptAssistState.value as? PromptAssistState.Ready
        if (ready != null && value.trim() != ready.draft.enhancedPrompt.trim()) {
            _promptAssistState.value = PromptAssistState.Idle
        }
        val parsed = MultiPromptParser.parseMultiScenePrompt(value)
        _parsedPromptScenes.value = parsed
        if (parsed.size >= 2) {
            _targetVideoCount.value = parsed.size
            viewModelScope.launch {
                settingsDataStore.updateConfig(localConfig.value.copy(targetVideoCount = parsed.size))
                if (_importedMedia.value.isNotEmpty()) {
                    runSmartMediaMatchingInternal(quiet = true)
                }
            }
        }
    }

    fun splitPromptIntoScenesManual(desiredCount: Int? = null) {
        val raw = _promptInput.value.trim()
        if (raw.isBlank()) {
            _statusBanner.value = "Masukkan prompt terlebih dahulu sebelum dipotong."
            return
        }
        val target = (desiredCount ?: targetVideoCount.value).coerceAtLeast(1)
        val split = MultiPromptParser.splitIntoTargetCount(raw, target)
        if (split.isEmpty()) return
        val formattedPrompt = split.joinToString("\n\n") { sc ->
            "${sc.index + 1}. ${sc.title}: ${sc.visualPrompt}\nNarasi: ${sc.narrationText}"
        }
        _promptInput.value = formattedPrompt
        _parsedPromptScenes.value = split
        _targetVideoCount.value = split.size
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(targetVideoCount = split.size))
            if (_importedMedia.value.isNotEmpty()) {
                runSmartMediaMatchingInternal(quiet = true)
            }
        }
        _statusBanner.value = "Prompt dipotong menjadi ${split.size} adegan video."
    }

    fun updateTargetVideoCount(count: Int) {
        val safe = count.coerceAtLeast(1)
        _targetVideoCount.value = safe
        val ready = _promptAssistState.value as? PromptAssistState.Ready
        if (ready != null && ready.draft.scenes.size != safe) {
            _promptAssistState.value = PromptAssistState.Idle
        }
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(targetVideoCount = safe))
        }
    }

    fun selectTemplate(template: VideoTemplate) {
        _selectedTemplate.value = template
    }

    fun selectVoice(voice: NarrationVoiceOption) {
        _selectedVoice.value = voice
        viewModelScope.launch {
            settingsDataStore.updateConfig(
                localConfig.value.copy(
                    narrationVoice = voice,
                    selectedCustomVoiceId = null,
                )
            )
        }
    }

    fun selectCustomVoice(entry: CustomVoiceEntry) {
        viewModelScope.launch {
            settingsDataStore.updateConfig(
                localConfig.value.copy(selectedCustomVoiceId = entry.id)
            )
        }
    }

    fun previewCustomVoice(entry: CustomVoiceEntry) {
        selectCustomVoice(entry)
        ttsAdapter.previewCustomVoice(entry)
    }

    fun removeCustomVoice(voiceId: String) {
        viewModelScope.launch {
            val currentCfg = localConfig.value
            val target = currentCfg.customVoices.firstOrNull { it.id == voiceId }
            if (target != null) {
                fileStorage.deleteCustomVoiceFile(target.audioFilePath)
            }
            val remaining = currentCfg.customVoices.filterNot { it.id == voiceId }
            val nextSelectedId = if (currentCfg.selectedCustomVoiceId == voiceId) null else currentCfg.selectedCustomVoiceId
            settingsDataStore.updateConfig(
                currentCfg.copy(
                    customVoices = remaining,
                    selectedCustomVoiceId = nextSelectedId,
                )
            )
            if (target != null) {
                _statusBanner.value = "Suara kiriman \"${target.label}\" dihapus."
            }
        }
    }

    fun importCustomVoiceUris(uris: List<Uri>, fromShareIntent: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val staged = fileStorage.stageCustomVoiceUris(uris)
            if (staged.isEmpty()) {
                _statusBanner.value = "Gagal membaca file audio yang dikirim."
                return@launch
            }
            val importedVoices = withContext(Dispatchers.IO) {
                val created = mutableListOf<CustomVoiceEntry>()
                staged.forEach { item ->
                    val conv = runCatching {
                        val durMs = ModularNarrationTtsAdapter.convertAudioFileToNormalizedWav(
                            sourceFile = item.rawTempFile,
                            outputWavFile = item.normalizedWavFile,
                        )
                        CustomVoiceEntry(
                            id = item.id,
                            label = item.label,
                            audioFilePath = item.normalizedWavFile.absolutePath,
                            durationMs = durMs,
                        )
                    }.getOrNull()
                    runCatching { item.rawTempFile.delete() }
                    if (conv != null) {
                        created.add(conv)
                    } else {
                        runCatching { item.normalizedWavFile.delete() }
                    }
                }
                created
            }
            if (importedVoices.isEmpty()) {
                _statusBanner.value = "Format audio tidak didukung atau file rusak."
                return@launch
            }
            val currentCfg = localConfig.value
            val updatedList = (currentCfg.customVoices + importedVoices).takeLast(20)
            val chosenId = importedVoices.first().id
            settingsDataStore.updateConfig(
                currentCfg.copy(
                    customVoices = updatedList,
                    selectedCustomVoiceId = chosenId,
                )
            )
            if (fromShareIntent) {
                _selectedTab.value = StudioTab.VIDEO
            }
            _statusBanner.value = "${importedVoices.size} suara kiriman ditambahkan & dipilih untuk narasi video!"
        }
    }

    fun selectBatchMode(mode: BatchOutputMode) {
        _selectedBatchMode.value = mode
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(batchOutputMode = mode))
        }
    }

    fun selectAspectRatio(ratio: VideoAspectRatio) {
        _selectedAspectRatio.value = ratio
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(aspectRatio = ratio))
        }
    }

    fun selectMusicMood(mood: NarrationMusicMood) {
        _selectedMusicMood.value = mood
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(narrationMusicMood = mood))
        }
        if (mood == NarrationMusicMood.NONE) {
            ttsAdapter.stopPreview()
        } else {
            ttsAdapter.previewMusicMood(mood)
        }
    }

    fun selectGifMood(mood: StoryGifMood) {
        _selectedGifMood.value = mood
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(gifStoryMood = mood))
        }
    }

    fun selectActiveProject(project: VideoProject) {
        _activeProject.value = project
    }

    fun previewVoice(voice: NarrationVoiceOption) {
        selectVoice(voice)
        ttsAdapter.previewVoiceSample(voice)
    }

    fun assistPromptWithGemini() {
        if (assistJob?.isActive == true || activeGenerationJob?.isActive == true) return
        val currentRaw = _promptInput.value
        val template = _selectedTemplate.value
        val economy = localConfig.value.economyMode
        val requestedCount = targetVideoCount.value.coerceAtLeast(1)

        assistJob = viewModelScope.launch {
            _promptAssistState.value = PromptAssistState.Loading
            try {
                val draft = scriptGenerator.assistPromptAndDraft(
                    rawPrompt = currentRaw,
                    template = template,
                    economyMode = economy,
                    sceneCount = requestedCount,
                )
                if (draft.enhancedPrompt.isNotBlank()) {
                    _promptInput.value = draft.enhancedPrompt
                }
                _promptAssistState.value = PromptAssistState.Ready(draft)
                if (_importedMedia.value.isNotEmpty()) {
                    runSmartMediaMatchingInternal(quiet = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini prompt assist failed", e)
                _promptAssistState.value = PromptAssistState.Error(
                    e.localizedMessage ?: "Gagal menghubungi Gemini untuk membuat naskah otomatis."
                )
            }
        }
    }

    fun updateDraftNarration(newText: String) {
        val current = (_promptAssistState.value as? PromptAssistState.Ready)?.draft ?: return
        val totalMs = current.scenes.sumOf { it.durationMs }.coerceAtLeast(10_000L)
        val updatedCues = splitNarrationIntoCues(newText, totalMs)
        _promptAssistState.value = PromptAssistState.Ready(
            current.copy(
                fullNarration = newText,
                subtitles = updatedCues,
            )
        )
    }

    fun dismissPromptAssist() {
        _promptAssistState.value = PromptAssistState.Idle
    }

    fun toggleAutoSliceCollage(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(autoSliceCollage = enabled))
        }
    }

    fun importMediaUris(uris: List<Uri>, fromWhatsAppShare: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newlyImported = fileStorage.importMediaUris(uris)
            if (newlyImported.isEmpty()) {
                _statusBanner.value = "Tidak dapat membaca media yang dipilih."
                return@launch
            }
            val shouldAutoSlice = localConfig.value.autoSliceCollage
            val processedMedia = mutableListOf<ImportedSceneMedia>()
            var slicedSheetsCount = 0
            var totalPanelsCreated = 0

            for (item in newlyImported) {
                if (!item.isVideo && shouldAutoSlice) {
                    val panels = CollageSplitterAndSmartMatcher.sliceCollageImage(
                        sourcePath = item.localPath,
                        outputDir = fileStorage.getImportedMediaDir(),
                        preset = CollageGridPreset.AUTO,
                        onlyIfMultiPanelDetected = true,
                    )
                    if (panels.size >= 2) {
                        slicedSheetsCount++
                        totalPanelsCreated += panels.size
                        processedMedia.addAll(panels)
                        continue
                    }
                }
                processedMedia.add(item)
            }

            val merged = _importedMedia.value + processedMedia
            _importedMedia.value = merged
            runSmartMediaMatchingInternal(quiet = true)
            _selectedTab.value = StudioTab.VIDEO

            _statusBanner.value = when {
                slicedSheetsCount > 0 ->
                    "$slicedSheetsCount gambar kolase otomatis dipotong menjadi $totalPanelsCreated panel & dicocokkan ke narasi!"
                fromWhatsAppShare ->
                    "${processedMedia.size} media kiriman siap dianimasikan sebagai GIF cerita & dicocokkan ke narasi."
                else ->
                    "${processedMedia.size} media galeri ditambahkan (total ${merged.size} adegan) & dicocokkan ke narasi."
            }
        }
    }

    fun sliceMediaCollage(
        mediaId: String,
        preset: CollageGridPreset,
        customRows: Int = 0,
        customCols: Int = 0,
    ) {
        viewModelScope.launch {
            val currentList = _importedMedia.value
            val targetIdx = currentList.indexOfFirst { it.id == mediaId }
            if (targetIdx < 0) return@launch
            val target = currentList[targetIdx]
            if (target.isVideo) {
                _statusBanner.value = "Pemotongan kolase hanya untuk gambar."
                return@launch
            }
            val panels = CollageSplitterAndSmartMatcher.sliceCollageImage(
                sourcePath = target.localPath,
                outputDir = fileStorage.getImportedMediaDir(),
                preset = preset,
                customRows = customRows,
                customCols = customCols,
                onlyIfMultiPanelDetected = false,
            )
            if (panels.size < 2) {
                _statusBanner.value = "Kolase tidak terdeteksi otomatis. Pilih pola grid manual (misal 2×2 atau 3×3)."
                return@launch
            }
            val updated = buildList {
                addAll(currentList.subList(0, targetIdx))
                addAll(panels)
                if (targetIdx + 1 < currentList.size) {
                    addAll(currentList.subList(targetIdx + 1, currentList.size))
                }
            }
            _importedMedia.value = updated
            runSmartMediaMatchingInternal(quiet = true)
            _statusBanner.value = "Kolase dipotong menjadi ${panels.size} panel & dicocokkan otomatis dengan narasi!"
        }
    }

    fun runSmartMediaMatching(quiet: Boolean = false) {
        viewModelScope.launch {
            runSmartMediaMatchingInternal(quiet = quiet)
        }
    }

    private suspend fun runSmartMediaMatchingInternal(quiet: Boolean) {
        val currentMedia = _importedMedia.value
        if (currentMedia.isEmpty()) {
            if (!quiet) _statusBanner.value = "Pilih gambar/kolase terlebih dahulu."
            return
        }
        val readyScenes = (_promptAssistState.value as? PromptAssistState.Ready)?.draft?.scenes
        val candidateScenes: List<HistoricalScene> = when {
            !readyScenes.isNullOrEmpty() -> readyScenes
            _parsedPromptScenes.value.size >= 2 -> _parsedPromptScenes.value.map { parsed ->
                HistoricalScene(
                    index = parsed.index,
                    title = parsed.title,
                    visualPrompt = parsed.visualPrompt,
                    narrationText = parsed.narrationText,
                    eraTag = "Nusantara",
                    durationMs = 5000L,
                    characterRole = parsed.characterRole,
                    characterAction = parsed.characterAction,
                    sceneEnvironment = parsed.sceneEnvironment,
                )
            }
            else -> {
                val count = targetVideoCount.value.coerceAtLeast(1)
                val topic = _promptInput.value.trim().ifBlank { "Kisah Sejarah" }
                MultiPromptParser.splitIntoTargetCount(topic, count).map { parsed ->
                    HistoricalScene(
                        index = parsed.index,
                        title = parsed.title,
                        visualPrompt = parsed.visualPrompt,
                        narrationText = parsed.narrationText,
                        eraTag = "Nusantara",
                        durationMs = 5000L,
                        characterRole = parsed.characterRole,
                        characterAction = parsed.characterAction,
                        sceneEnvironment = parsed.sceneEnvironment,
                    )
                }
            }
        }
        if (candidateScenes.isEmpty()) return

        val result = CollageSplitterAndSmartMatcher.matchMediaToScenes(
            importedMedia = currentMedia,
            scenes = candidateScenes,
            useAiVision = !localConfig.value.economyMode,
        )
        _importedMedia.value = result.updatedMedia
        if (!quiet) {
            _statusBanner.value = if (result.usedGeminiVision) {
                "${result.updatedMedia.size} gambar dicocokkan pintar oleh Gemini Vision ke ${candidateScenes.size} adegan narasi!"
            } else {
                "${result.updatedMedia.size} gambar dicocokkan otomatis ke ${candidateScenes.size} adegan narasi!"
            }
        }
    }

    fun updateTextOverlayText(text: String) {
        updateTextOverlay { it.copy(text = text) }
    }

    fun updateTextOverlayColor(colorHex: String) {
        updateTextOverlay { it.copy(colorHex = colorHex) }
    }

    fun updateTextOverlayFont(font: OverlayFontOption) {
        updateTextOverlay { it.copy(font = font) }
    }

    fun toggleTextOverlayBackdrop(enabled: Boolean) {
        updateTextOverlay { it.copy(hasBoxBackdrop = enabled) }
    }

    fun transformTextOverlay(dxFraction: Float, dyFraction: Float, zoomFactor: Float) {
        updateTextOverlay { cur ->
            cur.copy(
                offsetXFraction = (cur.offsetXFraction + dxFraction).coerceIn(0.06f, 0.94f),
                offsetYFraction = (cur.offsetYFraction + dyFraction).coerceIn(0.06f, 0.94f),
                scale = (cur.scale * zoomFactor).coerceIn(0.45f, 3.2f),
            )
        }
    }

    fun resetTextOverlayPosition() {
        updateTextOverlay { cur ->
            cur.copy(
                offsetXFraction = 0.5f,
                offsetYFraction = 0.22f,
                scale = 1.0f,
            )
        }
    }

    private fun updateTextOverlay(transform: (VideoTextOverlay) -> VideoTextOverlay) {
        val next = transform(textOverlay.value)
        _textOverlayOverride.value = next
        overlaySaveJob?.cancel()
        overlaySaveJob = viewModelScope.launch {
            delay(250L)
            settingsDataStore.updateConfig(localConfig.value.copy(textOverlay = next))
        }
    }

    fun removeImportedMedia(id: String) {
        _importedMedia.value = _importedMedia.value.filterNot { it.id == id }
    }

    fun clearImportedMedia() {
        _importedMedia.value = emptyList()
    }

    fun buildGeminiVisualPromptText(): String {
        val draft = (_promptAssistState.value as? PromptAssistState.Ready)?.draft
        val topic = _promptInput.value.trim().ifBlank { "Kisah Sejarah Nusantara" }
        val templateName = _selectedTemplate.value.title
        val count = targetVideoCount.value.coerceAtLeast(1)
        val ratioLabel = selectedAspectRatio.value.shortLabel
        return if (draft != null && draft.scenes.isNotEmpty()) {
            buildString {
                appendLine("Buatkan ${draft.scenes.size} gambar ilustrasi animasi 3D berwarna natural rasio $ratioLabel bergaya $templateName untuk kisah \"${draft.title}\" (tanpa teks):")
                draft.scenes.forEach { sc ->
                    appendLine("${sc.index + 1}. ${sc.visualPrompt}")
                }
            }.trim()
        } else {
            "Buatkan $count gambar ilustrasi bersambung kartun 3D berwarna natural rasio $ratioLabel bergaya $templateName, tanpa teks: $topic"
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun openProjectInPreview(project: VideoProject) {
        _activeProject.value = project
        _selectedTemplate.value = VideoTemplate.fromId(project.templateId)
        _promptInput.value = project.prompt
        _selectedTab.value = StudioTab.VIDEO
    }

    fun resolvePlayableFile(project: VideoProject?): File? {
        if (project == null) return null
        return fileStorage.resolveVideoFile(project.localFileName)
    }

    fun generateHistoricalVideo() {
        val rawPrompt = _promptInput.value.trim()
        if (rawPrompt.isBlank()) {
            _statusBanner.value = "Masukkan tema atau prompt sejarah terlebih dahulu (contoh: Malin Kundang)."
            return
        }

        if (activeGenerationJob?.isActive == true) {
            return
        }

        val template = _selectedTemplate.value
        val activeVoice = selectedVoice.value
        val batchMode = selectedBatchMode.value
        val aspectRatio = selectedAspectRatio.value
        val musicMood = selectedMusicMood.value
        val gifMood = selectedGifMood.value
        val activeOverlay = textOverlay.value.takeIf { it.text.isNotBlank() }
        val parsedScenes = _parsedPromptScenes.value
        val requestedCount = if (parsedScenes.size >= 2) parsedScenes.size else targetVideoCount.value.coerceAtLeast(1)
        val config = localConfig.value.copy(
            narrationVoice = activeVoice,
            batchOutputMode = batchMode,
            targetVideoCount = requestedCount,
            aspectRatio = aspectRatio,
            narrationMusicMood = musicMood,
            gifStoryMood = gifMood,
            textOverlay = textOverlay.value,
        )
        _selectedTab.value = StudioTab.VIDEO
        val activeVoiceLabel = config.selectedCustomVoice?.label ?: activeVoice.label
        val readyDraft = (_promptAssistState.value as? PromptAssistState.Ready)?.draft
        val jobId = "job_${System.currentTimeMillis()}"

        activeGenerationJob = viewModelScope.launch {
            ttsAdapter.stopPreview()
            val fallbackNotices = mutableListOf<String>()
            val workDir = fileStorage.getWorkDir(jobId)
            val epWavFiles = mutableListOf<File>()
            val combinedWavFile = File(fileStorage.getAudioCacheDir(), "${jobId}_full.wav")
            try {
                // Stage 1: Gemini Script & N Prompt Bersambung
                val script: GeneratedScriptResult = if (
                    readyDraft != null &&
                    readyDraft.scenes.size == requestedCount &&
                    (readyDraft.enhancedPrompt.trim() == rawPrompt || rawPrompt.contains(readyDraft.title, ignoreCase = true))
                ) {
                    _renderProgress.value = RenderProgress.Running(
                        stageTitle = "1/4 Memakai $requestedCount Prompt Gemini Siap Pakai",
                        stageDetail = "Menyiapkan ${readyDraft.scenes.size} episode animasi bersambung (${readyDraft.title})...",
                        progress = 0.12f,
                    )
                    readyDraft
                } else {
                    _renderProgress.value = RenderProgress.Running(
                        stageTitle = "1/4 Membuat $requestedCount Prompt & Naskah Bersambung",
                        stageDetail = if (config.economyMode) {
                            "Gemini Flash-Lite menyusun $requestedCount adegan cerita bersambung..."
                        } else {
                            "Menghubungi Gemini AI untuk merangkai $requestedCount episode bersambung..."
                        },
                        progress = 0.10f,
                    )
                    scriptGenerator.generateScript(
                        prompt = rawPrompt,
                        template = template,
                        economyMode = config.economyMode,
                        sceneCount = requestedCount,
                    )
                }

                val scenes = script.scenes.take(requestedCount)
                val totalParts = scenes.size.coerceAtLeast(1)

                // Stage 2: TTS / Custom Voice Narration per Episode
                val epDurations = mutableListOf<Long>()
                val epCuesList = mutableListOf<List<SubtitleCue>>()
                val audioNotices = linkedSetOf<String>()

                scenes.forEachIndexed { idx, scene ->
                    val ttsFraction = 0.16f + (idx.toFloat() / totalParts.toFloat()) * 0.22f
                    _renderProgress.value = RenderProgress.Running(
                        stageTitle = "2/4 Menyiapkan Suara Bagian ${idx + 1}/$totalParts",
                        stageDetail = "Suara $activeVoiceLabel: ${scene.title}...",
                        progress = ttsFraction,
                    )
                    val epWav = File(fileStorage.getAudioCacheDir(), "${jobId}_ep${idx + 1}.wav")
                    val epTargetMs = scene.durationMs.coerceIn(4500L, 15_000L)
                    val ttsResult = ttsAdapter.synthesizeNarration(
                        text = scene.narrationText,
                        targetDurationMs = epTargetMs,
                        config = config,
                        outputWavFile = epWav,
                        sceneIndex = idx,
                    )
                    ttsResult.notice?.let { audioNotices.add(it) }
                    val actualDur = ttsResult.durationMs.coerceIn(4500L, 18_000L)
                    epWavFiles.add(ttsResult.wavFile)
                    epDurations.add(actualDur)
                    epCuesList.add(splitNarrationIntoCues(scene.narrationText, actualDur))
                }
                fallbackNotices.addAll(audioNotices)

                // Stage 3: Visual Scenes (Kartun 3D Natural / Galeri / API)
                _renderProgress.value = RenderProgress.Running(
                    stageTitle = "3/4 Menyiapkan Visual $totalParts Adegan Bersambung",
                    stageDetail = "Membuat $totalParts latar warna natural bergaya ${template.title}...",
                    progress = 0.44f,
                )
                val customMedia = _importedMedia.value
                val visualResult = videoVisualAdapter.prepareVisualAssets(
                    scenes = scenes,
                    template = template,
                    config = config,
                    workDir = workDir,
                    importedMedia = customMedia,
                )
                visualResult.updatedCreditKeys?.let { updatedKeys ->
                    settingsDataStore.updateConfig(localConfig.value.copy(creditKeys = updatedKeys))
                }
                visualResult.notice?.let { fallbackNotices.add(it) }

                val fontOpt = config.captionFont
                val posOpt = config.captionPosition
                val boxOpt = CaptionBoxStyleOption.PILL_DARK
                val sizeSp = 18
                val colorHex = "#FFF7E6"

                val includeSeparate = batchMode == BatchOutputMode.SEPARATE_FIVE || batchMode == BatchOutputMode.BOTH
                val includeCombined = batchMode == BatchOutputMode.COMBINED_ONE || batchMode == BatchOutputMode.BOTH
                val totalEncodeJobs = (if (includeSeparate) totalParts else 0) + (if (includeCombined) 1 else 0)
                var completedEncodeJobs = 0

                val separateProjects = mutableListOf<VideoProject>()
                var combinedProject: VideoProject? = null

                try {
                    // Render 5 video episode terpisah bersambung
                    if (includeSeparate) {
                        for (idx in 0 until totalParts) {
                            val scene = scenes[idx]
                            val asset = visualResult.assets.getOrElse(idx) { visualResult.assets.first() }
                            val epDur = epDurations[idx]
                            val epCues = epCuesList[idx]
                            val epFileName = "kisah_${System.currentTimeMillis()}_p${idx + 1}.mp4"
                            val epMp4 = File(fileStorage.getVideosDir(), epFileName)
                            val epTitle = "[${idx + 1}/$totalParts] ${script.title} — ${scene.title}".take(150)

                            val epSpec = Mp4RenderSpec(
                                title = epTitle,
                                eraLabel = scene.eraTag.ifBlank { script.eraLabel },
                                template = template,
                                assets = listOf(asset),
                                subtitles = epCues,
                                wavAudioFile = epWavFiles[idx],
                                totalDurationMs = epDur,
                                captionFont = fontOpt,
                                captionPosition = posOpt,
                                captionSizeSp = sizeSp,
                                captionColorHex = colorHex,
                                captionBoxStyle = boxOpt,
                                outputMp4File = epMp4,
                                aspectRatio = config.aspectRatio,
                                textOverlay = activeOverlay,
                            )

                            val jobIndexBase = completedEncodeJobs
                            mp4Assembler.assembleMp4(epSpec) { encodeFraction ->
                                val batchFrac = (jobIndexBase + encodeFraction) / totalEncodeJobs.coerceAtLeast(1)
                                _renderProgress.value = RenderProgress.Running(
                                    stageTitle = "4/4 Merakit Video ${idx + 1}/$totalParts",
                                    stageDetail = "${scene.title} • Kartun 3D berwarna natural...",
                                    progress = 0.48f + batchFrac * 0.44f,
                                )
                            }
                            completedEncodeJobs++

                            val epProject = VideoProject(
                                userId = currentUserId,
                                title = epTitle,
                                prompt = scene.visualPrompt.take(500).ifBlank { rawPrompt },
                                eraLabel = scene.eraTag.ifBlank { script.eraLabel },
                                templateId = template.id,
                                narrationScript = scene.narrationText,
                                subtitles = epCues,
                                captionFont = fontOpt.id,
                                captionPosition = posOpt.id,
                                captionSizeSp = sizeSp.toLong(),
                                captionColorHex = colorHex,
                                captionBoxStyle = boxOpt.id,
                                durationMs = epDur,
                                localFileName = epFileName,
                                generationSource = script.source,
                            )
                            val savedId = repository.createVideoProject(currentUserId, epProject)
                                .getOrElse { err ->
                                    throw IllegalStateException("Episode ${idx + 1} selesai dibuat, tetapi gagal disimpan: ${err.message}")
                                }
                            separateProjects.add(epProject.copy(id = savedId))
                        }
                    }

                    // Render 1 video gabungan utuh (N adegan menjadi 1 cerita penuh)
                    if (includeCombined) {
                        combineWavsTo44100Mono(
                            wavFiles = epWavFiles,
                            durationsMs = epDurations,
                            outputWavFile = combinedWavFile,
                        )
                        val combinedDurationMs = epDurations.sum().coerceIn(6000L, 600_000L)
                        var cursorMs = 0L
                        val combinedCues = mutableListOf<SubtitleCue>()
                        epCuesList.forEachIndexed { idx, cues ->
                            val epDur = epDurations[idx]
                            cues.forEach { cue ->
                                combinedCues.add(
                                    cue.copy(
                                        startMs = cursorMs + cue.startMs,
                                        endMs = (cursorMs + cue.endMs).coerceAtMost(cursorMs + epDur),
                                    )
                                )
                            }
                            cursorMs += epDur
                        }
                        val trimmedCues = if (combinedCues.size > 30) {
                            val sampled = (0 until 30).map { i ->
                                val srcIdx = ((i.toDouble() * combinedCues.size) / 30.0)
                                    .toInt()
                                    .coerceIn(0, combinedCues.lastIndex)
                                combinedCues[srcIdx]
                            }
                            recalibrateSubtitles(sampled, combinedDurationMs)
                        } else {
                            combinedCues
                        }

                        val combinedFileName = "kisah_${System.currentTimeMillis()}_full.mp4"
                        val combinedMp4 = File(fileStorage.getVideosDir(), combinedFileName)
                        val combinedTitle = if (batchMode == BatchOutputMode.BOTH) {
                            "[Gabungan $totalParts Video] ${script.title}".take(150)
                        } else {
                            script.title.take(150)
                        }

                        val fullSpec = Mp4RenderSpec(
                            title = combinedTitle,
                            eraLabel = script.eraLabel,
                            template = template,
                            assets = visualResult.assets,
                            subtitles = trimmedCues,
                            wavAudioFile = combinedWavFile,
                            totalDurationMs = combinedDurationMs,
                            captionFont = fontOpt,
                            captionPosition = posOpt,
                            captionSizeSp = sizeSp,
                            captionColorHex = colorHex,
                            captionBoxStyle = boxOpt,
                            outputMp4File = combinedMp4,
                            aspectRatio = config.aspectRatio,
                            textOverlay = activeOverlay,
                        )

                        val jobIndexBase = completedEncodeJobs
                        mp4Assembler.assembleMp4(fullSpec) { encodeFraction ->
                            val batchFrac = (jobIndexBase + encodeFraction) / totalEncodeJobs.coerceAtLeast(1)
                            _renderProgress.value = RenderProgress.Running(
                                stageTitle = "4/4 Merakit Video Gabungan Utuh",
                                stageDetail = "Menyatukan $totalParts adegan bersambung menjadi 1 MP4 penuh...",
                                progress = 0.48f + batchFrac * 0.46f,
                            )
                        }

                        val fullProject = VideoProject(
                            userId = currentUserId,
                            title = combinedTitle,
                            prompt = rawPrompt,
                            eraLabel = script.eraLabel,
                            templateId = template.id,
                            narrationScript = scenes.joinToString("\n\n") { it.narrationText }.take(4000),
                            subtitles = trimmedCues,
                            captionFont = fontOpt.id,
                            captionPosition = posOpt.id,
                            captionSizeSp = sizeSp.toLong(),
                            captionColorHex = colorHex,
                            captionBoxStyle = boxOpt.id,
                            durationMs = combinedDurationMs,
                            localFileName = combinedFileName,
                            generationSource = script.source,
                        )
                        val savedId = repository.createVideoProject(currentUserId, fullProject)
                            .getOrElse { err ->
                                throw IllegalStateException("Video gabungan selesai dibuat, tetapi gagal disimpan: ${err.message}")
                            }
                        combinedProject = fullProject.copy(id = savedId)
                    }
                } finally {
                    visualResult.assets.forEach { asset ->
                        asset.motionFrames?.forEach { if (!it.isRecycled) it.recycle() }
                        if (!asset.bitmap.isRecycled) asset.bitmap.recycle()
                    }
                }

                val batchList = buildList {
                    combinedProject?.let { add(it) }
                    addAll(separateProjects)
                }
                _lastGeneratedBatch.value = batchList
                _activeProject.value = batchList.firstOrNull()

                val summaryMessage = when (batchMode) {
                    BatchOutputMode.BOTH ->
                        "$totalParts video bersambung + 1 video gabungan \"${script.title}\" berhasil dibuat!"
                    BatchOutputMode.SEPARATE_FIVE ->
                        "$totalParts video episode bersambung \"${script.title}\" berhasil dibuat!"
                    BatchOutputMode.COMBINED_ONE ->
                        "Video gabungan $totalParts bagian \"${script.title}\" berhasil dibuat!"
                }
                _renderProgress.value = RenderProgress.Completed(
                    message = summaryMessage,
                    fallbackNote = fallbackNotices.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video generation failed", e)
                _renderProgress.value = RenderProgress.Failed(
                    e.localizedMessage ?: "Gagal membuat video sejarah."
                )
            } finally {
                workDir.deleteRecursively()
                epWavFiles.forEach { runCatching { it.delete() } }
                runCatching { combinedWavFile.delete() }
            }
        }
    }

    fun applyCaptionsAndRerender(
        project: VideoProject,
        updatedTitle: String,
        updatedNarration: String,
        updatedCues: List<SubtitleCue>,
        font: CaptionFontOption,
        position: CaptionPositionOption,
        sizeSp: Int,
        colorHex: String,
        boxStyle: CaptionBoxStyleOption,
    ) {
        if (activeGenerationJob?.isActive == true) return
        val config = localConfig.value.copy(narrationVoice = selectedVoice.value)
        val template = VideoTemplate.fromId(project.templateId)
        val jobId = "rerender_${System.currentTimeMillis()}"

        activeGenerationJob = viewModelScope.launch {
            try {
                _renderProgress.value = RenderProgress.Running(
                    stageTitle = "Memperbarui Teks Otomatis",
                    stageDetail = "Menyelaraskan narasi & merender ulang MP4...",
                    progress = 0.18f,
                )

                val cleanNarration = updatedNarration.trim().ifBlank { project.narrationScript }
                val cleanCues = updatedCues.ifEmpty {
                    splitNarrationIntoCues(cleanNarration, project.durationMs)
                }

                val wavFile = File(fileStorage.getAudioCacheDir(), "$jobId.wav")
                val ttsResult = ttsAdapter.synthesizeNarration(
                    text = cleanNarration,
                    targetDurationMs = project.durationMs,
                    config = config,
                    outputWavFile = wavFile,
                )

                val finalDurationMs = ttsResult.durationMs.coerceIn(6000L, 60_000L)
                val syncedCues = recalibrateSubtitles(cleanCues, finalDurationMs)

                val scenes = syncedCues.mapIndexed { idx, cue ->
                    HistoricalScene(
                        index = idx,
                        title = updatedTitle.ifBlank { project.title },
                        visualPrompt = project.prompt,
                        narrationText = cue.text,
                        eraTag = project.eraLabel,
                        durationMs = (cue.endMs - cue.startMs).coerceAtLeast(1500L),
                    )
                }

                val workDir = fileStorage.getWorkDir(jobId)
                val visualResult = videoVisualAdapter.prepareVisualAssets(
                    scenes = scenes,
                    template = template,
                    config = config.copy(economyMode = true), // Reuse fast historical visual renderer on caption edit
                    workDir = workDir,
                )

                val newFileName = "kisah_${System.currentTimeMillis()}.mp4"
                val outputMp4 = File(fileStorage.getVideosDir(), newFileName)

                val spec = Mp4RenderSpec(
                    title = updatedTitle.ifBlank { project.title },
                    eraLabel = project.eraLabel,
                    template = template,
                    assets = visualResult.assets,
                    subtitles = syncedCues,
                    wavAudioFile = ttsResult.wavFile,
                    totalDurationMs = finalDurationMs,
                    captionFont = font,
                    captionPosition = position,
                    captionSizeSp = sizeSp,
                    captionColorHex = colorHex,
                    captionBoxStyle = boxStyle,
                    outputMp4File = outputMp4,
                    aspectRatio = selectedAspectRatio.value,
                    textOverlay = textOverlay.value.takeIf { it.text.isNotBlank() },
                )

                mp4Assembler.assembleMp4(spec) { p ->
                    _renderProgress.value = RenderProgress.Running(
                        stageTitle = "Merender Ulang MP4 + Subtitle",
                        stageDetail = "Menerapkan gaya ${font.label} (${position.label})...",
                        progress = 0.30f + p * 0.65f,
                    )
                }

                visualResult.assets.forEach { it.bitmap.recycle() }
                workDir.deleteRecursively()

                val oldFileName = project.localFileName
                val updatedProject = project.copy(
                    title = updatedTitle.trim().take(150).ifBlank { project.title },
                    narrationScript = cleanNarration,
                    subtitles = syncedCues,
                    captionFont = font.id,
                    captionPosition = position.id,
                    captionSizeSp = sizeSp.toLong(),
                    captionColorHex = colorHex,
                    captionBoxStyle = boxStyle.id,
                    durationMs = finalDurationMs,
                    localFileName = newFileName,
                )

                if (project.id.isNotBlank()) {
                    val res = repository.updateVideoProject(currentUserId, project.id, updatedProject)
                    if (res.isFailure) {
                        _statusBanner.value = "MP4 diperbarui lokal, gagal sinkronisasi cloud: ${res.exceptionOrNull()?.message}"
                    }
                }
                if (oldFileName.isNotBlank() && oldFileName != newFileName) {
                    fileStorage.deleteLocalVideo(oldFileName)
                }

                _activeProject.value = updatedProject
                _renderProgress.value = RenderProgress.Completed(
                    message = "Teks Otomatis diterapkan & MP4 berhasil dirender ulang!"
                )
                _selectedTab.value = StudioTab.VIDEO
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Caption rerender failed", e)
                _renderProgress.value = RenderProgress.Failed(
                    e.localizedMessage ?: "Gagal merender ulang subtitle MP4."
                )
            }
        }
    }

    fun downloadProjectMp4(project: VideoProject) {
        viewModelScope.launch {
            val res = fileStorage.exportToDeviceGallery(project.localFileName, project.title)
            _statusBanner.value = res.fold(
                onSuccess = { msg -> "Berhasil diunduh: $msg" },
                onFailure = { err -> "Gagal mengunduh MP4: ${err.message}" },
            )
        }
    }

    fun downloadAllBatchProjects() {
        val list = _lastGeneratedBatch.value
        if (list.isEmpty()) return
        viewModelScope.launch {
            var successCount = 0
            list.forEach { proj ->
                val res = fileStorage.exportToDeviceGallery(proj.localFileName, proj.title)
                if (res.isSuccess) successCount++
            }
            _statusBanner.value = if (successCount == list.size) {
                "Semua $successCount video MP4 disimpan ke folder Movies/KisahLayar."
            } else {
                "$successCount dari ${list.size} video berhasil diunduh ke Galeri."
            }
        }
    }

    fun buildShareIntent(project: VideoProject): Intent? =
        fileStorage.buildShareIntent(project.localFileName, project.title)

    fun deleteProject(project: VideoProject) {
        viewModelScope.launch {
            fileStorage.deleteLocalVideo(project.localFileName)
            if (project.id.isNotBlank()) {
                val res = repository.deleteVideoProject(currentUserId, project.id)
                if (res.isFailure) {
                    _statusBanner.value = "Gagal menghapus dari cloud: ${res.exceptionOrNull()?.message}"
                    return@launch
                }
            }
            _lastGeneratedBatch.value = _lastGeneratedBatch.value.filterNot { it.id == project.id }
            if (_activeProject.value?.id == project.id) {
                _activeProject.value = _lastGeneratedBatch.value.firstOrNull()
            }
            _statusBanner.value = "Video \"${project.title}\" dihapus."
        }
    }

    fun saveSettings(newConfig: LocalApiConfig) {
        viewModelScope.launch {
            _selectedVoice.value = newConfig.narrationVoice
            settingsDataStore.updateConfig(newConfig)
            _selectedTemplate.value = VideoTemplate.fromId(newConfig.defaultTemplateId)
            val cloudVideoProvider = when (newConfig.videoProvider) {
                VideoProviderOption.VIDOGRID_API,
                VideoProviderOption.KIE_AI -> VideoProviderOption.LUMA_COMPATIBLE.id
                else -> newConfig.videoProvider.id
            }
            val cloudPrefs = UserPreferences(
                userId = currentUserId,
                economyMode = newConfig.economyMode,
                defaultTemplateId = newConfig.defaultTemplateId,
                ttsProvider = newConfig.ttsProvider.id,
                videoProvider = cloudVideoProvider,
                captionFont = newConfig.captionFont.id,
                captionPosition = newConfig.captionPosition.id,
            )
            val res = repository.savePreferences(currentUserId, cloudPrefs)
            _statusBanner.value = if (res.isSuccess) {
                "Pengaturan API, Mode Hemat & Template tersimpan."
            } else {
                "Tersimpan di perangkat (sinkronisasi cloud tertunda: ${res.exceptionOrNull()?.message})."
            }
        }
    }

    fun addCreditKey(
        label: String,
        provider: VideoProviderOption,
        apiKey: String,
        manualCredits: Double,
        endpoint: String = provider.defaultEndpoint,
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            _statusBanner.value = "Masukkan API Key terlebih dahulu."
            return
        }
        viewModelScope.launch {
            val currentCfg = localConfig.value
            val cleanEndpoint = endpoint.trim().ifBlank { provider.defaultEndpoint }
            val cleanLabel = label.trim().ifBlank {
                val prefix = when (provider) {
                    VideoProviderOption.KIE_AI -> "Kie.ai"
                    VideoProviderOption.VIDOGRID_API -> "VidoGrid"
                    VideoProviderOption.RUNWAY_COMPATIBLE -> "Runway"
                    VideoProviderOption.LUMA_COMPATIBLE -> "Luma"
                    VideoProviderOption.FALLBACK_CANVAS -> "Kunci"
                }
                "$prefix #${currentCfg.creditKeys.size + 1}"
            }

            var resolvedCredits = manualCredits.coerceAtLeast(0.0)
            var syncedAt = 0L
            var syncWarning: String? = null

            if (provider == VideoProviderOption.KIE_AI) {
                _isRefreshingCredits.value = true
                try {
                    val res = videoVisualAdapter.fetchKieAiCreditBalance(cleanKey)
                    res.onSuccess { live ->
                        resolvedCredits = live
                        syncedAt = System.currentTimeMillis()
                    }.onFailure { err ->
                        syncWarning = err.message
                    }
                } finally {
                    _isRefreshingCredits.value = false
                }
            }

            val entry = ApiKeyCreditEntry(
                id = "key_${System.currentTimeMillis()}",
                label = cleanLabel,
                provider = provider,
                apiKey = cleanKey,
                endpoint = cleanEndpoint,
                credits = resolvedCredits,
                isActive = true,
                lastSyncedAtMs = syncedAt,
            )

            val updatedList = currentCfg.creditKeys + entry
            val updatedCfg = currentCfg.copy(
                creditKeys = updatedList,
                videoProvider = if (currentCfg.videoProvider == VideoProviderOption.FALLBACK_CANVAS) provider else currentCfg.videoProvider,
                videoApiKey = if (currentCfg.videoApiKey.isBlank()) cleanKey else currentCfg.videoApiKey,
                videoEndpoint = if (currentCfg.videoEndpoint.isBlank()) cleanEndpoint else currentCfg.videoEndpoint,
            )
            settingsDataStore.updateConfig(updatedCfg)

            val creditStr = formatCreditCount(resolvedCredits)
            _statusBanner.value = if (provider == VideoProviderOption.VIDOGRID_API && resolvedCredits <= 0.0) {
                "Kunci \"$cleanLabel\" ditambahkan (0 kredit — tetap aktif untuk mode ${currentCfg.vidogridModel.shortName})."
            } else if (syncWarning == null) {
                "Kunci \"$cleanLabel\" ditambahkan ($creditStr kredit). Total semua kunci: ${formatCreditCount(updatedCfg.totalAvailableCredits)} kredit."
            } else {
                "Kunci \"$cleanLabel\" disimpan ($creditStr kredit manual; cek Kie.ai: $syncWarning)."
            }
        }
    }

    fun saveTtsKey(
        provider: TtsProviderOption,
        apiKey: String,
        endpoint: String,
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            _statusBanner.value = "Masukkan API Key TTS terlebih dahulu."
            return
        }
        viewModelScope.launch {
            val cleanEndpoint = endpoint.trim().ifBlank { provider.defaultEndpoint }
            val updatedCfg = localConfig.value.copy(
                ttsProvider = provider,
                ttsApiKey = cleanKey,
                ttsEndpoint = cleanEndpoint,
            )
            settingsDataStore.updateConfig(updatedCfg)
            _statusBanner.value = "Kunci suara ${provider.label} disimpan & diaktifkan."
        }
    }

    fun toggleTtsKeyActive(preferredProvider: TtsProviderOption) {
        viewModelScope.launch {
            val current = localConfig.value
            val nextProvider = if (current.ttsProvider == TtsProviderOption.ANDROID_NATIVE) {
                if (preferredProvider == TtsProviderOption.ANDROID_NATIVE) TtsProviderOption.ELEVENLABS else preferredProvider
            } else {
                TtsProviderOption.ANDROID_NATIVE
            }
            settingsDataStore.updateConfig(current.copy(ttsProvider = nextProvider))
        }
    }

    fun clearTtsKey() {
        viewModelScope.launch {
            val updated = localConfig.value.copy(
                ttsProvider = TtsProviderOption.ANDROID_NATIVE,
                ttsApiKey = "",
                ttsEndpoint = "",
            )
            settingsDataStore.updateConfig(updated)
            _statusBanner.value = "Kunci TTS dihapus; kembali ke TTS perangkat Android gratis."
        }
    }

    fun updateVidoGridModel(model: VidoGridModelOption) {
        viewModelScope.launch {
            settingsDataStore.updateConfig(localConfig.value.copy(vidogridModel = model))
        }
    }

    fun toggleCreditKeyActive(keyId: String) {
        viewModelScope.launch {
            val currentCfg = localConfig.value
            val updated = currentCfg.creditKeys.map { entry ->
                if (entry.id == keyId) entry.copy(isActive = !entry.isActive) else entry
            }
            settingsDataStore.updateConfig(currentCfg.copy(creditKeys = updated))
        }
    }

    fun removeCreditKey(keyId: String) {
        viewModelScope.launch {
            val currentCfg = localConfig.value
            val target = currentCfg.creditKeys.firstOrNull { it.id == keyId }
            val updated = currentCfg.creditKeys.filterNot { it.id == keyId }
            settingsDataStore.updateConfig(currentCfg.copy(creditKeys = updated))
            if (target != null) {
                _statusBanner.value = "Kunci \"${target.label}\" dihapus dari dompet kredit."
            }
        }
    }

    fun updateCreditsPerScene(costPerScene: Double) {
        viewModelScope.launch {
            val sanitized = costPerScene.coerceIn(1.0, 200.0)
            settingsDataStore.updateConfig(localConfig.value.copy(creditsPerScene = sanitized))
        }
    }

    fun refreshAllCreditBalances() {
        if (_isRefreshingCredits.value) return
        viewModelScope.launch {
            val currentCfg = localConfig.value
            if (currentCfg.creditKeys.isEmpty()) {
                _statusBanner.value = "Belum ada kunci API di dompet kredit. Tambahkan kunci di Pengaturan."
                return@launch
            }
            val kieIndices = currentCfg.creditKeys.indices.filter {
                currentCfg.creditKeys[it].provider == VideoProviderOption.KIE_AI &&
                    currentCfg.creditKeys[it].apiKey.isNotBlank()
            }
            if (kieIndices.isEmpty()) {
                _statusBanner.value = "Total kredit semua kunci aktif: ${formatCreditCount(currentCfg.totalAvailableCredits)} kredit (input manual)."
                return@launch
            }
            _isRefreshingCredits.value = true
            try {
                val mutableList = currentCfg.creditKeys.toMutableList()
                var successCount = 0
                var lastErr: String? = null
                for (idx in kieIndices) {
                    val entry = mutableList[idx]
                    videoVisualAdapter.fetchKieAiCreditBalance(entry.apiKey)
                        .onSuccess { liveCredits ->
                            mutableList[idx] = entry.copy(
                                credits = liveCredits,
                                lastSyncedAtMs = System.currentTimeMillis(),
                            )
                            successCount++
                        }
                        .onFailure { err ->
                            lastErr = err.message
                        }
                }
                val updatedCfg = currentCfg.copy(creditKeys = mutableList)
                settingsDataStore.updateConfig(updatedCfg)
                val totalStr = formatCreditCount(updatedCfg.totalAvailableCredits)
                _statusBanner.value = if (successCount > 0) {
                    "$successCount kunci Kie.ai disinkronkan. Total kredit aktif: $totalStr kredit."
                } else {
                    "Gagal cek saldo Kie.ai (${lastErr ?: "periksa koneksi/key"}). Total tersimpan: $totalStr kredit."
                }
            } finally {
                _isRefreshingCredits.value = false
            }
        }
    }

    private fun formatCreditCount(value: Double): String =
        java.lang.String.format(java.util.Locale.US, "%.1f", value).removeSuffix(".0")

    fun splitNarrationIntoCues(narration: String, totalDurationMs: Long): List<SubtitleCue> {
        val rawSentences = narration.split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val lines = if (rawSentences.isEmpty()) {
            listOf(narration.trim().ifBlank { "Kisah sejarah Nusantara." })
        } else {
            rawSentences.take(20)
        }
        val sliceMs = (totalDurationMs / lines.size).coerceAtLeast(1500L)
        return lines.mapIndexed { idx, line ->
            val start = idx * sliceMs
            val end = if (idx == lines.lastIndex) totalDurationMs.coerceAtLeast(start + 1500L) else (idx + 1) * sliceMs
            SubtitleCue(startMs = start, endMs = end, text = line)
        }
    }

    private fun recalibrateSubtitles(cues: List<SubtitleCue>, totalDurationMs: Long): List<SubtitleCue> {
        if (cues.isEmpty()) return emptyList()
        val oldTotal = cues.maxOf { it.endMs }.coerceAtLeast(1000L)
        return cues.mapIndexed { idx, cue ->
            val start = (cue.startMs * totalDurationMs) / oldTotal
            val end = if (idx == cues.lastIndex) {
                totalDurationMs
            } else {
                ((cue.endMs * totalDurationMs) / oldTotal).coerceAtLeast(start + 400L)
            }
            cue.copy(startMs = start, endMs = end)
        }
    }

    private fun combineWavsTo44100Mono(
        wavFiles: List<File>,
        durationsMs: List<Long>,
        outputWavFile: File,
    ) {
        val targetRate = 44100
        val outStream = ByteArrayOutputStream()
        wavFiles.forEachIndexed { idx, wavFile ->
            val targetDurMs = durationsMs.getOrElse(idx) { 5000L }.coerceAtLeast(1000L)
            val targetCount = ((targetDurMs * targetRate) / 1000L).toInt().coerceAtLeast(targetRate)
            val resampled = ShortArray(targetCount)

            if (wavFile.exists() && wavFile.length() > 44L) {
                runCatching {
                    val bytes = wavFile.readBytes()
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    val channels = bb.getShort(22).toInt().coerceIn(1, 2)
                    val srcRate = bb.getInt(24).coerceIn(8000, 96000)

                    var dataOffset = 44
                    var dataSize = (bytes.size - 44).coerceAtLeast(0)
                    var pos = 12
                    while (pos + 8 <= bytes.size) {
                        val chunkId = String(bytes, pos, 4)
                        val chunkSize = bb.getInt(pos + 4).coerceAtLeast(0)
                        if (chunkId == "data") {
                            dataOffset = pos + 8
                            dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
                            break
                        }
                        pos += 8 + chunkSize
                    }

                    val srcFrameCount = dataSize / (2 * channels)
                    if (srcFrameCount > 0) {
                        val srcMono = ShortArray(srcFrameCount)
                        for (i in 0 until srcFrameCount) {
                            val byteIdx = dataOffset + i * 2 * channels
                            if (byteIdx + 1 < bytes.size) {
                                srcMono[i] = bb.getShort(byteIdx)
                            }
                        }
                        val ratio = srcRate.toDouble() / targetRate.toDouble()
                        val copyCount = ((srcFrameCount.toDouble() / ratio).toInt()).coerceAtMost(targetCount)
                        for (i in 0 until copyCount) {
                            val srcPos = i * ratio
                            val i0 = srcPos.toInt().coerceIn(0, srcFrameCount - 1)
                            val i1 = (i0 + 1).coerceIn(0, srcFrameCount - 1)
                            val frac = srcPos - i0
                            val sample = srcMono[i0] * (1.0 - frac) + srcMono[i1] * frac
                            resampled[i] = sample.roundToInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                        }
                    }
                }
            }

            val chunkBytes = ByteArray(resampled.size * 2)
            val outBb = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in resampled) {
                outBb.putShort(sample)
            }
            outStream.write(chunkBytes)
        }

        ModularNarrationTtsAdapter.writePcm16Wav(
            outputFile = outputWavFile,
            pcmData = outStream.toByteArray(),
            sampleRate = targetRate,
            channels = 1,
        )
    }

    override fun onCleared() {
        super.onCleared()
        ttsAdapter.stopPreview()
    }
}
