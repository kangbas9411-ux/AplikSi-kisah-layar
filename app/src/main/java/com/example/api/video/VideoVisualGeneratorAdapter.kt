package com.example.api.video

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import com.example.model.ApiKeyCreditEntry
import com.example.model.CharacterAction
import com.example.model.HistoricalScene
import com.example.model.ImportedSceneMedia
import com.example.model.LocalApiConfig
import com.example.model.StoryGifMood
import com.example.model.VideoAspectRatio
import com.example.model.VidoGridModelOption
import com.example.model.VideoProviderOption
import com.example.model.VideoTemplate
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "VideoVisualAdapter"

data class SceneVisualAsset(
    val scene: HistoricalScene,
    val bitmap: Bitmap,
    val isAiRenderedImage: Boolean = false,
    val motionFrames: List<Bitmap>? = null,
)

data class VisualGenerationResult(
    val assets: List<SceneVisualAsset>,
    val usedFallback: Boolean,
    val providerLabel: String,
    val notice: String? = null,
    val updatedCreditKeys: List<ApiKeyCreditEntry>? = null,
)

interface VideoVisualGeneratorAdapter {
    suspend fun prepareVisualAssets(
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        config: LocalApiConfig,
        workDir: File,
        importedMedia: List<ImportedSceneMedia> = emptyList(),
    ): VisualGenerationResult

    suspend fun fetchKieAiCreditBalance(apiKey: String): Result<Double>
}

