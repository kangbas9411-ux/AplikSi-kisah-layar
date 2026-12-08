package com.example.api.script

import com.example.model.CharacterAction
import com.example.model.CharacterRole
import com.example.model.ParsedPromptScene
import com.example.model.SceneEnvironment

object MultiPromptParser {

    private val HEADER_LINE_REGEX = Regex(
        pattern = """^\s*(?:#{1,4}\s*)?(?:\*{1,2})?(?:(?:adegan|scene|bagian|prompt|video|episode|klip|clip|part|slide|babak)\s*#?\s*\d+|\[\s*\d+\s*\]|\d{1,3}\s*[.)\-:])(?:\*{1,2})?(?:\s*[:\-–—.]\s*|\s+)(.*)$""",
        option = RegexOption.IGNORE_CASE,
    )

    private val PURE_HEADER_REGEX = Regex(
        pattern = """^\s*(?:#{1,4}\s*)?(?:\*{1,2})?(?:(?:adegan|scene|bagian|prompt|video|episode|klip|clip|part|slide|babak)\s*#?\s*\d+|\[\s*\d+\s*\]|\d{1,3}\s*[.)])(?:\*{1,2})?\s*[:\-–—]?\s*$""",
        option = RegexOption.IGNORE_CASE,
    )

    private val BULLET_LINE_REGEX = Regex("""^\s*[-*•]\s+(.+)$""")

