package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ApiKeyCreditEntry
import com.example.model.BatchOutputMode
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.CustomVoiceEntry
import com.example.model.LocalApiConfig
import com.example.model.NarrationMusicMood
import com.example.model.NarrationVoiceOption
import com.example.model.OverlayFontOption
import com.example.model.StoryGifMood
import com.example.model.TtsProviderOption
import com.example.model.VideoAspectRatio
import com.example.model.VidoGridModelOption
import com.example.model.VideoProviderOption
import com.example.model.VideoTemplate
import com.example.model.VideoTextOverlay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "kisah_layar_settings")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val ECONOMY_MODE = booleanPreferencesKey("economy_mode")
        val DEFAULT_TEMPLATE = stringPreferencesKey("default_template")
        val TTS_PROVIDER = stringPreferencesKey("tts_provider")
        val TTS_API_KEY = stringPreferencesKey("tts_api_key")
        val TTS_ENDPOINT = stringPreferencesKey("tts_endpoint")
        val VIDEO_PROVIDER = stringPreferencesKey("video_provider")
        val VIDEO_API_KEY = stringPreferencesKey("video_api_key")
        val VIDEO_ENDPOINT = stringPreferencesKey("video_endpoint")
        val CAPTION_FONT = stringPreferencesKey("caption_font")
        val CAPTION_POSITION = stringPreferencesKey("caption_position")
        val USE_GEMINI_IMAGE_GEN = booleanPreferencesKey("use_gemini_image_gen")
        val NARRATION_VOICE = stringPreferencesKey("narration_voice")
        val BATCH_OUTPUT_MODE = stringPreferencesKey("batch_output_mode")
        val CREDIT_KEYS_JSON = stringPreferencesKey("credit_keys_json")
        val CREDITS_PER_SCENE = doublePreferencesKey("credits_per_scene")
        val VIDOGRID_MODEL = stringPreferencesKey("vidogrid_model")
        val TARGET_VIDEO_COUNT = intPreferencesKey("target_video_count")
        val CUSTOM_VOICES_JSON = stringPreferencesKey("custom_voices_json")
        val SELECTED_CUSTOM_VOICE_ID = stringPreferencesKey("selected_custom_voice_id")
        val VIDEO_ASPECT_RATIO = stringPreferencesKey("video_aspect_ratio")
        val NARRATION_MUSIC_MOOD = stringPreferencesKey("narration_music_mood")
        val GIF_STORY_MOOD = stringPreferencesKey("gif_story_mood")
        val OVERLAY_TEXT = stringPreferencesKey("overlay_text")
        val OVERLAY_OFFSET_X = floatPreferencesKey("overlay_offset_x")
        val OVERLAY_OFFSET_Y = floatPreferencesKey("overlay_offset_y")
        val OVERLAY_SCALE = floatPreferencesKey("overlay_scale")
        val OVERLAY_COLOR_HEX = stringPreferencesKey("overlay_color_hex")
        val OVERLAY_FONT = stringPreferencesKey("overlay_font")
        val OVERLAY_BOX_BACKDROP = booleanPreferencesKey("overlay_box_backdrop")
        val AUTO_SLICE_COLLAGE = booleanPreferencesKey("auto_slice_collage")
    }

    val configFlow: Flow<LocalApiConfig> = context.studioDataStore.data.map { prefs ->
        val customVoices = decodeCustomVoices(prefs[Keys.CUSTOM_VOICES_JSON].orEmpty())
        val selectedCustomId = prefs[Keys.SELECTED_CUSTOM_VOICE_ID]?.takeIf { id ->
            id.isNotBlank() && customVoices.any { it.id == id }
        }
        LocalApiConfig(
            economyMode = prefs[Keys.ECONOMY_MODE] ?: true,
            defaultTemplateId = VideoTemplate.fromId(prefs[Keys.DEFAULT_TEMPLATE] ?: VideoTemplate.SINEMATIK.id).id,
            ttsProvider = TtsProviderOption.fromId(prefs[Keys.TTS_PROVIDER] ?: TtsProviderOption.ANDROID_NATIVE.id),
            ttsApiKey = prefs[Keys.TTS_API_KEY] ?: "",
            ttsEndpoint = prefs[Keys.TTS_ENDPOINT] ?: "",
            videoProvider = VideoProviderOption.fromId(prefs[Keys.VIDEO_PROVIDER] ?: VideoProviderOption.FALLBACK_CANVAS.id),
            videoApiKey = prefs[Keys.VIDEO_API_KEY] ?: "",
            videoEndpoint = prefs[Keys.VIDEO_ENDPOINT] ?: "",
            captionFont = CaptionFontOption.fromId(prefs[Keys.CAPTION_FONT] ?: CaptionFontOption.CINZEL.id),
            captionPosition = CaptionPositionOption.fromId(prefs[Keys.CAPTION_POSITION] ?: CaptionPositionOption.BOTTOM.id),
            useGeminiImageGen = prefs[Keys.USE_GEMINI_IMAGE_GEN] ?: false,
            narrationVoice = NarrationVoiceOption.fromId(prefs[Keys.NARRATION_VOICE] ?: NarrationVoiceOption.SUARA_20261205.id),
            batchOutputMode = BatchOutputMode.fromId(prefs[Keys.BATCH_OUTPUT_MODE] ?: BatchOutputMode.BOTH.id),
            creditKeys = decodeCreditKeys(prefs[Keys.CREDIT_KEYS_JSON].orEmpty()),
            creditsPerScene = (prefs[Keys.CREDITS_PER_SCENE] ?: 10.0).coerceIn(1.0, 200.0),
            vidogridModel = VidoGridModelOption.fromId(prefs[Keys.VIDOGRID_MODEL] ?: VidoGridModelOption.VEO_3.id),
            targetVideoCount = (prefs[Keys.TARGET_VIDEO_COUNT] ?: 5).coerceAtLeast(1),
            customVoices = customVoices,
            selectedCustomVoiceId = selectedCustomId,
            aspectRatio = VideoAspectRatio.fromId(prefs[Keys.VIDEO_ASPECT_RATIO] ?: VideoAspectRatio.LANDSCAPE_16_9.id),
            narrationMusicMood = NarrationMusicMood.fromId(prefs[Keys.NARRATION_MUSIC_MOOD] ?: NarrationMusicMood.NONE.id),
            gifStoryMood = StoryGifMood.fromId(prefs[Keys.GIF_STORY_MOOD] ?: StoryGifMood.AUTO.id),
            textOverlay = VideoTextOverlay(
                text = prefs[Keys.OVERLAY_TEXT] ?: "",
                offsetXFraction = (prefs[Keys.OVERLAY_OFFSET_X] ?: 0.5f).coerceIn(0.08f, 0.92f),
                offsetYFraction = (prefs[Keys.OVERLAY_OFFSET_Y] ?: 0.22f).coerceIn(0.08f, 0.92f),
                scale = (prefs[Keys.OVERLAY_SCALE] ?: 1.0f).coerceIn(0.5f, 3.0f),
                colorHex = prefs[Keys.OVERLAY_COLOR_HEX] ?: "#FFFFFF",
                font = OverlayFontOption.fromId(prefs[Keys.OVERLAY_FONT] ?: OverlayFontOption.OSWALD.id),
                hasBoxBackdrop = prefs[Keys.OVERLAY_BOX_BACKDROP] ?: true,
            ),
            autoSliceCollage = prefs[Keys.AUTO_SLICE_COLLAGE] ?: true,
        )
    }

    suspend fun updateConfig(config: LocalApiConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.ECONOMY_MODE] = config.economyMode
            prefs[Keys.DEFAULT_TEMPLATE] = VideoTemplate.fromId(config.defaultTemplateId).id
            prefs[Keys.TTS_PROVIDER] = config.ttsProvider.id
            prefs[Keys.TTS_API_KEY] = config.ttsApiKey.trim()
            prefs[Keys.TTS_ENDPOINT] = config.ttsEndpoint.trim()
            prefs[Keys.VIDEO_PROVIDER] = config.videoProvider.id
            prefs[Keys.VIDEO_API_KEY] = config.videoApiKey.trim()
            prefs[Keys.VIDEO_ENDPOINT] = config.videoEndpoint.trim()
            prefs[Keys.CAPTION_FONT] = config.captionFont.id
            prefs[Keys.CAPTION_POSITION] = config.captionPosition.id
            prefs[Keys.USE_GEMINI_IMAGE_GEN] = config.useGeminiImageGen
            prefs[Keys.NARRATION_VOICE] = config.narrationVoice.id
            prefs[Keys.BATCH_OUTPUT_MODE] = config.batchOutputMode.id
            prefs[Keys.CREDIT_KEYS_JSON] = encodeCreditKeys(config.creditKeys)
            prefs[Keys.CREDITS_PER_SCENE] = config.creditsPerScene.coerceIn(1.0, 200.0)
            prefs[Keys.VIDOGRID_MODEL] = config.vidogridModel.id
            prefs[Keys.TARGET_VIDEO_COUNT] = config.targetVideoCount.coerceAtLeast(1)
            prefs[Keys.CUSTOM_VOICES_JSON] = encodeCustomVoices(config.customVoices)
            prefs[Keys.SELECTED_CUSTOM_VOICE_ID] = config.selectedCustomVoiceId.orEmpty()
            prefs[Keys.VIDEO_ASPECT_RATIO] = config.aspectRatio.id
            prefs[Keys.NARRATION_MUSIC_MOOD] = config.narrationMusicMood.id
            prefs[Keys.GIF_STORY_MOOD] = config.gifStoryMood.id
            prefs[Keys.OVERLAY_TEXT] = config.textOverlay.text
            prefs[Keys.OVERLAY_OFFSET_X] = config.textOverlay.offsetXFraction.coerceIn(0.08f, 0.92f)
            prefs[Keys.OVERLAY_OFFSET_Y] = config.textOverlay.offsetYFraction.coerceIn(0.08f, 0.92f)
            prefs[Keys.OVERLAY_SCALE] = config.textOverlay.scale.coerceIn(0.5f, 3.0f)
            prefs[Keys.OVERLAY_COLOR_HEX] = config.textOverlay.colorHex.ifBlank { "#FFFFFF" }
            prefs[Keys.OVERLAY_FONT] = config.textOverlay.font.id
            prefs[Keys.OVERLAY_BOX_BACKDROP] = config.textOverlay.hasBoxBackdrop
            prefs[Keys.AUTO_SLICE_COLLAGE] = config.autoSliceCollage
        }
    }

    private fun encodeCreditKeys(keys: List<ApiKeyCreditEntry>): String {
        val arr = JSONArray()
        keys.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("provider", item.provider.id)
                    put("apiKey", item.apiKey)
                    put("endpoint", item.endpoint)
                    put("credits", item.credits)
                    put("isActive", item.isActive)
                    put("lastSyncedAtMs", item.lastSyncedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCreditKeys(raw: String): List<ApiKeyCreditEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val apiKey = obj.optString("apiKey", "").trim()
                    if (apiKey.isBlank()) continue
                    val provider = VideoProviderOption.fromId(obj.optString("provider", VideoProviderOption.KIE_AI.id))
                    add(
                        ApiKeyCreditEntry(
                            id = obj.optString("id", "key_$i"),
                            label = obj.optString("label", "Kunci ${i + 1}").ifBlank { "Kunci ${i + 1}" },
                            provider = provider,
                            apiKey = apiKey,
                            endpoint = obj.optString("endpoint", provider.defaultEndpoint).ifBlank { provider.defaultEndpoint },
                            credits = obj.optDouble("credits", 0.0).coerceAtLeast(0.0),
                            isActive = obj.optBoolean("isActive", true),
                            lastSyncedAtMs = obj.optLong("lastSyncedAtMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomVoices(voices: List<CustomVoiceEntry>): String {
        val arr = JSONArray()
        voices.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("audioFilePath", item.audioFilePath)
                    put("durationMs", item.durationMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomVoices(raw: String): List<CustomVoiceEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("audioFilePath", "").trim()
                    if (path.isBlank() || !java.io.File(path).exists()) continue
                    add(
                        CustomVoiceEntry(
                            id = obj.optString("id", "cvoice_$i"),
                            label = obj.optString("label", "Suara Kiriman ${i + 1}").ifBlank { "Suara Kiriman ${i + 1}" },
                            audioFilePath = path,
                            durationMs = obj.optLong("durationMs", 4000L).coerceAtLeast(500L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
