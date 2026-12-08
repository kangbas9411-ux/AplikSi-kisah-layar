package com.example.api.video

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import com.example.model.CharacterAction
import com.example.model.CollageGridPreset
import com.example.model.HistoricalScene
import com.example.model.ImportedSceneMedia
import com.example.model.SceneEnvironment
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

private const val TAG = "CollageSmartMatcher"

data class SmartMatchResult(
    val sceneToMedia: Map<Int, ImportedSceneMedia>,
    val updatedMedia: List<ImportedSceneMedia>,
    val usedGeminiVision: Boolean,
)

private data class VisualSignature(
    val blueScore: Float,
    val greenScore: Float,
    val warmGoldScore: Float,
    val darkScore: Float,
    val brightness: Float,
    val saturation: Float,
    val edgeEnergy: Float,
    val summary: String,
)

object CollageSplitterAndSmartMatcher {

    suspend fun sliceCollageImage(
        sourcePath: String,
        outputDir: File,
        preset: CollageGridPreset,
        customRows: Int = 0,
        customCols: Int = 0,
        onlyIfMultiPanelDetected: Boolean = false,
    ): List<ImportedSceneMedia> = withContext(Dispatchers.IO) {
        val srcFile = File(sourcePath)
        if (!srcFile.exists()) return@withContext emptyList()
        if (!outputDir.exists()) outputDir.mkdirs()

        val bitmap = decodeBoundedBitmap(sourcePath, maxDim = 2048) ?: return@withContext emptyList()
        try {
            val w = bitmap.width
            val h = bitmap.height
            if (w < 80 || h < 80) return@withContext emptyList()

            val cellBounds: List<android.graphics.Rect> = when {
                customRows > 0 && customCols > 0 -> {
                    buildEvenGridBounds(w, h, customRows.coerceIn(1, 10), customCols.coerceIn(1, 10))
                }
                preset != CollageGridPreset.AUTO -> {
                    buildEvenGridBounds(w, h, preset.rows, preset.cols)
                }
                else -> {
                    detectCollagePanelBounds(bitmap)
                }
            }

            if (cellBounds.size < 2 && onlyIfMultiPanelDetected) {
                return@withContext emptyList()
            }
            if (cellBounds.size < 2) {
                return@withContext emptyList()
            }

            val timestamp = System.currentTimeMillis()
            val results = mutableListOf<ImportedSceneMedia>()
            cellBounds.forEachIndexed { idx, rect ->
                val safeW = rect.width().coerceAtLeast(16)
                val safeH = rect.height().coerceAtLeast(16)
                val safeLeft = rect.left.coerceIn(0, (w - safeW).coerceAtLeast(0))
                val safeTop = rect.top.coerceIn(0, (h - safeH).coerceAtLeast(0))
                val panelBmp = Bitmap.createBitmap(
                    bitmap,
                    safeLeft,
                    safeTop,
                    safeW.coerceAtMost(w - safeLeft),
                    safeH.coerceAtMost(h - safeTop),
                )
                val trimmed = trimUniformBorder(panelBmp)
                if (trimmed !== panelBmp) panelBmp.recycle()

                val panelId = "col_${timestamp}_$idx"
                val outFile = File(outputDir, "$panelId.jpg")
                outFile.outputStream().use { out ->
                    trimmed.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                val sig = analyzeBitmapSignature(trimmed)
                trimmed.recycle()

                results.add(
                    ImportedSceneMedia(
                        id = panelId,
                        localPath = outFile.absolutePath,
                        isVideo = false,
                        displayName = "Panel Kolase ${idx + 1}",
                        visualSummary = sig.summary,
                        isFromCollage = true,
                    )
                )
            }
            results
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun buildEvenGridBounds(w: Int, h: Int, rows: Int, cols: Int): List<android.graphics.Rect> {
        val list = mutableListOf<android.graphics.Rect>()
        val cellW = w.toFloat() / cols.toFloat()
        val cellH = h.toFloat() / rows.toFloat()
        val padX = (cellW * 0.015f).toInt()
        val padY = (cellH * 0.015f).toInt()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = (c * cellW).toInt() + padX
                val top = (r * cellH).toInt() + padY
                val right = (((c + 1) * cellW).toInt() - padX).coerceAtLeast(left + 16)
                val bottom = (((r + 1) * cellH).toInt() - padY).coerceAtLeast(top + 16)
                list.add(android.graphics.Rect(left, top, right.coerceAtMost(w), bottom.coerceAtMost(h)))
            }
        }
        return list
    }

    private fun detectCollagePanelBounds(bitmap: Bitmap): List<android.graphics.Rect> {
        val sampleW = 180
        val sampleH = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * sampleW)
            .toInt()
            .coerceIn(80, 320)
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        small.recycle()

        // 1. Detect uniform gutter rows / columns (white, black, or border color dividers)
        val rowIsGutter = BooleanArray(sampleH) { y ->
            isUniformGutterLine(pixels, sampleW, y, isRow = true, totalRows = sampleH)
        }
        val colIsGutter = BooleanArray(sampleW) { x ->
            isUniformGutterLine(pixels, sampleW, x, isRow = false, totalRows = sampleH)
        }

        val yBands = extractContentSegments(rowIsGutter, minLen = (sampleH * 0.10f).toInt().coerceAtLeast(8))
        val xBands = extractContentSegments(colIsGutter, minLen = (sampleW * 0.10f).toInt().coerceAtLeast(8))

        val scaleX = bitmap.width.toFloat() / sampleW.toFloat()
        val scaleY = bitmap.height.toFloat() / sampleH.toFloat()

        if (yBands.size >= 2 || xBands.size >= 2) {
            val rows = if (yBands.isNotEmpty()) yBands else listOf(0 to sampleH - 1)
            val cols = if (xBands.isNotEmpty()) xBands else listOf(0 to sampleW - 1)
            val rects = mutableListOf<android.graphics.Rect>()
            for ((y0, y1) in rows) {
                for ((x0, x1) in cols) {
                    val left = (x0 * scaleX).toInt().coerceIn(0, bitmap.width - 16)
                    val top = (y0 * scaleY).toInt().coerceIn(0, bitmap.height - 16)
                    val right = ((x1 + 1) * scaleX).toInt().coerceIn(left + 16, bitmap.width)
                    val bottom = ((y1 + 1) * scaleY).toInt().coerceIn(top + 16, bitmap.height)
                    rects.add(android.graphics.Rect(left, top, right, bottom))
                }
            }
            if (rects.size in 2..36) {
                return rects
            }
        }

        // 2. Fallback seamless seam detector: look for sharp horizontal/vertical seam lines at 1/2, 1/3, 1/4, 1/5 grid divisions
        val bestCols = detectSharpGridDivision(pixels, sampleW, sampleH, checkVertical = true)
        val bestRows = detectSharpGridDivision(pixels, sampleW, sampleH, checkVertical = false)
        if (bestRows * bestCols >= 2) {
            return buildEvenGridBounds(bitmap.width, bitmap.height, bestRows, bestCols)
        }

        return emptyList()
    }