    fun parseMultiScenePrompt(rawPrompt: String): List<ParsedPromptScene> {
        val text = rawPrompt.trim()
        if (text.isBlank()) return emptyList()

        val lines = text.lines()

        // 1. Check explicit scene headers or numbered blocks across lines
        val headerBlocks = mutableListOf<Pair<String?, MutableList<String>>>()
        var currentHeaderTitle: String? = null
        var currentBuffer = mutableListOf<String>()
        var headerCount = 0

        for (rawLine in lines) {
            val line = rawLine.trim()
            val headerMatch = HEADER_LINE_REGEX.matchEntire(line)
            val pureHeader = PURE_HEADER_REGEX.matches(line)
            if (headerMatch != null || pureHeader) {
                if (currentBuffer.isNotEmpty() || currentHeaderTitle != null) {
                    headerBlocks.add(currentHeaderTitle to currentBuffer)
                }
                headerCount++
                val remainder = headerMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                currentHeaderTitle = extractHeaderTitle(line, remainder, headerCount)
                currentBuffer = if (remainder.isNotBlank()) mutableListOf(remainder) else mutableListOf()
            } else if (line.isNotBlank()) {
                currentBuffer.add(line)
            }
        }
        if (currentBuffer.isNotEmpty() || currentHeaderTitle != null) {
            headerBlocks.add(currentHeaderTitle to currentBuffer)
        }

        if (headerCount >= 2) {
            val cleaned = headerBlocks
                .mapNotNull { (titleHint, bodyLines) ->
                    val joined = bodyLines.joinToString("\n").trim()
                    if (joined.isBlank()) null else titleHint to joined
                }
            if (cleaned.size >= 2) {
                return cleaned.mapIndexed { idx, (titleHint, block) ->
                    buildParsedScene(idx, block, titleHint)
                }
            }
        }

        // 2. Check double-newline paragraphs (>= 2 paragraphs)
        val paragraphs = text.split(Regex("""\r?\n\s*\r?\n+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (paragraphs.size >= 2) {
            return paragraphs.mapIndexed { idx, block ->
                buildParsedScene(idx, block, null)
            }
        }

        // 3. Check bullet lines or distinct non-empty lines (>= 3 lines with real sentences/prompts)
        val bulletLines = lines.mapNotNull { l ->
            BULLET_LINE_REGEX.matchEntire(l.trim())?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }
        if (bulletLines.size >= 2) {
            return bulletLines.mapIndexed { idx, line ->
                buildParsedScene(idx, line, null)
            }
        }

        val nonEmptyLines = lines.map { it.trim() }.filter { it.isNotBlank() }
        if (nonEmptyLines.size >= 3) {
            return nonEmptyLines.mapIndexed { idx, line ->
                buildParsedScene(idx, line, null)
            }
        }

        return emptyList()
    }

    fun splitIntoTargetCount(rawPrompt: String, targetCount: Int): List<ParsedPromptScene> {
        val safeTarget = targetCount.coerceAtLeast(1)
        val autoParsed = parseMultiScenePrompt(rawPrompt)
        if (autoParsed.size >= 2) {
            if (autoParsed.size == safeTarget || targetCount <= 0) return autoParsed
            if (autoParsed.size > safeTarget) return autoParsed.take(safeTarget).mapIndexed { i, sc -> sc.copy(index = i) }
        }

        val clean = rawPrompt.trim()
        if (clean.isBlank()) return emptyList()

        val sentences = clean.split(Regex("""(?<=[.!?;])\s+|\r?\n+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val segments: List<String> = when {
            sentences.size >= safeTarget -> {
                val chunkSize = sentences.size.toDouble() / safeTarget.toDouble()
                (0 until safeTarget).map { idx ->
                    val start = (idx * chunkSize).toInt().coerceIn(0, sentences.lastIndex)
                    val end = (((idx + 1) * chunkSize).toInt()).coerceIn(start + 1, sentences.size)
                    sentences.subList(start, end).joinToString(" ")
                }
            }
            else -> {
                val words = clean.split(Regex("""\s+""")).filter { it.isNotBlank() }
                if (words.size >= safeTarget * 2) {
                    val step = words.size.toDouble() / safeTarget.toDouble()
                    (0 until safeTarget).map { idx ->
                        val start = (idx * step).toInt().coerceIn(0, words.lastIndex)
                        val end = (((idx + 1) * step).toInt()).coerceIn(start + 1, words.size)
                        words.subList(start, end).joinToString(" ")
                    }
                } else {
                    (0 until safeTarget).map { idx ->
                        "$clean — Adegan ${idx + 1}/$safeTarget"
                    }
                }
            }
        }

        return segments.mapIndexed { idx, seg ->
            buildParsedScene(idx, seg, null)
        }
    }

    private fun extractHeaderTitle(fullLine: String, remainder: String, sceneNumber: Int): String? {
        if (remainder.isBlank()) return "Adegan $sceneNumber"
        val colonIdx = remainder.indexOf(':')
        if (colonIdx in 3..40) {
            return remainder.substring(0, colonIdx).replace("**", "").trim()
        }
        val tagPrefix = Regex("""^(?:adegan|scene|bagian|prompt|video|episode)\s*#?\s*\d+""", RegexOption.IGNORE_CASE)
            .find(fullLine)?.value
        return tagPrefix?.replace("**", "")?.trim() ?: "Adegan $sceneNumber"
    }

    private fun buildParsedScene(index: Int, rawBlock: String, titleHint: String?): ParsedPromptScene {
        val cleanedBlock = rawBlock.replace("**", "").trim()
        var extractedVisual = ""
        var extractedNarration = ""
        var extractedTitle = titleHint?.takeIf { it.isNotBlank() } ?: ""

        val blockLines = cleanedBlock.lines().map { it.trim() }.filter { it.isNotBlank() }
        for (line in blockLines) {
            val lower = line.lowercase()
            when {
                lower.startsWith("judul:") || lower.startsWith("title:") -> {
                    extractedTitle = line.substringAfter(':').trim()
                }
                lower.startsWith("visual:") || lower.startsWith("prompt:") || lower.startsWith("gambar:") || lower.startsWith("video:") -> {
                    val content = line.substringAfter(':').trim()
                    extractedVisual = if (extractedVisual.isBlank()) content else "$extractedVisual $content"
                }
                lower.startsWith("narasi:") || lower.startsWith("narration:") || lower.startsWith("suara:") || lower.startsWith("voiceover:") || lower.startsWith("dialog:") -> {
                    val content = line.substringAfter(':').trim().trim('"')
                    extractedNarration = if (extractedNarration.isBlank()) content else "$extractedNarration $content"
                }
            }
        }

        val visualPrompt = extractedVisual.ifBlank { cleanedBlock }.take(450)
        val narrationText = extractedNarration.ifBlank {
            val sentenceCandidate = cleanedBlock
                .replace(Regex("""^(?:judul|visual|prompt|gambar|video)\s*:\s*""", RegexOption.IGNORE_CASE), "")
                .trim()
            val words = sentenceCandidate.split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (words.size > 26) words.take(26).joinToString(" ") else sentenceCandidate
        }.take(300)

        val autoTitle = extractedTitle.ifBlank {
            val preview = visualPrompt.split(Regex("""[.!?,;\n]""")).firstOrNull()?.trim().orEmpty()
            val shortWords = preview.split(Regex("""\s+""")).filter { it.isNotBlank() }.take(5).joinToString(" ")
            shortWords.ifBlank { "Adegan ${index + 1}" }
        }.take(70)

        val lowerAll = "$autoTitle $visualPrompt $narrationText".lowercase()
        return ParsedPromptScene(
            index = index,
            title = autoTitle,
            visualPrompt = visualPrompt,
            narrationText = narrationText,
            characterRole = inferRole(lowerAll),
            characterAction = inferAction(lowerAll),
            sceneEnvironment = inferEnvironment(lowerAll),
        )
    }

    private fun inferRole(lower: String): CharacterRole = when {
        listOf("raja", "ratu", "sultan", "patih", "mahapatih", "prabu", "king", "queen").any { it in lower } ->
            CharacterRole.KING_QUEEN
        listOf("ibu", "emak", "bunda", "nenek", "tetua", "mother", "elder").any { it in lower } ->
            CharacterRole.MOTHER_ELDER
        listOf("prajurit", "panglima", "ksatria", "pasukan", "pahlawan", "pejuang", "warrior").any { it in lower } ->
            CharacterRole.WARRIOR
        listOf("pelaut", "nahkoda", "kapten", "malin", "sailor", "awak kapal").any { it in lower } ->
            CharacterRole.MALIN_SAILOR
        else -> CharacterRole.TRAVELER
    }

    private fun inferAction(lower: String): CharacterAction = when {
        listOf("berlayar", "kapal", "perahu", "layar", "sail", "ombak", "samudera").any { it in lower } ->
            CharacterAction.SAILING
        listOf("perang", "tempur", "serang", "lawan", "pedang", "keris", "battle", "fight").any { it in lower } ->
            CharacterAction.BATTLE
        listOf("bersimpuh", "lutut", "menangis", "sedih", "ampun", "sujud", "kneel", "cry", "sad").any { it in lower } ->
            CharacterAction.KNEELING
        listOf("istana", "kerajaan", "tahta", "pendopo", "palace", "royal", "singgasana").any { it in lower } ->
            CharacterAction.ROYAL_COURT
        listOf("sumpah", "pidato", "bicara", "berkata", "menyeru", "berseru", "speech", "talk").any { it in lower } ->
            CharacterAction.SPEECH
        else -> CharacterAction.WALKING
    }

    private fun inferEnvironment(lower: String): SceneEnvironment = when {
        listOf("laut", "samudera", "ombak", "badai laut", "ocean", "sea", "kapal").any { it in lower } ->
            SceneEnvironment.OCEAN
        listOf("pelabuhan", "dermaga", "pantai", "pesisir", "harbor", "beach", "port").any { it in lower } ->
            SceneEnvironment.HARBOR
        listOf("istana", "kerajaan", "candi", "benteng", "pendopo", "palace", "temple", "kingdom").any { it in lower } ->
            SceneEnvironment.KINGDOM
        listOf("hutan", "rimba", "gunung", "lembah", "forest", "jungle", "mountain").any { it in lower } ->
            SceneEnvironment.FOREST
        else -> SceneEnvironment.VILLAGE
    }
}
