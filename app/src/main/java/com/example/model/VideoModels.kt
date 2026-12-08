package com.example.model

import androidx.annotation.Keep
import androidx.annotation.RawRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SubtitleCue(
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val text: String = "",
)

enum class VideoTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val primaryHex: Long,
    val accentHex: Long,
    val borderStyleName: String,
) {
    SINEMATIK(
        id = "sinematik",
        title = "Animasi 3D Natural",
        subtitle = "Kartun 3D berwarna cerah, langit biru & alami",
        primaryHex = 0xFF1F4E78,
        accentHex = 0xFF4BA3E3,
        borderStyleName = "Layar Natural 3D",
    ),
    KLASIK(
        id = "klasik",
        title = "Kartun Klasik",
        subtitle = "Ilustrasi cerita hangat & bingkai elegan",
        primaryHex = 0xFF281D15,
        accentHex = 0xFFD98A4E,
        borderStyleName = "Pigura Klasik",
    ),
    DOKUMENTER(
        id = "dokumenter",
        title = "Dokumenter Sejarah",
        subtitle = "Warna alami + penanda kronik waktu",
        primaryHex = 0xFF1E2930,
        accentHex = 0xFF8AB6D6,
        borderStyleName = "Arsip Kronik",
    ),
    WAYANG(
        id = "wayang",
        title = "Nusantara Cerah",
        subtitle = "Latar Nusantara berwarna & ornamen gunungan",
        primaryHex = 0xFF1D3B2A,
        accentHex = 0xFFF2C96B,
        borderStyleName = "Ornamen Nusantara",
    );

    companion object {
        fun fromId(id: String): VideoTemplate =
            entries.firstOrNull { it.id == id } ?: SINEMATIK
    }
}

enum class CaptionFontOption(val id: String, val label: String) {
    CINZEL("Cinzel", "Cinzel (Epik Sejarah)"),
    JAKARTA("Plus Jakarta Sans", "Plus Jakarta (Modern)"),
    MONO("JetBrains Mono", "JetBrains Mono (Arsip)");

    companion object {
        fun fromId(id: String): CaptionFontOption =
            entries.firstOrNull { it.id == id } ?: CINZEL
    }
}

enum class CaptionPositionOption(val id: String, val label: String) {
    BOTTOM("BOTTOM", "Bawah"),
    CENTER("CENTER", "Tengah"),
    TOP("TOP", "Atas");

    companion object {
        fun fromId(id: String): CaptionPositionOption =
            entries.firstOrNull { it.id == id } ?: BOTTOM
    }
}

enum class CaptionBoxStyleOption(val id: String, val label: String) {
    PILL_DARK("PILL_DARK", "Kapsul Gelap"),
    HIGHLIGHT_GOLD("HIGHLIGHT_GOLD", "Sorot Emas"),
    MINIMAL_SHADOW("MINIMAL_SHADOW", "Bayangan Halus");

    companion object {
        fun fromId(id: String): CaptionBoxStyleOption =
            entries.firstOrNull { it.id == id } ?: PILL_DARK
    }
}

enum class TtsProviderOption(val id: String, val label: String, val defaultEndpoint: String) {
    ANDROID_NATIVE(
        id = "ANDROID_NATIVE",
        label = "TTS Perangkat Android (Gratis / Offline)",
        defaultEndpoint = "",
    ),
    ELEVENLABS(
        id = "ELEVENLABS",
        label = "ElevenLabs TTS API",
        defaultEndpoint = "https://api.elevenlabs.io/v1/text-to-speech/EXAVITQu4vr4xnSDxMaL",
    ),
    OPENAI_COMPATIBLE(
        id = "OPENAI_COMPATIBLE",
        label = "OpenAI / Custom TTS Endpoint",
        defaultEndpoint = "https://api.openai.com/v1/audio/speech",
    );

    companion object {
        fun fromId(id: String): TtsProviderOption =
            entries.firstOrNull { it.id == id } ?: ANDROID_NATIVE
    }
}