    private fun isUniformGutterLine(
        pixels: IntArray,
        w: Int,
        index: Int,
        isRow: Boolean,
        totalRows: Int,
    ): Boolean {
        val len = if (isRow) w else totalRows
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        val step = (len / 48).coerceAtLeast(1)
        var count = 0
        var i = 0
        while (i < len) {
            val px = if (isRow) pixels[index * w + i] else pixels[i * w + index]
            sumR += Color.red(px)
            sumG += Color.green(px)
            sumB += Color.blue(px)
            count++
            i += step
        }
        if (count == 0) return false
        val avgR = sumR.toFloat() / count
        val avgG = sumG.toFloat() / count
        val avgB = sumB.toFloat() / count

        var varSum = 0f
        i = 0
        while (i < len) {
            val px = if (isRow) pixels[index * w + i] else pixels[i * w + index]
            val dr = Color.red(px) - avgR
            val dg = Color.green(px) - avgG
            val db = Color.blue(px) - avgB
            varSum += dr * dr + dg * dg + db * db
            i += step
        }
        val stdDev = sqrt(varSum / count)
        return stdDev < 11.5f
    }

    private fun extractContentSegments(isGutter: BooleanArray, minLen: Int): List<Pair<Int, Int>> {
        val segments = mutableListOf<Pair<Int, Int>>()
        var start = -1
        for (i in isGutter.indices) {
            if (!isGutter[i]) {
                if (start == -1) start = i
            } else if (start != -1) {
                if (i - start >= minLen) {
                    segments.add(start to (i - 1))
                }
                start = -1
            }
        }
        if (start != -1 && isGutter.size - start >= minLen) {
            segments.add(start to (isGutter.size - 1))
        }
        return segments
    }

