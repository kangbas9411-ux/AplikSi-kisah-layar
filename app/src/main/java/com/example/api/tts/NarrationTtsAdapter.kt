package com.example.api.tts

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.util.Log
import com.example.model.CustomVoiceEntry
import com.example.model.LocalApiConfig
import com.example.model.NarrationMusicMood
import com.example.model.NarrationVoiceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "NarrationTtsAdapter"

data class TtsSynthesisResult(
    val wavFile: File,
    val usedFallback: Boolean,
    val providerLabel: String,
    val durationMs: Long,
    val notice: String? = null,
)

interface NarrationTtsAdapter {
    suspend fun synthesizeNarration(
        text: String,
        targetDurationMs: Long,
        config: LocalApiConfig,
        outputWavFile: File,
        sceneIndex: Int = 0,
    ): TtsSynthesisResult

    fun previewVoiceSample(voice: NarrationVoiceOption)

    fun previewCustomVoice(entry: CustomVoiceEntry)

    fun previewMusicMood(mood: NarrationMusicMood)

    fun stopPreview()
}

class ModularNarrationTtsAdapter(
    private val context: Context,
) : NarrationTtsAdapter {

    private var previewMediaPlayer: MediaPlayer? = null
    private var previewJob: Job? = null
    private val previewScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun synthesizeNarration(
        text: String,
        targetDurationMs: Long,
        config: LocalApiConfig,
        outputWavFile: File,
        sceneIndex: Int,
    ): TtsSynthesisResult = withContext(Dispatchers.IO) {
        val musicMood = config.narrationMusicMood
        val selectedCustom = config.selectedCustomVoice
        if (selectedCustom != null) {
            val customFile = File(selectedCustom.audioFilePath)
            if (customFile.exists() && customFile.length() > 44L) {
                val slicedResult = runCatching {
                    sliceOrLoopWavSegment(
                        sourceWav = customFile,
                        segmentIndex = sceneIndex,
                        targetDurationMs = targetDurationMs,
                        outputWavFile = outputWavFile,
                    )
                }
                if (slicedResult.isSuccess) {
                    val dur = slicedResult.getOrDefault(targetDurationMs).coerceAtLeast(targetDurationMs)
                    if (musicMood != NarrationMusicMood.NONE) {
                        runCatching { mixMusicIntoWav(outputWavFile, musicMood, sceneIndex, musicGain = 0.20f) }
                    }
                    return@withContext TtsSynthesisResult(
                        wavFile = outputWavFile,
                        usedFallback = false,
                        providerLabel = "Suara Tambahan (${selectedCustom.label})",
                        durationMs = dur,
                    )
                }
            }
        }

        val voice = config.narrationVoice
        val audioCacheDir = File(context.cacheDir, "audio").apply { if (!exists()) mkdirs() }
        val cachedVoiceWav = File(audioCacheDir, "bundled_${voice.id}.wav")
        val bundledResult = runCatching {
            if (!cachedVoiceWav.exists() || cachedVoiceWav.length() <= 44L) {
                val ext = voice.formatLabel.lowercase()
                val tempRaw = File(audioCacheDir, "raw_${voice.id}.$ext")
                try {
                    context.resources.openRawResource(voice.rawResId).use { input ->
                        FileOutputStream(tempRaw).use { output ->
                            input.copyTo(output)
                        }
                    }
                    convertAudioFileToNormalizedWav(tempRaw, cachedVoiceWav)
                } finally {
                    runCatching { tempRaw.delete() }
                }
            }
            sliceOrLoopWavSegment(
                sourceWav = cachedVoiceWav,
                segmentIndex = sceneIndex,
                targetDurationMs = targetDurationMs,
                outputWavFile = outputWavFile,
            )
        }

        if (bundledResult.isSuccess) {
            val dur = bundledResult.getOrDefault(targetDurationMs).coerceAtLeast(targetDurationMs)
            if (musicMood != NarrationMusicMood.NONE) {
                runCatching { mixMusicIntoWav(outputWavFile, musicMood, sceneIndex, musicGain = 0.20f) }
            }
            return@withContext TtsSynthesisResult(
                wavFile = outputWavFile,
                usedFallback = false,
                providerLabel = "Suara Pilihan (${voice.label})",
                durationMs = dur,
            )
        } else {
            Log.w(TAG, "Bundled voice synthesis failed for ${voice.id}", bundledResult.exceptionOrNull())
        }

        writeSilentWav(outputWavFile, durationMs = targetDurationMs, sampleRate = 44100)
        if (musicMood != NarrationMusicMood.NONE) {
            runCatching { mixMusicIntoWav(outputWavFile, musicMood, sceneIndex, musicGain = 0.42f) }
        }
        return@withContext TtsSynthesisResult(
            wavFile = outputWavFile,
            usedFallback = true,
            providerLabel = "Audio Senyap Sinkron",
            durationMs = targetDurationMs,
            notice = "Audio suara ${voice.label} gagal didekode; MP4 tetap dirakit dengan trek audio sinkron.",
        )
    }

    override fun previewCustomVoice(entry: CustomVoiceEntry) {
        stopPreview()
        val file = File(entry.audioFilePath)
        if (!file.exists() || file.length() <= 44L) return
        previewJob = previewScope.launch {
            withContext(Dispatchers.Main) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setDataSource(file.absolutePath)
                        prepare()
                        setOnCompletionListener { player ->
                            runCatching { player.release() }
                            if (previewMediaPlayer === player) {
                                previewMediaPlayer = null
                            }
                        }
                        start()
                    }
                    previewMediaPlayer = mp
                }.onFailure { err ->
                    Log.w(TAG, "Custom voice preview failed", err)
                }
            }
        }
    }

    override fun previewVoiceSample(voice: NarrationVoiceOption) {
        stopPreview()
        previewJob = previewScope.launch {
            withContext(Dispatchers.Main) {
                runCatching {
                    val mp = MediaPlayer.create(context.applicationContext, voice.rawResId)
                    if (mp != null) {
                        mp.setOnCompletionListener { player ->
                            runCatching { player.release() }
                            if (previewMediaPlayer === player) {
                                previewMediaPlayer = null
                            }
                        }
                        previewMediaPlayer = mp
                        mp.start()
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Bundled voice preview failed for ${voice.id}", err)
                }
            }
        }
    }

    override fun previewMusicMood(mood: NarrationMusicMood) {
        stopPreview()
        if (mood == NarrationMusicMood.NONE) return
        previewJob = previewScope.launch {
            val audioCacheDir = File(context.cacheDir, "audio").apply { if (!exists()) mkdirs() }
            val previewFile = File(audioCacheDir, "music_preview_${mood.id}.wav")
            if (!previewFile.exists() || previewFile.length() <= 44L) {
                val sampleRate = 44100
                val durationMs = 3400L
                val totalFrames = ((durationMs * sampleRate) / 1000L).toInt()
                val music = generateMusicSamples(
                    mood = mood,
                    frameCount = totalFrames,
                    sampleRate = sampleRate,
                    segmentIndex = 0,
                    gain = 0.55f,
                )
                val pcmBytes = ByteArray(music.size * 2)
                val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                for (s in music) bb.putShort(s)
                writePcm16Wav(previewFile, pcmBytes, sampleRate, 1)
            }
            withContext(Dispatchers.Main) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setDataSource(previewFile.absolutePath)
                        prepare()
                        setOnCompletionListener { player ->
                            runCatching { player.release() }
                            if (previewMediaPlayer === player) {
                                previewMediaPlayer = null
                            }
                        }
                        start()
                    }
                    previewMediaPlayer = mp
                }.onFailure { err ->
                    Log.w(TAG, "Music preview failed for ${mood.id}", err)
                }
            }
        }
    }

    override fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        runCatching {
            previewMediaPlayer?.stop()
            previewMediaPlayer?.release()
        }
        previewMediaPlayer = null
    }

    companion object {
        private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

        fun mixMusicIntoWav(
            wavFile: File,
            mood: NarrationMusicMood,
            segmentIndex: Int,
            musicGain: Float = 0.20f,
        ) {
            if (mood == NarrationMusicMood.NONE || !wavFile.exists() || wavFile.length() <= 44L) return
            val bytes = wavFile.readBytes()
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceIn(1, 2)
            val sampleRate = bb.getInt(24).coerceIn(8000, 96000)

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

            val frameCount = (dataSize / (2 * channels)).coerceAtLeast(1)
            val music = generateMusicSamples(
                mood = mood,
                frameCount = frameCount,
                sampleRate = sampleRate,
                segmentIndex = segmentIndex,
                gain = musicGain,
            )

            val outBytes = ByteArray(frameCount * 2)
            val outBb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frameCount) {
                val idx = dataOffset + i * 2 * channels
                val voiceSample = if (idx + 1 < bytes.size) {
                    if (channels == 2 && idx + 3 < bytes.size) {
                        (bb.getShort(idx).toInt() + bb.getShort(idx + 2).toInt()) / 2
                    } else {
                        bb.getShort(idx).toInt()
                    }
                } else {
                    0
                }
                val mixed = (voiceSample * 0.94f + music[i].toFloat()).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outBb.putShort(mixed.toShort())
            }
            writePcm16Wav(wavFile, outBytes, sampleRate, 1)
        }

        private fun generateMusicSamples(
            mood: NarrationMusicMood,
            frameCount: Int,
            sampleRate: Int,
            segmentIndex: Int,
            gain: Float,
        ): ShortArray {
            val out = ShortArray(frameCount)
            if (mood == NarrationMusicMood.NONE || frameCount <= 0) return out

            // Progression patterns (MIDI note arrays: root pad + melody notes)
            val chords: List<IntArray>
            val noteDurationSec: Double
            val decayRate: Double
            val overtoneMix: Double

            when (mood) {
                NarrationMusicMood.SAD -> {
                    // Dm -> Bb -> Gm -> A7 (slow, emotive minor progression)
                    chords = listOf(
                        intArrayOf(50, 57, 62, 65),
                        intArrayOf(46, 53, 58, 62),
                        intArrayOf(43, 50, 55, 58),
                        intArrayOf(45, 52, 57, 61),
                    )
                    noteDurationSec = 0.72
                    decayRate = 2.6
                    overtoneMix = 0.14
                }
                NarrationMusicMood.HAPPY -> {
                    // C -> G -> Am -> F (bright, cheerful major arpeggio)
                    chords = listOf(
                        intArrayOf(48, 60, 64, 67),
                        intArrayOf(43, 59, 62, 67),
                        intArrayOf(45, 60, 64, 69),
                        intArrayOf(41, 57, 60, 65),
                    )
                    noteDurationSec = 0.34
                    decayRate = 4.2
                    overtoneMix = 0.25
                }
                NarrationMusicMood.EPIC -> {
                    // Dm -> C -> Bb -> A (heroic fifths & bold pulse)
                    chords = listOf(
                        intArrayOf(38, 50, 57, 62),
                        intArrayOf(36, 48, 55, 60),
                        intArrayOf(34, 46, 53, 58),
                        intArrayOf(33, 45, 52, 57),
                    )
                    noteDurationSec = 0.45
                    decayRate = 2.9
                    overtoneMix = 0.32
                }
                NarrationMusicMood.TENSE -> {
                    // Em -> F -> Em -> B7 (suspenseful drone + minor tension)
                    chords = listOf(
                        intArrayOf(40, 52, 55, 59),
                        intArrayOf(41, 52, 56, 60),
                        intArrayOf(40, 52, 55, 58),
                        intArrayOf(35, 47, 54, 57),
                    )
                    noteDurationSec = 0.56
                    decayRate = 3.2
                    overtoneMix = 0.22
                }
                NarrationMusicMood.PEACEFUL -> {
                    // Nusantara Pentatonic C - D - E - G - A gentle harp/gamelan pad
                    chords = listOf(
                        intArrayOf(48, 60, 64, 67),
                        intArrayOf(45, 60, 62, 69),
                        intArrayOf(43, 59, 64, 67),
                        intArrayOf(48, 62, 64, 72),
                    )
                    noteDurationSec = 0.52
                    decayRate = 3.0
                    overtoneMix = 0.18
                }
                NarrationMusicMood.NONE -> return out
            }

            val phaseOffsetSec = segmentIndex * 1.35
            val fadeFrames = (sampleRate * 0.22).toInt().coerceIn(64, (frameCount / 4).coerceAtLeast(64))
            var smooth = 0.0

            for (i in 0 until frameCount) {
                val t = i.toDouble() / sampleRate.toDouble() + phaseOffsetSec
                val step = (t / noteDurationSec).toInt()
                val localT = t - step * noteDurationSec
                val chord = chords[(step / 4) % chords.size]
                val arpIdx = step % chord.size

                val bassFreq = midiToFreq(chord[0])
                val padFreq = midiToFreq(chord[1])
                val melFreq = midiToFreq(chord[arpIdx])

                val bass = sin(2.0 * PI * bassFreq * t) * 0.38
                val pad = (sin(2.0 * PI * padFreq * t) * 0.30 + sin(2.0 * PI * padFreq * 1.5 * t) * 0.12)

                val attack = (localT / 0.025).coerceIn(0.0, 1.0)
                val decay = exp(-decayRate * localT)
                val melEnv = attack * decay
                val mel = (sin(2.0 * PI * melFreq * t) + overtoneMix * sin(4.0 * PI * melFreq * t)) * melEnv * 0.52

                var raw = bass + pad + mel
                if (mood == NarrationMusicMood.EPIC) {
                    // Gentle rhythmic drum pulse every beat
                    val beatDecay = exp(-14.0 * localT)
                    val drum = sin(2.0 * PI * (72.0 - 24.0 * localT) * localT) * beatDecay * 0.25
                    raw += drum
                }

                // Soft one-pole low-pass for warm studio polish
                smooth = smooth * 0.72 + raw * 0.28

                var envEdge = 1.0
                if (i < fadeFrames) {
                    envEdge = i.toDouble() / fadeFrames.toDouble()
                } else if (i > frameCount - fadeFrames) {
                    envEdge = (frameCount - i).toDouble() / fadeFrames.toDouble()
                }

                val sampleVal = (smooth * gain * 18500.0 * envEdge)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i] = sampleVal.toShort()
            }
            return out
        }

        fun convertAudioFileToNormalizedWav(sourceFile: File, outputWavFile: File): Long {
            val rawHeader = ByteArray(12)
            val isRiffWav = sourceFile.length() > 44L && runCatching {
                sourceFile.inputStream().use { it.read(rawHeader) } == 12 &&
                    String(rawHeader, 0, 4) == "RIFF" &&
                    String(rawHeader, 8, 4) == "WAVE"
            }.getOrDefault(false)

            val tempRawWav = if (isRiffWav) {
                sourceFile
            } else {
                val decoded = File(outputWavFile.parentFile, "${outputWavFile.nameWithoutExtension}_dec.wav")
                decodeCompressedAudioToWav(sourceFile, decoded)
                decoded
            }

            try {
                val bytes = tempRawWav.readBytes()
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

                val srcFrames = (dataSize / (2 * channels)).coerceAtLeast(1)
                val srcMono = ShortArray(srcFrames)
                for (i in 0 until srcFrames) {
                    val idx = dataOffset + i * 2 * channels
                    if (idx + 1 < bytes.size) {
                        srcMono[i] = if (channels == 2 && idx + 3 < bytes.size) {
                            ((bb.getShort(idx).toInt() + bb.getShort(idx + 2).toInt()) / 2).toShort()
                        } else {
                            bb.getShort(idx)
                        }
                    }
                }

                val targetRate = 44100
                val outFrames = ((srcFrames.toDouble() * targetRate) / srcRate.toDouble())
                    .roundToInt()
                    .coerceAtLeast(targetRate / 2)
                val outBytes = ByteArray(outFrames * 2)
                val outBb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
                val ratio = srcRate.toDouble() / targetRate.toDouble()
                for (i in 0 until outFrames) {
                    val srcPos = i * ratio
                    val i0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
                    val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
                    val frac = srcPos - i0
                    val sample = srcMono[i0] * (1.0 - frac) + srcMono[i1] * frac
                    outBb.putShort(
                        sample.roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    )
                }
                writePcm16Wav(outputWavFile, outBytes, targetRate, 1)
                return readWavDurationMs(outputWavFile).coerceAtLeast(1000L)
            } finally {
                if (tempRawWav != sourceFile) {
                    runCatching { tempRawWav.delete() }
                }
            }
        }

        fun sliceOrLoopWavSegment(
            sourceWav: File,
            segmentIndex: Int,
            targetDurationMs: Long,
            outputWavFile: File,
        ): Long {
            val bytes = sourceWav.readBytes()
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceIn(1, 2)
            val sampleRate = bb.getInt(24).coerceIn(8000, 96000)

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

            val srcFrames = (dataSize / (2 * channels)).coerceAtLeast(1)
            val srcMono = ShortArray(srcFrames)
            for (i in 0 until srcFrames) {
                val idx = dataOffset + i * 2 * channels
                if (idx + 1 < bytes.size) {
                    srcMono[i] = bb.getShort(idx)
                }
            }

            val safeDurMs = targetDurationMs.coerceIn(4000L, 18_000L)
            val outFrames = ((safeDurMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
            val startFrame = if (srcFrames > outFrames) {
                ((segmentIndex.toLong() * outFrames) % srcFrames).toInt()
            } else {
                0
            }
            val fadeSamples = (sampleRate * 0.015).toInt().coerceIn(64, outFrames / 8)
            val outBytes = ByteArray(outFrames * 2)
            val outBb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until outFrames) {
                val srcIdx = (startFrame + i) % srcFrames
                var sample = srcMono[srcIdx].toFloat()
                if (i < fadeSamples) {
                    sample *= (i.toFloat() / fadeSamples.toFloat())
                } else if (i > outFrames - fadeSamples) {
                    sample *= ((outFrames - i).toFloat() / fadeSamples.toFloat())
                }
                outBb.putShort(
                    sample.roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                )
            }
            writePcm16Wav(outputWavFile, outBytes, sampleRate, 1)
            return safeDurMs
        }

        private fun decodeCompressedAudioToWav(sourceFile: File, outputWavFile: File) {
            val extractor = MediaExtractor()
            extractor.setDataSource(sourceFile.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) {
                extractor.release()
                throw IllegalStateException("Track audio tidak ditemukan")
            }

            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            try {
                while (!sawOutputEos) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(buf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val chunk = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            } finally {
                codec.stop()
                codec.release()
                extractor.release()
            }

            writePcm16Wav(outputWavFile, pcmOut.toByteArray(), sampleRate, channels)
        }

        fun readWavDurationMs(wavFile: File): Long {
            if (!wavFile.exists() || wavFile.length() <= 44L) return 0L
            return runCatching {
                val header = ByteArray(44)
                wavFile.inputStream().use { it.read(header) }
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val channels = bb.getShort(22).toInt().coerceAtLeast(1)
                val sampleRate = bb.getInt(24).coerceAtLeast(8000)
                val bitsPerSample = bb.getShort(34).toInt().coerceAtLeast(16)
                val dataBytes = (wavFile.length() - 44L).coerceAtLeast(0L)
                val bytesPerSec = sampleRate.toLong() * channels * (bitsPerSample / 8)
                (dataBytes * 1000L) / bytesPerSec.coerceAtLeast(1L)
            }.getOrDefault(0L)
        }

        fun writeSilentWav(outputFile: File, durationMs: Long, sampleRate: Int = 44100) {
            val totalSamples = ((durationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
            val pcmBytes = ByteArray(totalSamples * 2)
            writePcm16Wav(outputFile, pcmBytes, sampleRate, 1)
        }

        fun writePcm16Wav(outputFile: File, pcmData: ByteArray, sampleRate: Int, channels: Int) {
            val byteRate = sampleRate * channels * 2
            val blockAlign = channels * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + pcmData.size)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1.toShort())
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign.toShort())
                putShort(16.toShort())
                put("data".toByteArray())
                putInt(pcmData.size)
            }.array()

            FileOutputStream(outputFile).use { fos ->
                fos.write(header)
                fos.write(pcmData)
            }
        }
    }
}