enum class VideoProviderOption(val id: String, val label: String, val defaultEndpoint: String) {
    FALLBACK_CANVAS(
        id = "FALLBACK_CANVAS",
        label = "Studio Kanvas Sejarah Lokal (Gratis / Tanpa Kuota)",
        defaultEndpoint = "",
    ),
    KIE_AI(
        id = "KIE_AI",
        label = "Kie.ai API (Veo 3.1 / Multi-Model)",
        defaultEndpoint = "https://api.kie.ai/api/v1/veo/generate",
    ),
    RUNWAY_COMPATIBLE(
        id = "RUNWAY_COMPATIBLE",
        label = "Runway-Compatible Text-to-Video API",
        defaultEndpoint = "https://api.dev.runwayml.com/v1/text_to_video",
    ),
    LUMA_COMPATIBLE(
        id = "LUMA_COMPATIBLE",
        label = "Luma / Custom Video Generation API",
        defaultEndpoint = "https://api.lumalabs.ai/dream-machine/v1/generations",
    ),
    VIDOGRID_API(
        id = "VIDOGRID_API",
        label = "VidoGrid Multi-Model API (Veo / Grok / Muse)",
        defaultEndpoint = "https://api.vidogrid.ai/v1/videos/generate",
    );

    companion object {
        fun fromId(id: String): VideoProviderOption =
            entries.firstOrNull { it.id == id } ?: FALLBACK_CANVAS
    }
}

enum class VidoGridModelOption(
    val id: String,
    val shortName: String,
    val label: String,
    val apiModelId: String,
) {
    VEO_3(
        id = "veo3",
        shortName = "Veo 3",
        label = "Veo 3 (Gratis walau 0 kredit)",
        apiModelId = "veo-3.1",
    ),
    GROK(
        id = "grok",
        shortName = "Grok",
        label = "Grok (Gratis walau 0 kredit)",
        apiModelId = "grok-video",
    );

    companion object {
        fun fromId(id: String): VidoGridModelOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: VEO_3
    }
}