    private fun detectSharpGridDivision(
        pixels: IntArray,
        w: Int,
        h: Int,
        checkVertical: Boolean,
    ): Int {
        val axisLen = if (checkVertical) w else h
        val crossLen = if (checkVertical) h else w

        fun seamContrastAt(pos: Int): Float {
            if (pos <= 2 || pos >= axisLen - 3) return 0f
            var diffSum = 0f
            var samples = 0
            var c = 4
            while (c < crossLen - 4) {
                val pLeft = if (checkVertical) pixels[c * w + (pos - 1)] else pixels[(pos - 1) * w + c]
                val pRight = if (checkVertical) pixels[c * w + (pos + 1)] else pixels[(pos + 1) * w + c]
                val pPrev = if (checkVertical) pixels[c * w + (pos - 3)] else pixels[(pos - 3) * w + c]
                val pNext = if (checkVertical) pixels[c * w + (pos + 3)] else pixels[(pos + 3) * w + c]
                val seam = abs(Color.red(pLeft) - Color.red(pRight)) +
                    abs(Color.green(pLeft) - Color.green(pRight)) +
                    abs(Color.blue(pLeft) - Color.blue(pRight))
                val internalLeft = abs(Color.red(pLeft) - Color.red(pPrev)) +
                    abs(Color.green(pLeft) - Color.green(pPrev)) +
                    abs(Color.blue(pLeft) - Color.blue(pPrev))
                val internalRight = abs(Color.red(pNext) - Color.red(pRight)) +
                    abs(Color.green(pNext) - Color.green(pRight)) +
                    abs(Color.blue(pNext) - Color.blue(pRight))
                if (seam > (internalLeft + internalRight) * 1.4f + 30f) {
                    diffSum += 1f
                }
                samples++
                c += 3
            }
            return if (samples > 0) diffSum / samples else 0f
        }

        for (div in listOf(4, 3, 2)) {
            var allGood = true
            for (k in 1 until div) {
                val target = (axisLen * k) / div
                val bestNear = ((target - 3)..(target + 3)).maxOf { seamContrastAt(it) }
                if (bestNear < 0.56f) {
                    allGood = false
                    break
                }
            }
            if (allGood) return div
        }
        return 1
    }

    private fun trimUniformBorder(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 40 || h < 40) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var top = 0
        var bottom = h - 1
        var left = 0
        var right = w - 1
        val maxTrimY = (h * 0.08f).toInt()
        val maxTrimX = (w * 0.08f).toInt()

        while (top < maxTrimY && isUniformGutterLine(pixels, w, top, isRow = true, totalRows = h)) top++
        while (bottom > h - 1 - maxTrimY && isUniformGutterLine(pixels, w, bottom, isRow = true, totalRows = h)) bottom--
        while (left < maxTrimX && isUniformGutterLine(pixels, w, left, isRow = false, totalRows = h)) left++
        while (right > w - 1 - maxTrimX && isUniformGutterLine(pixels, w, right, isRow = false, totalRows = h)) right--