class ModularVideoVisualAdapter : VideoVisualGeneratorAdapter {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private fun geminiModelForRatio(aspectRatio: VideoAspectRatio) =
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(
                        if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) {
                            AspectRatio.PORTRAIT_9x16
                        } else {
                            AspectRatio.LANDSCAPE_16x9
                        }
                    )
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

    override suspend fun prepareVisualAssets(
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        config: LocalApiConfig,
        workDir: File,
        importedMedia: List<ImportedSceneMedia>,
    ): VisualGenerationResult = withContext(Dispatchers.Default) {
        val aspectRatio = config.aspectRatio
        // Option 0: User-imported images/clips -> Smart Match to Prompt & Narration + Animated GIF-style motion
        if (importedMedia.isNotEmpty()) {
            val matchResult = CollageSplitterAndSmartMatcher.matchMediaToScenes(
                importedMedia = importedMedia,
                scenes = scenes,
                useAiVision = !config.economyMode,
            )
            val loadedAssets = loadImportedSceneAssets(
                scenes = scenes,
                template = template,
                importedMedia = importedMedia,
                sceneToMedia = matchResult.sceneToMedia,
                aspectRatio = aspectRatio,
                gifMoodSetting = config.gifStoryMood,
            )
            if (loadedAssets.isNotEmpty()) {
                val matchMode = if (matchResult.usedGeminiVision) "Cocok AI Vision" else "Cocok Pintar Otomatis"
                return@withContext VisualGenerationResult(
                    assets = loadedAssets,
                    usedFallback = false,
                    providerLabel = "GIF Cerita ($matchMode • ${config.gifStoryMood.shortLabel})",
                )
            }
        }

        // Option 1: Optional Gemini AI Image Generation (requires Firebase Blaze plan)
        if (!config.economyMode && config.useGeminiImageGen) {
            val model = geminiModelForRatio(aspectRatio)
            val aiAssets = mutableListOf<SceneVisualAsset>()
            for (scene in scenes) {
                val promptText = "${template.title} historical illustration, dramatic Nusantara cinema lighting, characters in action: ${scene.visualPrompt}"
                val bmp = withTimeout(60_000L) {
                    val response = model.generateContent(promptText)
                    val part = response.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<ImagePart>()
                        ?.firstOrNull()
                    part?.image
                } ?: throw IllegalStateException("Gemini Image (Nano Banana) tidak mengembalikan gambar untuk adegan ${scene.index + 1}.")
                val scaled = Bitmap.createScaledBitmap(bmp, aspectRatio.visualWidth, aspectRatio.visualHeight, true)
                if (scaled !== bmp) bmp.recycle()
                aiAssets.add(SceneVisualAsset(scene = scene, bitmap = scaled, isAiRenderedImage = true))
            }
            return@withContext VisualGenerationResult(
                assets = aiAssets,
                usedFallback = false,
                providerLabel = "Gemini Image (Nano Banana 2.1)",
            )
        }

        // Option 2: External Text-to-Video / Visual API Adapter with Multi-Key Credit Pool Routing
        if (!config.economyMode) {
            val poolResult = tryExternalCreditPoolRouting(
                scenes = scenes,
                template = template,
                config = config,
                workDir = workDir,
            )
            if (poolResult != null) {
                return@withContext poolResult
            }
        }

        // Option 3: Scenic backdrop + Live Frame-by-Frame Character Animator in Mp4VideoAssembler
        val scenicAssets = renderScenicBackdrops(scenes, template, aspectRatio)
        VisualGenerationResult(
            assets = scenicAssets,
            usedFallback = true,
            providerLabel = VideoProviderOption.FALLBACK_CANVAS.label,
        )
    }

    override suspend fun fetchKieAiCreditBalance(apiKey: String): Result<Double> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://api.kie.ai/api/v1/chat/credit")
                    .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    val code = json.optInt("code", -1)
                    if (code != 200) {
                        throw IllegalStateException(json.optString("msg", "Kie.ai error $code"))
                    }
                    json.optDouble("data", 0.0).coerceAtLeast(0.0)
                }
            }
        }

    private suspend fun tryExternalCreditPoolRouting(
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        config: LocalApiConfig,
        workDir: File,
    ): VisualGenerationResult? {
        val workingKeys = config.creditKeys.map { it.copy() }.toMutableList()
        val hasPoolKeys = workingKeys.any { it.isActive && it.apiKey.isNotBlank() }
        val hasLegacyKey = config.videoProvider != VideoProviderOption.FALLBACK_CANVAS && config.videoApiKey.isNotBlank()
        if (!hasPoolKeys && !hasLegacyKey) return null

        // Case A: Only legacy single key configured (no credit pool entries yet)
        if (!hasPoolKeys && hasLegacyKey) {
            val endpoint = config.videoEndpoint.ifBlank { config.videoProvider.defaultEndpoint }
            val externalAttempt = runCatching {
                if (config.videoProvider == VideoProviderOption.KIE_AI) {
                    scenes.map { sc ->
                        fetchKieAiVideoAsset(endpoint, config.videoApiKey, sc, template, workDir, config.aspectRatio)
                    }
                } else {
                    fetchExternalKeyframesOrClip(
                        provider = config.videoProvider,
                        endpoint = endpoint,
                        apiKey = config.videoApiKey,
                        scenes = scenes,
                        template = template,
                        workDir = workDir,
                        vidogridModel = config.vidogridModel,
                        aspectRatio = config.aspectRatio,
                    )
                }
            }
            return if (externalAttempt.isSuccess && externalAttempt.getOrThrow().isNotEmpty()) {
                VisualGenerationResult(
                    assets = externalAttempt.getOrThrow(),
                    usedFallback = false,
                    providerLabel = config.videoProvider.label,
                )
            } else {
                Log.w(TAG, "External video API failed; falling back to local animator", externalAttempt.exceptionOrNull())
                VisualGenerationResult(
                    assets = renderScenicBackdrops(scenes, template, config.aspectRatio),
                    usedFallback = true,
                    providerLabel = "Animasi Karakter 3D Lokal",
                    notice = "API Video eksternal belum merespons (${externalAttempt.exceptionOrNull()?.message ?: "fallback"}); memakai animasi kartun 3D lokal.",
                )
            }
        }

        // Case B: Multi-Key Credit Pool -> refresh live Kie.ai balances, verify sufficient credits or 0-credit VidoGrid (Veo 3 / Grok), and route automatically
        for (i in workingKeys.indices) {
            val entry = workingKeys[i]
            if (entry.isActive && entry.apiKey.isNotBlank() && entry.provider == VideoProviderOption.KIE_AI) {
                fetchKieAiCreditBalance(entry.apiKey).onSuccess { liveCredits ->
                    workingKeys[i] = entry.copy(
                        credits = liveCredits,
                        lastSyncedAtMs = System.currentTimeMillis(),
                    )
                }
            }
        }

        val costPerScene = config.creditsPerScene.coerceAtLeast(1.0)
        val totalRequired = scenes.size * costPerScene
        val eligibleNow = workingKeys.filter { it.isActive && it.apiKey.isNotBlank() && it.credits >= costPerScene }
        val spendableTotal = eligibleNow.sumOf { ((it.credits / costPerScene).toInt()) * costPerScene }
        val hasActiveVidoGrid = workingKeys.any {
            it.isActive && it.apiKey.isNotBlank() && it.provider == VideoProviderOption.VIDOGRID_API
        }

        if (!hasActiveVidoGrid && spendableTotal < totalRequired) {
            val totalRaw = workingKeys.filter { it.isActive }.sumOf { it.credits }
            val formattedAvail = String.format(Locale.US, "%.1f", totalRaw).removeSuffix(".0")
            val formattedReq = String.format(Locale.US, "%.0f", totalRequired)
            return VisualGenerationResult(
                assets = renderScenicBackdrops(scenes, template, config.aspectRatio),
                usedFallback = true,
                providerLabel = "Animasi Karakter 3D Lokal",
                notice = "Total kredit aktif ($formattedAvail) belum mencukupi $formattedReq kredit untuk ${scenes.size} adegan; otomatis memakai animasi 3D lokal gratis.",
                updatedCreditKeys = workingKeys,
            )
        }

        val builtAssets = mutableListOf<SceneVisualAsset>()
        val usedKeyLabels = linkedSetOf<String>()
        val failedKeyIds = mutableSetOf<String>()

        for ((sceneIdx, scene) in scenes.withIndex()) {
            val remainingCost = (scenes.size - sceneIdx) * costPerScene
            var sceneAsset: SceneVisualAsset? = null
            var lastError: Throwable? = null

            while (sceneAsset == null) {
                // Pick an active key not yet failed: VidoGrid works even at 0 credits in Veo 3 / Grok mode; paid providers need >= costPerScene
                val pickedIdx = workingKeys.indices
                    .filter { idx ->
                        val k = workingKeys[idx]
                        k.isActive &&
                            k.apiKey.isNotBlank() &&
                            k.id !in failedKeyIds &&
                            (k.provider == VideoProviderOption.VIDOGRID_API || k.credits >= costPerScene)
                    }
                    .sortedWith(
                        compareByDescending<Int> { workingKeys[it].provider == config.videoProvider }
                            .thenByDescending {
                                val k = workingKeys[it]
                                k.provider == VideoProviderOption.VIDOGRID_API || k.credits >= remainingCost
                            }
                            .thenByDescending { workingKeys[it].credits >= costPerScene }
                            .thenByDescending { workingKeys[it].credits }
                    )
                    .firstOrNull() ?: break

                val chosen = workingKeys[pickedIdx]
                val attempt = runCatching {
                    val endpoint = chosen.endpoint.ifBlank { chosen.provider.defaultEndpoint }
                    if (chosen.provider == VideoProviderOption.KIE_AI) {
                        fetchKieAiVideoAsset(endpoint, chosen.apiKey, scene, template, workDir, config.aspectRatio)
                    } else {
                        fetchExternalKeyframesOrClip(
                            provider = chosen.provider,
                            endpoint = endpoint,
                            apiKey = chosen.apiKey,
                            scenes = listOf(scene),
                            template = template,
                            workDir = workDir,
                            vidogridModel = config.vidogridModel,
                            aspectRatio = config.aspectRatio,
                        ).first()
                    }
                }

                if (attempt.isSuccess) {
                    sceneAsset = attempt.getOrThrow()
                    val labelWithMode = if (chosen.provider == VideoProviderOption.VIDOGRID_API && chosen.credits <= 0.0) {
                        "${chosen.label} (Gratis ${config.vidogridModel.shortName})"
                    } else {
                        chosen.label
                    }
                    usedKeyLabels.add(labelWithMode)

                    if (chosen.provider == VideoProviderOption.VIDOGRID_API) {
                        // VidoGrid Veo 3 / Grok free mode does not require credit deduction
                        workingKeys[pickedIdx] = chosen
                    } else {
                        val refreshed = if (chosen.provider == VideoProviderOption.KIE_AI) {
                            fetchKieAiCreditBalance(chosen.apiKey).getOrNull()
                        } else {
                            null
                        }
                        workingKeys[pickedIdx] = chosen.copy(
                            credits = (refreshed ?: (chosen.credits - costPerScene)).coerceAtLeast(0.0),
                            lastSyncedAtMs = if (refreshed != null) System.currentTimeMillis() else chosen.lastSyncedAtMs,
                        )
                    }
                } else {
                    lastError = attempt.exceptionOrNull()
                    Log.w(TAG, "Key '${chosen.label}' failed on scene ${sceneIdx + 1}, rotating if possible", lastError)
                    failedKeyIds.add(chosen.id)
                }
            }

            if (sceneAsset != null) {
                builtAssets.add(sceneAsset)
            } else {
                builtAssets.forEach { a ->
                    a.motionFrames?.forEach { if (!it.isRecycled) it.recycle() }
                    if (!a.bitmap.isRecycled) a.bitmap.recycle()
                }
                return VisualGenerationResult(
                    assets = renderScenicBackdrops(scenes, template, config.aspectRatio),
                    usedFallback = true,
                    providerLabel = "Animasi Karakter 3D Lokal",
                    notice = "Gagal memproses API kredit (${lastError?.message ?: "error"}); otomatis beralih ke animasi 3D lokal.",
                    updatedCreditKeys = workingKeys,
                )
            }
        }

        return VisualGenerationResult(
            assets = builtAssets,
            usedFallback = false,
            providerLabel = "Kredit Multi-Kunci (${usedKeyLabels.joinToString(", ")})",
            notice = "Berhasil memproses visual otomatis via: ${usedKeyLabels.joinToString(", ")}.",
            updatedCreditKeys = workingKeys,
        )
    }

    private suspend fun fetchKieAiVideoAsset(
        endpoint: String,
        apiKey: String,
        scene: HistoricalScene,
        template: VideoTemplate,
        workDir: File,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    ): SceneVisualAsset = withContext(Dispatchers.IO) {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val submitPayload = JSONObject().apply {
            put("prompt", "${template.title}: ${scene.visualPrompt}")
            put("model", "veo3_fast")
            put("aspectRatio", aspectRatio.id)
            put("generationType", "TEXT_2_VIDEO")
        }.toString()

        val submitReq = Request.Builder()
            .url(endpoint.ifBlank { VideoProviderOption.KIE_AI.defaultEndpoint })
            .addHeader("Authorization", "Bearer $apiKey")
            .post(submitPayload.toRequestBody(jsonMedia))
            .build()

        val taskId = httpClient.newCall(submitReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val raw = resp.body?.string().orEmpty()
            val json = JSONObject(raw)
            val code = json.optInt("code", 200)
            if (code != 200) {
                throw IllegalStateException(json.optString("msg", "Kie.ai error $code"))
            }
            json.optJSONObject("data")?.optString("taskId").orEmpty()
        }
        if (taskId.isBlank()) {
            throw IllegalStateException("Kie.ai tidak mengembalikan taskId")
        }

        // Poll record-info up to ~60s
        var resultVideoUrl = ""
        for (attempt in 0 until 20) {
            delay(3_000L)
            val pollReq = Request.Builder()
                .url("https://api.kie.ai/api/v1/veo/record-info?taskId=$taskId")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            val doneUrl = httpClient.newCall(pollReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val data = json.optJSONObject("data") ?: return@use ""
                val state = data.optString("state", "").lowercase()
                val successFlag = data.optInt("successFlag", -1)
                if (state == "fail" || successFlag == 2 || successFlag == 3) {
                    throw IllegalStateException(data.optString("errorMessage", "Kie.ai task gagal"))
                }
                if (state == "success" || successFlag == 1) {
                    val infoUrls = data.optJSONObject("info")?.optJSONArray("resultUrls")
                    val respUrls = data.optJSONObject("response")?.optJSONArray("resultUrls")
                    infoUrls?.optString(0)?.takeIf { it.isNotBlank() }
                        ?: respUrls?.optString(0)?.takeIf { it.isNotBlank() }
                        ?: data.optString("videoUrl", "")
                } else {
                    ""
                }
            }
            if (doneUrl.isNotBlank()) {
                resultVideoUrl = doneUrl
                break
            }
        }
        if (resultVideoUrl.isBlank()) {
            throw IllegalStateException("Timeout menunggu video Kie.ai")
        }

        val vidFile = File(workDir, "kie_scene_${scene.index}.mp4")
        val dlReq = Request.Builder().url(resultVideoUrl).build()
        httpClient.newCall(dlReq).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Video Kie.ai kosong")
            vidFile.writeBytes(bytes)
        }
        val frames = extractVideoMotionFrames(vidFile.absolutePath, targetCount = 14, aspectRatio = aspectRatio)
        if (frames.isEmpty()) {
            throw IllegalStateException("Gagal mengekstrak frame dari video Kie.ai")
        }
        SceneVisualAsset(
            scene = scene,
            bitmap = frames.first(),
            isAiRenderedImage = true,
            motionFrames = frames,
        )
    }

    private fun fetchExternalKeyframesOrClip(
        provider: VideoProviderOption,
        endpoint: String,
        apiKey: String,
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        workDir: File,
        vidogridModel: VidoGridModelOption = VidoGridModelOption.VEO_3,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    ): List<SceneVisualAsset> {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val payload = JSONObject().apply {
            if (provider == VideoProviderOption.VIDOGRID_API) {
                put("model", vidogridModel.apiModelId)
                put("duration", 5)
                put("resolution", "720p")
            }
            put("prompt", "${template.title}: ${scenes.firstOrNull()?.visualPrompt.orEmpty()}")
            put("aspect_ratio", aspectRatio.id)
        }.toString()
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val raw = resp.body?.string().orEmpty()
            val json = JSONObject(raw)
            val videoUrl = json.optString("video_url", "")
                .ifBlank { json.optString("url", "") }
                .ifBlank { json.optJSONObject("assets")?.optString("video").orEmpty() }
            if (videoUrl.isNotBlank() && !videoUrl.endsWith(".png", true) && !videoUrl.endsWith(".jpg", true)) {
                val vidFile = File(workDir, "ext_video.mp4")
                val vidReq = Request.Builder().url(videoUrl).build()
                httpClient.newCall(vidReq).execute().use { vidResp ->
                    val bytes = vidResp.body?.bytes() ?: throw IllegalStateException("Video kosong")
                    vidFile.writeBytes(bytes)
                }
                val frames = extractVideoMotionFrames(vidFile.absolutePath, targetCount = 14, aspectRatio = aspectRatio)
                if (frames.isNotEmpty()) {
                    return scenes.mapIndexed { idx, scene ->
                        val bmpCopy = if (idx == 0) frames.first() else frames.first().copy(Bitmap.Config.ARGB_8888, false)
                        val listCopy = if (idx == 0) frames else frames.map { it.copy(Bitmap.Config.ARGB_8888, false) }
                        SceneVisualAsset(scene = scene, bitmap = bmpCopy, isAiRenderedImage = true, motionFrames = listCopy)
                    }
                }
            }

            val imageUrl = json.optString("image_url", "")
                .ifBlank { json.optString("thumbnail_url", "") }
            if (imageUrl.isBlank()) {
                throw IllegalStateException("Endpoint tidak mengembalikan keyframe/video siap pakai")
            }
            val imgReq = Request.Builder().url(imageUrl).build()
            httpClient.newCall(imgReq).execute().use { imgResp ->
                val bytes = imgResp.body?.bytes() ?: throw IllegalStateException("Keyframe kosong")
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Gagal decode keyframe")
                val scaled = centerCropScale(decoded, aspectRatio.visualWidth, aspectRatio.visualHeight)
                if (scaled !== decoded) decoded.recycle()
                return scenes.mapIndexed { idx, scene ->
                    val copy = if (idx == 0) scaled else scaled.copy(Bitmap.Config.ARGB_8888, false)
                    SceneVisualAsset(scene, copy, isAiRenderedImage = true)
                }
            }
        }
    }

    private fun resolveStoryMoodForScene(scene: HistoricalScene, setting: StoryGifMood): StoryGifMood {
        if (setting != StoryGifMood.AUTO) return setting
        val text = "${scene.title} ${scene.narrationText} ${scene.visualPrompt}".lowercase()
        return when {
            listOf("sedih", "menangis", "tangis", "pilu", "duka", "rindu", "menyesal", "perpisahan", "sendiri", "air mata", "derita", "batu")
                .any { it in text } || scene.characterAction == CharacterAction.KNEELING -> StoryGifMood.SAD
            listOf("ceria", "senang", "bahagia", "gembira", "tertawa", "pesta", "sukacita", "indah", "harapan", "berhasil", "sejahtera")
                .any { it in text } -> StoryGifMood.HAPPY
            listOf("perang", "tempur", "kerajaan", "sumpah", "raja", "panglima", "heroik", "megah", "kejayaan", "berlayar", "kapal")
                .any { it in text } || scene.characterAction == CharacterAction.BATTLE || scene.characterAction == CharacterAction.ROYAL_COURT -> StoryGifMood.EPIC
            listOf("badai", "petir", "gelap", "misteri", "kutukan", "bahaya", "tegang", "ombak", "ancaman", "murka")
                .any { it in text } -> StoryGifMood.TENSE
            else -> StoryGifMood.PEACEFUL
        }
    }

    private fun loadImportedSceneAssets(
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        importedMedia: List<ImportedSceneMedia>,
        sceneToMedia: Map<Int, ImportedSceneMedia>,
        aspectRatio: VideoAspectRatio,
        gifMoodSetting: StoryGifMood,
    ): List<SceneVisualAsset> {
        val targetW = aspectRatio.visualWidth
        val targetH = aspectRatio.visualHeight
        val baseImageCache = mutableMapOf<String, Bitmap>()
        val videoFrameCache = mutableMapOf<String, List<Bitmap>>()

        return scenes.mapIndexed { idx, scene ->
            val media = sceneToMedia[scene.index]
                ?: sceneToMedia[idx]
                ?: importedMedia[idx % importedMedia.size]
            if (media.isVideo) {
                val frames = videoFrameCache.getOrPut(media.localPath) {
                    extractVideoMotionFrames(media.localPath, targetCount = 14, aspectRatio = aspectRatio)
                }
                if (frames.isNotEmpty()) {
                    val cloned = frames.map { it.copy(Bitmap.Config.ARGB_8888, false) }
                    SceneVisualAsset(
                        scene = scene,
                        bitmap = cloned.first(),
                        isAiRenderedImage = true,
                        motionFrames = cloned,
                    )
                } else {
                    val fallback = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    drawScenicLayers(Canvas(fallback), targetW.toFloat(), targetH.toFloat(), idx, scene, template)
                    SceneVisualAsset(scene = scene, bitmap = fallback, isAiRenderedImage = false)
                }
            } else {
                val baseBitmap = baseImageCache.getOrPut(media.localPath) {
                    val raw = decodeSampledBitmap(media.localPath, 1024, 1024)
                    if (raw != null) {
                        val cropped = centerCropScale(raw, targetW, targetH)
                        if (cropped !== raw) raw.recycle()
                        cropped
                    } else {
                        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
                            drawScenicLayers(Canvas(it), targetW.toFloat(), targetH.toFloat(), idx, scene, template)
                        }
                    }
                }
                val resolvedMood = resolveStoryMoodForScene(scene, gifMoodSetting)
                val gifFrames = buildStoryGifMotionFrames(
                    source = baseBitmap,
                    mood = resolvedMood,
                    sceneIndex = idx,
                    frameCount = 14,
                )
                SceneVisualAsset(
                    scene = scene,
                    bitmap = gifFrames.first(),
                    isAiRenderedImage = true,
                    motionFrames = gifFrames,
                )
            }
        }
    }

    private fun buildStoryGifMotionFrames(
        source: Bitmap,
        mood: StoryGifMood,
        sceneIndex: Int,
        frameCount: Int = 14,
    ): List<Bitmap> {
        val w = source.width
        val h = source.height
        val wf = w.toFloat()
        val hf = h.toFloat()
        val srcRect = Rect(0, 0, w, h)

        val frames = mutableListOf<Bitmap>()
        for (f in 0 until frameCount) {
            val t = f.toFloat() / (frameCount - 1).coerceAtLeast(1)
            val wave = sin(t * PI * 2.0).toFloat()
            val frameBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frameBmp)

            val (zoom, shiftX, shiftY, rotDeg) = when (mood) {
                StoryGifMood.SAD -> listOf(
                    1.10f - 0.08f * t, // Slow emotional pull-out
                    0f,
                    (t - 0.5f) * 14f,
                    0f,
                )
                StoryGifMood.HAPPY -> listOf(
                    1.05f + 0.04f * kotlin.math.abs(wave), // Cheerful bounce
                    wave * 12f,
                    -kotlin.math.abs(wave) * 10f,
                    wave * 1.4f,
                )
                StoryGifMood.EPIC -> listOf(
                    1.02f + 0.14f * t, // Dramatic heroic push-in
                    if (sceneIndex % 2 == 0) (t - 0.5f) * 16f else (0.5f - t) * 16f,
                    0f,
                    (t - 0.5f) * 1.2f,
                )
                StoryGifMood.TENSE -> listOf(
                    1.08f + 0.04f * sin(t * PI * 4.0).toFloat(), // Heartbeat pulse
                    sin(t * PI * 6.0).toFloat() * 7f,
                    cos(t * PI * 5.0).toFloat() * 5f,
                    sin(t * PI * 4.0).toFloat() * 1.1f,
                )
                StoryGifMood.PEACEFUL, StoryGifMood.AUTO -> listOf(
                    1.03f + 0.06f * t,
                    (t - 0.5f) * 14f,
                    wave * 4f,
                    0f,
                )
            }

            val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            if (mood == StoryGifMood.SAD) {
                val cm = ColorMatrix().apply { setSaturation(0.58f) }
                imgPaint.colorFilter = ColorMatrixColorFilter(cm)
            } else if (mood == StoryGifMood.HAPPY) {
                val cm = ColorMatrix().apply { setSaturation(1.22f) }
                imgPaint.colorFilter = ColorMatrixColorFilter(cm)
            } else if (mood == StoryGifMood.TENSE) {
                val cm = ColorMatrix().apply { setSaturation(0.75f) }
                imgPaint.colorFilter = ColorMatrixColorFilter(cm)
            }

            canvas.save()
            canvas.translate(wf / 2f + shiftX, hf / 2f + shiftY)
            canvas.rotate(rotDeg)
            canvas.scale(zoom, zoom)
            val dst = RectF(-wf / 2f, -hf / 2f, wf / 2f, hf / 2f)
            canvas.drawBitmap(source, srcRect, dst, imgPaint)
            canvas.restore()

            // Animated GIF mood overlays (rain for sad, golden bokeh for happy, embers for epic, mist for tense)
            when (mood) {
                StoryGifMood.SAD -> {
                    canvas.drawColor(0x2E15253A)
                    val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0x77CBE4FF
                        strokeWidth = 1.8f
                        strokeCap = Paint.Cap.ROUND
                    }
                    for (r in 0 until 24) {
                        val rx = ((r * 59f + f * 9f) % wf)
                        val ry = ((r * 47f + f * 38f) % hf)
                        canvas.drawLine(rx, ry, rx - 5f, ry + 18f, rainPaint)
                    }
                }
                StoryGifMood.HAPPY -> {
                    canvas.drawColor(0x16FFE48F)
                    val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    for (s in 0 until 14) {
                        val sx = ((s * 79f + wave * 18f + wf) % wf)
                        val sy = ((s * 67f - t * 90f + hf * 2f) % hf)
                        val pulse = 4f + kotlin.math.abs(sin(t * PI * 2.0 + s).toFloat()) * 6f
                        sparklePaint.color = if (s % 2 == 0) 0x88FFF59D.toInt() else 0x8881F5B8.toInt()
                        canvas.drawCircle(sx, sy, pulse, sparklePaint)
                    }
                }
                StoryGifMood.EPIC -> {
                    val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    for (e in 0 until 16) {
                        val ex = ((e * 63f + sin(t * PI * 2.0 + e).toFloat() * 14f + wf) % wf)
                        val ey = ((hf - ((e * 52f + t * 140f) % hf)))
                        emberPaint.color = if (e % 2 == 0) 0xAAFF9F43.toInt() else 0xAAFFD32A.toInt()
                        canvas.drawCircle(ex, ey, 2.5f + (e % 3), emberPaint)
                    }
                }
                StoryGifMood.TENSE -> {
                    val mistAlpha = (38 + (kotlin.math.abs(wave) * 28).toInt()).coerceIn(20, 72)
                    canvas.drawColor(Color.argb(mistAlpha, 12, 18, 28))
                    if (f == 4 || f == 10) {
                        canvas.drawColor(0x28E0ECFF) // subtle lightning glint
                    }
                }
                StoryGifMood.PEACEFUL, StoryGifMood.AUTO -> {
                    val dustPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFBE0 }
                    for (d in 0 until 10) {
                        val dx = ((d * 87f + t * 44f) % wf)
                        val dy = ((d * 73f - t * 30f + hf * 2f) % hf)
                        canvas.drawCircle(dx, dy, 2.4f, dustPaint)
                    }
                }
            }

            frames.add(frameBmp)
        }
        return frames
    }

    private fun extractVideoMotionFrames(
        videoPath: String,
        targetCount: Int,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    ): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        val dstW = aspectRatio.renderWidth
        val dstH = aspectRatio.renderHeight
        return try {
            retriever.setDataSource(videoPath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1000L) ?: 4000L
            val frames = mutableListOf<Bitmap>()
            val count = targetCount.coerceIn(4, 16)
            for (i in 0 until count) {
                val timeUs = ((durationMs * 1000L) * i) / count.coerceAtLeast(1)
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, dstW, dstH)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (raw != null) {
                    val cropped = centerCropScale(raw, dstW, dstH)
                    if (cropped !== raw) raw.recycle()
                    frames.add(cropped)
                }
            }
            frames
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting frames from imported video $videoPath", e)
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > reqW * 2 || opts.outHeight / sample > reqH * 2) {
            sample *= 2
        }
        val loadOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, loadOpts)
    }

    private fun centerCropScale(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1)
        val dstRatio = targetW.toFloat() / targetH
        val (cropW, cropH) = if (srcRatio > dstRatio) {
            ((src.height * dstRatio).toInt().coerceAtLeast(1)) to src.height
        } else {
            src.width to ((src.width / dstRatio).toInt().coerceAtLeast(1))
        }
        val x = ((src.width - cropW) / 2).coerceAtLeast(0)
        val y = ((src.height - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(src, x, y, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun renderScenicBackdrops(
        scenes: List<HistoricalScene>,
        template: VideoTemplate,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    ): List<SceneVisualAsset> {
        val width = aspectRatio.visualWidth
        val height = aspectRatio.visualHeight
        return scenes.mapIndexed { idx, scene ->
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawScenicLayers(canvas, width.toFloat(), height.toFloat(), idx, scene, template)
            SceneVisualAsset(scene = scene, bitmap = bmp, isAiRenderedImage = false)
        }
    }

    private fun drawScenicLayers(
        canvas: Canvas,
        w: Float,
        h: Float,
        idx: Int,
        scene: HistoricalScene? = null,
        template: VideoTemplate = VideoTemplate.SINEMATIK,
    ) {
        val env = scene?.sceneEnvironment ?: com.example.model.SceneEnvironment.VILLAGE

        // Natural, vibrant daytime / golden-hour / royal palettes instead of dark gold
        val skyColors: IntArray = when {
            env == com.example.model.SceneEnvironment.KINGDOM -> {
                intArrayOf(0xFF4A6FA5.toInt(), 0xFF8CB8E8.toInt(), 0xFFF5E6C8.toInt())
            }
            env == com.example.model.SceneEnvironment.OCEAN || env == com.example.model.SceneEnvironment.HARBOR -> {
                if (idx % 3 == 2) {
                    intArrayOf(0xFF2874C8.toInt(), 0xFF56B4E9.toInt(), 0xFFBBE8FF.toInt())
                } else {
                    intArrayOf(0xFF1F87E5.toInt(), 0xFF63C5F7.toInt(), 0xFFD9F3FF.toInt())
                }
            }
            env == com.example.model.SceneEnvironment.FOREST -> {
                intArrayOf(0xFF2F8FE0.toInt(), 0xFF7AD0F5.toInt(), 0xFFE2F7EA.toInt())
            }
            template == VideoTemplate.KLASIK -> {
                intArrayOf(0xFF3E8AD6.toInt(), 0xFF8FCBF4.toInt(), 0xFFFFE5B8.toInt())
            }
            else -> {
                intArrayOf(0xFF278CE3.toInt(), 0xFF6FC3F7.toInt(), 0xFFDCF4FF.toInt())
            }
        }

        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.78f, skyColors, floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, skyPaint)

        // Bright natural sun with soft warm halo
        val sunX = w * (0.18f + 0.20f * (idx % 4))
        val sunY = h * 0.22f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                sunX, sunY, w * 0.26f,
                intArrayOf(0xFFFFFCE0.toInt(), 0x88FFE99C.toInt(), Color.TRANSPARENT),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(sunX, sunY, w * 0.26f, glowPaint)
        canvas.drawCircle(sunX, sunY, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF5B8.toInt() })

        // Distant layered natural hills (soft blue-green mountains & emerald hills)
        when (env) {
            com.example.model.SceneEnvironment.OCEAN -> {
                // Distant coastal sea cliffs
                drawRidgeLayer(canvas, w, h, baseY = h * 0.62f, amp = 42f, phase = idx * 1.1f, color = 0xFF5D7A8C.toInt())
            }
            com.example.model.SceneEnvironment.KINGDOM -> {
                // Palace courtyard horizon & sunlit mountain backdrop
                drawRidgeLayer(canvas, w, h, baseY = h * 0.56f, amp = 46f, phase = idx * 0.9f, color = 0xFF7B9AB8.toInt())
                drawRidgeLayer(canvas, w, h, baseY = h * 0.64f, amp = 28f, phase = idx * 1.6f, color = 0xFF4D8B55.toInt())
            }
            else -> {
                drawRidgeLayer(canvas, w, h, baseY = h * 0.56f, amp = 52f, phase = idx * 1.15f, color = 0xFF6B9EC2.toInt())
                drawRidgeLayer(canvas, w, h, baseY = h * 0.64f, amp = 32f, phase = idx * 1.85f + 0.8f, color = 0xFF4BA154.toInt())
            }
        }
    }

    private fun drawRidgeLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        baseY: Float,
        amp: Float,
        phase: Float,
        color: Int,
    ) {
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            var x = 0f
            while (x <= w) {
                val n = sin((x / w) * 4.5f + phase) * amp + cos((x / w) * 9.2f - phase) * (amp * 0.35f)
                lineTo(x, baseY - n)
                x += 24f
            }
            lineTo(w, h)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }
}