data class ApiKeyCreditEntry(
    val id: String,
    val label: String,
    val provider: VideoProviderOption = VideoProviderOption.KIE_AI,
    val apiKey: String,
    val endpoint: String = provider.defaultEndpoint,
    val credits: Double = 0.0,
    val isActive: Boolean = true,
    val lastSyncedAtMs: Long = 0L,
) {
    val maskedKey: String
        get() = if (apiKey.length <= 10) "••••" else "${apiKey.take(5)}••••${apiKey.takeLast(4)}"
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val eraLabel: String = "",
    val templateId: String = VideoTemplate.SINEMATIK.id,
    val narrationScript: String = "",
    val subtitles: List<SubtitleCue> = emptyList(),
    val captionFont: String = CaptionFontOption.CINZEL.id,
    val captionPosition: String = CaptionPositionOption.BOTTOM.id,
    val captionSizeSp: Long = 18L,
    val captionColorHex: String = "#FFF7E6",
    val captionBoxStyle: String = CaptionBoxStyleOption.PILL_DARK.id,
    val durationMs: Long = 12000L,
    val localFileName: String = "",
    val generationSource: String = "gemini_ai",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreatePayload(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().take(150).ifBlank { "Kisah Sejarah" },
        "prompt" to prompt.trim().take(500).ifBlank { "Kisah Sejarah Nusantara" },
        "eraLabel" to eraLabel.trim().take(80),
        "templateId" to VideoTemplate.fromId(templateId).id,
        "narrationScript" to narrationScript.trim().take(4000).ifBlank { "Narasi sejarah." },
        "subtitles" to subtitles.take(30).map { cue ->
            mapOf(
                "startMs" to cue.startMs.coerceAtLeast(0L),
                "endMs" to cue.endMs.coerceAtLeast(cue.startMs + 200L),
                "text" to cue.text.trim().take(300),
            )
        },
        "captionFont" to CaptionFontOption.fromId(captionFont).id,
        "captionPosition" to CaptionPositionOption.fromId(captionPosition).id,
        "captionSizeSp" to captionSizeSp.coerceIn(12L, 36L),
        "captionColorHex" to captionColorHex.ifBlank { "#FFF7E6" },
        "captionBoxStyle" to CaptionBoxStyleOption.fromId(captionBoxStyle).id,
        "durationMs" to durationMs.coerceIn(1000L, 600000L),
        "localFileName" to localFileName.take(140),
        "generationSource" to if (generationSource == "fallback_hemat") "fallback_hemat" else "gemini_ai",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdatePayload(): Map<String, Any> = mapOf(
        "title" to title.trim().take(150).ifBlank { "Kisah Sejarah" },
        "prompt" to prompt.trim().take(500).ifBlank { "Kisah Sejarah Nusantara" },
        "eraLabel" to eraLabel.trim().take(80),
        "templateId" to VideoTemplate.fromId(templateId).id,
        "narrationScript" to narrationScript.trim().take(4000).ifBlank { "Narasi sejarah." },
        "subtitles" to subtitles.take(30).map { cue ->
            mapOf(
                "startMs" to cue.startMs.coerceAtLeast(0L),
                "endMs" to cue.endMs.coerceAtLeast(cue.startMs + 200L),
                "text" to cue.text.trim().take(300),
            )
        },
        "captionFont" to CaptionFontOption.fromId(captionFont).id,
        "captionPosition" to CaptionPositionOption.fromId(captionPosition).id,
        "captionSizeSp" to captionSizeSp.coerceIn(12L, 36L),
        "captionColorHex" to captionColorHex.ifBlank { "#FFF7E6" },
        "captionBoxStyle" to CaptionBoxStyleOption.fromId(captionBoxStyle).id,
        "durationMs" to durationMs.coerceIn(1000L, 600000L),
        "localFileName" to localFileName.take(140),
        "generationSource" to if (generationSource == "fallback_hemat") "fallback_hemat" else "gemini_ai",
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val economyMode: Boolean = true,
    val defaultTemplateId: String = VideoTemplate.SINEMATIK.id,
    val ttsProvider: String = TtsProviderOption.ANDROID_NATIVE.id,
    val videoProvider: String = VideoProviderOption.FALLBACK_CANVAS.id,
    val captionFont: String = CaptionFontOption.CINZEL.id,
    val captionPosition: String = CaptionPositionOption.BOTTOM.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreatePayload(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "economyMode" to economyMode,
        "defaultTemplateId" to VideoTemplate.fromId(defaultTemplateId).id,
        "ttsProvider" to TtsProviderOption.fromId(ttsProvider).id,
        "videoProvider" to VideoProviderOption.fromId(videoProvider).id,
        "captionFont" to CaptionFontOption.fromId(captionFont).id,
        "captionPosition" to CaptionPositionOption.fromId(captionPosition).id,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdatePayload(): Map<String, Any> = mapOf(
        "economyMode" to economyMode,
        "defaultTemplateId" to VideoTemplate.fromId(defaultTemplateId).id,
        "ttsProvider" to TtsProviderOption.fromId(ttsProvider).id,
        "videoProvider" to VideoProviderOption.fromId(videoProvider).id,
        "captionFont" to CaptionFontOption.fromId(captionFont).id,
        "captionPosition" to CaptionPositionOption.fromId(captionPosition).id,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

enum class CharacterRole(val id: String) {
    TRAVELER("TRAVELER"),
    MALIN_SAILOR("MALIN_SAILOR"),
    MOTHER_ELDER("MOTHER_ELDER"),
    WARRIOR("WARRIOR"),
    KING_QUEEN("KING_QUEEN");

    companion object {
        fun fromId(raw: String): CharacterRole =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: TRAVELER
    }
}

enum class CharacterAction(val id: String) {
    WALKING("WALKING"),
    SAILING("SAILING"),
    KNEELING("KNEELING"),
    BATTLE("BATTLE"),
    SPEECH("SPEECH"),
    ROYAL_COURT("ROYAL_COURT");

    companion object {
        fun fromId(raw: String): CharacterAction =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: WALKING
    }
}

enum class NarrationVoiceOption(
    val id: String,
    val label: String,
    val subtitle: String,
    @param:RawRes val rawResId: Int,
    val formatLabel: String,
) {
    SUARA_20261205(
        id = "SUARA_20261205",
        label = "20261205_104410",
        subtitle = "20261205_104410.wav",
        rawResId = R.raw.voice_20261205_104410,
        formatLabel = "WAV",
    ),
    INI_SUARAKU_1(
        id = "INI_SUARAKU_1",
        label = "Ini Adal Suaraku 1",
        subtitle = "Des 05 • Paragraph 1 (06b6)",
        rawResId = R.raw.voice_ini_suaraku_1,
        formatLabel = "WAV",
    ),
    INI_SUARAKU_2(
        id = "INI_SUARAKU_2",
        label = "Ini Adal Suaraku 2",
        subtitle = "Des 05 • Paragraph 1 (33f8)",
        rawResId = R.raw.voice_ini_suaraku_2,
        formatLabel = "WAV",
    ),
    INI_SUARAKU_3(
        id = "INI_SUARAKU_3",
        label = "Ini Adal Suaraku 3",
        subtitle = "Des 05 • Paragraph 1 (b088)",
        rawResId = R.raw.voice_ini_suaraku_3,
        formatLabel = "WAV",
    ),
    SUARA_UTAMA(
        id = "SUARA_UTAMA",
        label = "suara",
        subtitle = "suara .mp3",
        rawResId = R.raw.voice_suara,
        formatLabel = "MP3",
    ),
    SUARA_SAMBUTAN(
        id = "SUARA_SAMBUTAN",
        label = "suara sambutan",
        subtitle = "suara sambutan.mp3",
        rawResId = R.raw.voice_suara_sambutan,
        formatLabel = "MP3",
    ),
    SUARA_TTS(
        id = "SUARA_TTS",
        label = "suara tts",
        subtitle = "suara tts.mp3",
        rawResId = R.raw.voice_suara_tts,
        formatLabel = "MP3",
    ),
    TTS_2(
        id = "TTS_2",
        label = "tts 2",
        subtitle = "tts 2.mp3",
        rawResId = R.raw.voice_tts_2,
        formatLabel = "MP3",
    ),
    TTS_SUARA(
        id = "TTS_SUARA",
        label = "tts suara",
        subtitle = "tts suara.mp3",
        rawResId = R.raw.voice_tts_suara,
        formatLabel = "MP3",
    ),
    TTS_6(
        id = "TTS_6",
        label = "tts6",
        subtitle = "tts6.mp3",
        rawResId = R.raw.voice_tts6,
        formatLabel = "MP3",
    );

    companion object {
        fun fromId(id: String): NarrationVoiceOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SUARA_20261205
    }
}

enum class SceneEnvironment(val id: String) {
    VILLAGE("VILLAGE"),
    HARBOR("HARBOR"),
    OCEAN("OCEAN"),
    KINGDOM("KINGDOM"),
    FOREST("FOREST");

    companion object {
        fun fromId(raw: String): SceneEnvironment =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: VILLAGE
    }
}

data class CustomVoiceEntry(
    val id: String,
    val label: String,
    val audioFilePath: String,
    val durationMs: Long,
)

enum class BatchOutputMode(val id: String, val label: String, val subtitle: String) {
    BOTH("BOTH", "Video + 1 Gabungan", "Semua klip bersambung + 1 video utuh"),
    SEPARATE_FIVE("SEPARATE_FIVE", "Video Terpisah", "Hanya video episode bersambung"),
    COMBINED_ONE("COMBINED_ONE", "1 Video Gabungan", "Semua adegan dijadikan 1 video");

    fun labelForCount(count: Int): String {
        val safe = count.coerceAtLeast(1)
        return when (this) {
            BOTH -> "$safe Video + 1 Gabungan"
            SEPARATE_FIVE -> "$safe Video Terpisah"
            COMBINED_ONE -> "1 Video Gabungan"
        }
    }

    fun subtitleForCount(count: Int): String {
        val safe = count.coerceAtLeast(1)
        return when (this) {
            BOTH -> "$safe klip bersambung + 1 video utuh"
            SEPARATE_FIVE -> "Hanya $safe video episode bersambung"
            COMBINED_ONE -> "Semua $safe adegan dijadikan 1 video"
        }
    }

    companion object {
        fun fromId(id: String): BatchOutputMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BOTH
    }
}

enum class VideoAspectRatio(
    val id: String,
    val shortLabel: String,
    val label: String,
    val renderWidth: Int,
    val renderHeight: Int,
    val visualWidth: Int,
    val visualHeight: Int,
    val ratioFloat: Float,
) {
    LANDSCAPE_16_9(
        id = "16:9",
        shortLabel = "16:9",
        label = "16:9 Lanskap",
        renderWidth = 768,
        renderHeight = 432,
        visualWidth = 896,
        visualHeight = 512,
        ratioFloat = 16f / 9f,
    ),
    PORTRAIT_9_16(
        id = "9:16",
        shortLabel = "9:16",
        label = "9:16 Potret",
        renderWidth = 432,
        renderHeight = 768,
        visualWidth = 512,
        visualHeight = 896,
        ratioFloat = 9f / 16f,
    );

    companion object {
        fun fromId(id: String): VideoAspectRatio =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LANDSCAPE_16_9
    }
}

enum class NarrationMusicMood(
    val id: String,
    val shortLabel: String,
    val label: String,
    val subtitle: String,
) {
    NONE("NONE", "Mati", "Tanpa Musik", "Suara narasi murni"),
    SAD("SAD", "Sedih", "Musik Sedih", "Piano & dawai minor menyentuh"),
    HAPPY("HAPPY", "Senang", "Musik Senang", "Melodi ceria & bersemangat"),
    EPIC("EPIC", "Epik", "Musik Epik", "Nuansa sejarah heroik"),
    TENSE("TENSE", "Tegang", "Musik Tegang", "Misteri & dramatis"),
    PEACEFUL("PEACEFUL", "Damai", "Musik Damai", "Lembut & menenangkan");

    companion object {
        fun fromId(id: String): NarrationMusicMood =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NONE
    }
}

enum class StoryGifMood(
    val id: String,
    val shortLabel: String,
    val label: String,
    val subtitle: String,
) {
    AUTO("AUTO", "Otomatis", "Ikuti Cerita", "Sesuaikan otomatis tiap adegan"),
    SAD("SAD", "Sedih", "Sedih", "Gerak pelan + rintik hujan lembut"),
    HAPPY("HAPPY", "Ceria", "Ceria", "Gerak riang + kilau cahaya hangat"),
    EPIC("EPIC", "Epik", "Epik", "Zoom dramatis + bara api"),
    TENSE("TENSE", "Tegang", "Tegang", "Getar dramatis + kabut misteri"),
    PEACEFUL("PEACEFUL", "Damai", "Damai", "Geser halus + cahaya alami");

    companion object {
        fun fromId(id: String): StoryGifMood =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

enum class OverlayFontOption(
    val id: String,
    val label: String,
    @param:androidx.annotation.FontRes val fontResId: Int,
) {
    OSWALD("OSWALD", "Oswald", R.font.oswald),
    CINZEL("CINZEL", "Cinzel", R.font.cinzel),
    JAKARTA("JAKARTA", "Jakarta", R.font.plus_jakarta_sans),
    PLAYFAIR("PLAYFAIR", "Playfair", R.font.playfair_display),
    PACIFICO("PACIFICO", "Pacifico", R.font.pacifico),
    MONO("MONO", "Mono", R.font.jetbrains_mono);

    companion object {
        fun fromId(id: String): OverlayFontOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OSWALD
    }
}

data class VideoTextOverlay(
    val text: String = "",
    val offsetXFraction: Float = 0.5f,
    val offsetYFraction: Float = 0.22f,
    val scale: Float = 1.0f,
    val colorHex: String = "#FFFFFF",
    val font: OverlayFontOption = OverlayFontOption.OSWALD,
    val hasBoxBackdrop: Boolean = true,
)

enum class CollageGridPreset(
    val id: String,
    val label: String,
    val rows: Int,
    val cols: Int,
) {
    AUTO("AUTO", "Auto Deteksi", 0, 0),
    GRID_2X2("2X2", "2×2 (4)", 2, 2),
    GRID_2X3("2X3", "2×3 (6)", 2, 3),
    GRID_3X2("3X2", "3×2 (6)", 3, 2),
    GRID_3X3("3X3", "3×3 (9)", 3, 3),
    GRID_4X4("4X4", "4×4 (16)", 4, 4),
    GRID_4X5("4X5", "4×5 (20)", 4, 5);
}

data class ParsedPromptScene(
    val index: Int,
    val title: String,
    val visualPrompt: String,
    val narrationText: String,
    val characterRole: CharacterRole = CharacterRole.TRAVELER,
    val characterAction: CharacterAction = CharacterAction.WALKING,
    val sceneEnvironment: SceneEnvironment = SceneEnvironment.VILLAGE,
)

data class LocalApiConfig(
    val economyMode: Boolean = true,
    val defaultTemplateId: String = VideoTemplate.SINEMATIK.id,
    val ttsProvider: TtsProviderOption = TtsProviderOption.ANDROID_NATIVE,
    val ttsApiKey: String = "",
    val ttsEndpoint: String = "",
    val videoProvider: VideoProviderOption = VideoProviderOption.FALLBACK_CANVAS,
    val videoApiKey: String = "",
    val videoEndpoint: String = "",
    val captionFont: CaptionFontOption = CaptionFontOption.CINZEL,
    val captionPosition: CaptionPositionOption = CaptionPositionOption.BOTTOM,
    val useGeminiImageGen: Boolean = false,
    val narrationVoice: NarrationVoiceOption = NarrationVoiceOption.SUARA_20261205,
    val batchOutputMode: BatchOutputMode = BatchOutputMode.BOTH,
    val creditKeys: List<ApiKeyCreditEntry> = emptyList(),
    val creditsPerScene: Double = 10.0,
    val vidogridModel: VidoGridModelOption = VidoGridModelOption.VEO_3,
    val targetVideoCount: Int = 5,
    val customVoices: List<CustomVoiceEntry> = emptyList(),
    val selectedCustomVoiceId: String? = null,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    val narrationMusicMood: NarrationMusicMood = NarrationMusicMood.NONE,
    val gifStoryMood: StoryGifMood = StoryGifMood.AUTO,
    val textOverlay: VideoTextOverlay = VideoTextOverlay(),
    val autoSliceCollage: Boolean = true,
) {
    val activeCreditKeys: List<ApiKeyCreditEntry>
        get() = creditKeys.filter { it.isActive && it.apiKey.isNotBlank() }

    val totalAvailableCredits: Double
        get() = activeCreditKeys.sumOf { it.credits.coerceAtLeast(0.0) }

    val hasZeroCreditVidoGridKey: Boolean
        get() = activeCreditKeys.any { it.provider == VideoProviderOption.VIDOGRID_API } ||
            (videoProvider == VideoProviderOption.VIDOGRID_API && videoApiKey.isNotBlank())

    val selectedCustomVoice: CustomVoiceEntry?
        get() = selectedCustomVoiceId?.let { id ->
            customVoices.firstOrNull { it.id == id }
        }

    fun requiredCreditsFor(sceneCount: Int): Double =
        (sceneCount.coerceAtLeast(1) * creditsPerScene).coerceAtLeast(0.0)
}

data class HistoricalScene(
    val index: Int,
    val title: String,
    val visualPrompt: String,
    val narrationText: String,
    val eraTag: String,
    val durationMs: Long,
    val characterRole: CharacterRole = CharacterRole.TRAVELER,
    val characterAction: CharacterAction = CharacterAction.WALKING,
    val sceneEnvironment: SceneEnvironment = SceneEnvironment.VILLAGE,
)

data class GeneratedScriptResult(
    val title: String,
    val eraLabel: String,
    val fullNarration: String,
    val scenes: List<HistoricalScene>,
    val subtitles: List<SubtitleCue>,
    val source: String,
    val enhancedPrompt: String = "",
)

sealed interface PromptAssistState {
    data object Idle : PromptAssistState
    data object Loading : PromptAssistState
    data class Ready(val draft: GeneratedScriptResult) : PromptAssistState
    data class Error(val message: String) : PromptAssistState
}

sealed interface RenderProgress {
    data object Idle : RenderProgress
    data class Running(
        val stageTitle: String,
        val stageDetail: String,
        val progress: Float,
    ) : RenderProgress
    data class Completed(
        val message: String,
        val fallbackNote: String? = null,
    ) : RenderProgress
    data class Failed(val errorMessage: String) : RenderProgress
}

data class ImportedSceneMedia(
    val id: String,
    val localPath: String,
    val isVideo: Boolean,
    val displayName: String,
    val matchedSceneIndex: Int? = null,
    val visualSummary: String = "",
    val isFromCollage: Boolean = false,
)