        val newW = (right - left + 1)
        val newH = (bottom - top + 1)
        if (newW >= w * 0.75f && newH >= h * 0.75f && (top > 0 || left > 0 || bottom < h - 1 || right < w - 1)) {
            return Bitmap.createBitmap(src, left, top, newW, newH)
        }
        return src
    }

    suspend fun matchMediaToScenes(
        importedMedia: List<ImportedSceneMedia>,
        scenes: List<HistoricalScene>,
        useAiVision: Boolean = false,
    ): SmartMatchResult = withContext(Dispatchers.Default) {
        if (importedMedia.isEmpty() || scenes.isEmpty()) {
            return@withContext SmartMatchResult(emptyMap(), importedMedia, false)
        }

        val signatures = importedMedia.map { media ->
            if (media.isVideo) {
                VisualSignature(0.25f, 0.25f, 0.25f, 0.25f, 0.5f, 0.5f, 0.5f, "Klip Video")
            } else {
                val bmp = decodeBoundedBitmap(media.localPath, maxDim = 96)
                if (bmp != null) {
                    val sig = analyzeBitmapSignature(bmp)
                    bmp.recycle()
                    sig
                } else {
                    VisualSignature(0.2f, 0.2f, 0.2f, 0.3f, 0.5f, 0.4f, 0.3f, "Gambar")
                }
            }
        }

        // Optional Tier 1: Gemini Vision semantic matching for imported images when AI mode is active
        val aiMapping: Map<Int, Pair<Int, String>>? = if (
            useAiVision &&
            importedMedia.count { !it.isVideo } in 2..20 &&
            scenes.size >= 2
        ) {
            tryGeminiVisionMatch(importedMedia, scenes)
        } else {
            null
        }

        if (aiMapping != null && aiMapping.isNotEmpty()) {
            val sceneToMedia = mutableMapOf<Int, ImportedSceneMedia>()
            val mediaFirstScene = mutableMapOf<Int, Int>()
            val mediaDesc = mutableMapOf<Int, String>()

            scenes.indices.forEach { sIdx ->
                val pair = aiMapping[sIdx]
                val mIdx = pair?.first?.coerceIn(0, importedMedia.lastIndex) ?: (sIdx % importedMedia.size)
                sceneToMedia[sIdx] = importedMedia[mIdx]
                if (mIdx !in mediaFirstScene) {
                    mediaFirstScene[mIdx] = sIdx
                }
                if (!pair?.second.isNullOrBlank()) {
                    mediaDesc[mIdx] = pair!!.second
                }
            }

            val updatedMedia = importedMedia.mapIndexed { idx, media ->
                media.copy(
                    matchedSceneIndex = mediaFirstScene[idx],
                    visualSummary = mediaDesc[idx] ?: signatures[idx].summary,
                )
            }
            return@withContext SmartMatchResult(sceneToMedia, updatedMedia, usedGeminiVision = true)
        }

        // Tier 2: Fast deterministic visual-mood + semantic keyword + order-aware smart matching
        val scoreMatrix = Array(scenes.size) { sIdx ->
            FloatArray(importedMedia.size) { mIdx ->
                computeAffinityScore(
                    scene = scenes[sIdx],
                    sceneCount = scenes.size,
                    media = importedMedia[mIdx],
                    mediaIdx = mIdx,
                    mediaCount = importedMedia.size,
                    sig = signatures[mIdx],
                )
            }
        }

        val sceneToMedia = mutableMapOf<Int, ImportedSceneMedia>()
        val mediaFirstScene = mutableMapOf<Int, Int>()

        // Greedy global best-pair matching when media count >= 2
        val pairs = mutableListOf<Triple<Int, Int, Float>>()
        for (s in scenes.indices) {
            for (m in importedMedia.indices) {
                pairs.add(Triple(s, m, scoreMatrix[s][m]))
            }
        }
        pairs.sortByDescending { it.third }

        val assignedScenes = mutableSetOf<Int>()
        val assignedMedia = mutableSetOf<Int>()

        // First pass: unique 1-to-1 best matches
        for ((sIdx, mIdx, _) in pairs) {
            if (sIdx !in assignedScenes && mIdx !in assignedMedia) {
                assignedScenes.add(sIdx)
                assignedMedia.add(mIdx)
                sceneToMedia[sIdx] = importedMedia[mIdx]
                mediaFirstScene[mIdx] = sIdx
            }
        }

        // Second pass: if there are more scenes than uploaded images, assign best matching image to remaining scenes
        for (sIdx in scenes.indices) {
            if (sIdx !in sceneToMedia) {
                val bestMIdx = importedMedia.indices.maxByOrNull { mIdx -> scoreMatrix[sIdx][mIdx] } ?: 0
                sceneToMedia[sIdx] = importedMedia[bestMIdx]
                if (bestMIdx !in mediaFirstScene) {
                    mediaFirstScene[bestMIdx] = sIdx
                }
            }
        }

        val updatedMedia = importedMedia.mapIndexed { idx, media ->
            media.copy(
                matchedSceneIndex = mediaFirstScene[idx],
                visualSummary = signatures[idx].summary,
            )
        }
        SmartMatchResult(sceneToMedia, updatedMedia, usedGeminiVision = false)
    }

    private suspend fun tryGeminiVisionMatch(
        importedMedia: List<ImportedSceneMedia>,
        scenes: List<HistoricalScene>,
    ): Map<Int, Pair<Int, String>>? {
        return runCatching {
            val schema = Schema.obj(
                properties = mapOf(
                    "assignments" to Schema.array(
                        description = "Pemetaan setiap adegan ke indeks gambar terbaik",
                        items = Schema.obj(
                            properties = mapOf(
                                "sceneIndex" to Schema.integer(),
                                "mediaIndex" to Schema.integer(),
                                "captionNote" to Schema.string(),
                            )
                        )
                    )
                )
            )
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = schema
                    maxOutputTokens = 2048
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
            )

            val thumbs = mutableListOf<Pair<Int, Bitmap>>()
            importedMedia.forEachIndexed { idx, media ->
                if (!media.isVideo && thumbs.size < 20) {
                    decodeBoundedBitmap(media.localPath, maxDim = 224)?.let { bmp ->
                        thumbs.add(idx to bmp)
                    }
                }
            }
            if (thumbs.isEmpty()) return null

            val promptContent = content {
                text(
                    buildString {
                        appendLine("Cocokkan setiap adegan cerita ke gambar yang paling sesuai isi visualnya.")
                        appendLine("Daftar Adegan (0..${scenes.lastIndex}):")
                        scenes.forEach { sc ->
                            appendLine("Scene ${sc.index}: ${sc.title} | Visual: ${sc.visualPrompt.take(120)} | Narasi: ${sc.narrationText.take(120)}")
                        }
                        appendLine("Berikut ${thumbs.size} gambar berurutan (Media Index ${thumbs.map { it.first }.joinToString(", ")}):")
                    }
                )
                thumbs.forEach { (mIdx, bmp) ->
                    text("Gambar MediaIndex=$mIdx:")
                    image(bmp)
                }
            }

            val rawJson = try {
                withTimeout(18_000L) {
                    model.generateContent(promptContent).text.orEmpty()
                }
            } finally {
                thumbs.forEach { (_, bmp) -> if (!bmp.isRecycled) bmp.recycle() }
            }

            if (rawJson.isBlank()) return null
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("assignments") ?: return null
            val result = mutableMapOf<Int, Pair<Int, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sIdx = obj.optInt("sceneIndex", -1)
                val mIdx = obj.optInt("mediaIndex", -1)
                val note = obj.optString("captionNote", "").take(48)
                if (sIdx in scenes.indices && mIdx in importedMedia.indices) {
                    result[sIdx] = mIdx to note
                }
            }
            result.takeIf { it.isNotEmpty() }
        }.onFailure { err ->
            Log.w(TAG, "Gemini Vision match skipped/fallback: ${err.message}")
        }.getOrNull()
    }

    private fun computeAffinityScore(
        scene: HistoricalScene,
        sceneCount: Int,
        media: ImportedSceneMedia,
        mediaIdx: Int,
        mediaCount: Int,
        sig: VisualSignature,
    ): Float {
        var score = 0f
        val text = "${scene.title} ${scene.visualPrompt} ${scene.narrationText}".lowercase()

        // 1. Environment & color harmony matching
        when (scene.sceneEnvironment) {
            SceneEnvironment.OCEAN, SceneEnvironment.HARBOR -> {
                score += sig.blueScore * 5.0f
            }
            SceneEnvironment.FOREST, SceneEnvironment.VILLAGE -> {
                score += sig.greenScore * 4.5f + sig.brightness * 1.5f
            }
            SceneEnvironment.KINGDOM -> {
                score += sig.warmGoldScore * 5.0f + sig.edgeEnergy * 1.5f
            }
        }

        // 2. Mood / action matching
        val isSadOrTense = listOf("sedih", "menangis", "pilu", "kutukan", "badai", "malam", "gelap", "tegang", "murka")
            .any { it in text } || scene.characterAction == CharacterAction.KNEELING
        val isHappy = listOf("ceria", "senang", "bahagia", "pesta", "cerah", "damai", "harapan")
            .any { it in text }
        val isEpic = listOf("perang", "tempur", "kapal", "berlayar", "kerajaan", "raja", "api", "megah", "sumpah")
            .any { it in text } || scene.characterAction == CharacterAction.BATTLE || scene.characterAction == CharacterAction.SAILING

        if (isSadOrTense) score += sig.darkScore * 4.2f + (1f - sig.saturation) * 1.8f
        if (isHappy) score += sig.brightness * 3.5f + sig.saturation * 2.2f
        if (isEpic) score += sig.warmGoldScore * 3.0f + sig.edgeEnergy * 3.0f

        // 3. Semantic keyword matches on filename / visual summary
        val nameLower = media.displayName.lowercase()
        val summaryLower = sig.summary.lowercase()
        if (("laut" in text || "kapal" in text || "pantai" in text) && ("laut" in summaryLower || "biru" in summaryLower || "kapal" in nameLower)) {
            score += 2.5f
        }
        if (("hutan" in text || "desa" in text || "alam" in text) && ("hijau" in summaryLower || "alam" in summaryLower)) {
            score += 2.5f
        }
        if (("istana" in text || "raja" in text || "emas" in text || "api" in text) && ("hangat" in summaryLower || "emas" in summaryLower)) {
            score += 2.5f
        }
        if (("sedih" in text || "malam" in text || "badai" in text) && ("gelap" in summaryLower || "dramatis" in summaryLower)) {
            score += 2.5f
        }

        // 4. Gentle sequential alignment bonus (preserves collage reading order when scores are close)
        val normScene = scene.index.toFloat() / (sceneCount - 1).coerceAtLeast(1)
        val normMedia = mediaIdx.toFloat() / (mediaCount - 1).coerceAtLeast(1)
        val dist = abs(normScene - normMedia)
        score += (1f - dist) * 1.6f

        return score
    }

    private fun analyzeBitmapSignature(bitmap: Bitmap): VisualSignature {
        val sample = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val pixels = IntArray(48 * 48)
        sample.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        sample.recycle()

        var blueCount = 0
        var greenCount = 0
        var warmCount = 0
        var darkCount = 0
        var brightSum = 0f
        var satSum = 0f
        var edgeSum = 0f
        val hsv = FloatArray(3)

        for (y in 0 until 48) {
            for (x in 0 until 48) {
                val px = pixels[y * 48 + x]
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                Color.RGBToHSV(r, g, b, hsv)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                brightSum += lum
                satSum += hsv[1]

                if (lum < 0.28f) darkCount++
                val hue = hsv[0]
                if (hsv[1] > 0.18f) {
                    when {
                        hue in 175f..255f -> blueCount++
                        hue in 75f..165f -> greenCount++
                        hue < 55f || hue > 325f -> warmCount++
                    }
                }
                if (x > 0 && y > 0) {
                    val left = pixels[y * 48 + (x - 1)]
                    val up = pixels[(y - 1) * 48 + x]
                    val diff = abs(r - Color.red(left)) + abs(g - Color.green(left)) +
                        abs(r - Color.red(up)) + abs(g - Color.green(up))
                    edgeSum += (diff / 1020f)
                }
            }
        }

        val total = (48 * 48).toFloat()
        val blueScore = (blueCount / total).coerceIn(0f, 1f)
        val greenScore = (greenCount / total).coerceIn(0f, 1f)
        val warmScore = (warmCount / total).coerceIn(0f, 1f)
        val darkScore = (darkCount / total).coerceIn(0f, 1f)
        val brightness = (brightSum / total).coerceIn(0f, 1f)
        val saturation = (satSum / total).coerceIn(0f, 1f)
        val edgeEnergy = (edgeSum / total * 4f).coerceIn(0f, 1f)

        val summary = when {
            blueScore >= greenScore && blueScore >= warmScore && blueScore > 0.18f ->
                "Nuansa biru laut/langit"
            greenScore >= blueScore && greenScore >= warmScore && greenScore > 0.16f ->
                "Nuansa alam hijau"
            warmScore >= blueScore && warmScore > 0.18f ->
                "Nuansa hangat emas/epik"
            darkScore > 0.45f ->
                "Nuansa gelap dramatis"
            brightness > 0.65f ->
                "Nuansa cerah alami"
            else ->
                "Adegan cerita natural"
        }

        return VisualSignature(
            blueScore = blueScore,
            greenScore = greenScore,
            warmGoldScore = warmScore,
            darkScore = darkScore,
            brightness = brightness,
            saturation = saturation,
            edgeEnergy = edgeEnergy,
            summary = summary,
        )
    }

    private fun decodeBoundedBitmap(path: String, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val loadOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, loadOpts)
    }
}
