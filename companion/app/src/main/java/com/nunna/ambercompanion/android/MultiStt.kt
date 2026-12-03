package com.nunna.ambercompanion.android

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.nunna.ambercompanion.protocol.Chunker
import com.nunna.ambercompanion.protocol.LangPick
import com.nunna.ambercompanion.protocol.TranscriptSegment

/**
 * Speech-to-text with the language packs (Telugu, Hindi, Punjabi, Gujarati: AI4Bharat IndicConformer; English, French,
 * Spanish, German: NVIDIA FastConformer). Laptop test 11-30 (FLEURS, % words wrong): hi 12.5, pa 16.2, gu 15.8, te 23.1,
 * fr 10.1, es 7.3 - Whisper base was >100 on the Indian languages.
 * Only one model is in memory at a time (~150-300 MB each). Not touched by JVM tests: it loads native libraries.
 */
class MultiStt(private val stores: Map<String, PackStore>, private val vocab: Vocab) {
    private var rec: OfflineRecognizer? = null
    private var recKey: String? = null

    fun store(key: String): PackStore? = SpeechPacks.forKey(key)?.let { stores[it.id] }
    fun hasLang(lang: String) = store(LangPick.modelKey(lang))?.ready == true

    @Synchronized fun unload() { rec?.release(); rec = null; recKey = null }

    @Synchronized
    private fun recognizer(key: String, picker: Boolean): OfflineRecognizer {
        val k = (if (picker) "pick:" else "stt:") + key
        if (rec != null && recKey == k) return rec!!
        unload()
        val s = store(key)?.takeIf { it.ready } ?: throw IllegalStateException(Errors.STT_PACK)
        val feat = FeatureConfig(sampleRate = 16000, featureDim = 80)
        val cfg = if (picker) OfflineRecognizerConfig(
            featConfig = feat,
            modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = s.file("pick.int8.onnx").absolutePath),
                tokens = s.file("pick-tokens.txt").absolutePath, numThreads = 4, provider = "cpu"),
        ) else {
            val hot = vocab.activeFile(key)
            OfflineRecognizerConfig(
                featConfig = feat,
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(s.file("encoder.int8.onnx").absolutePath, s.file("decoder.int8.onnx").absolutePath, s.file("joiner.int8.onnx").absolutePath),
                    tokens = s.file("tokens.txt").absolutePath, numThreads = 4, provider = "cpu", modelType = "nemo_transducer",
                    modelingUnit = if (hot != null) "bpe" else "", bpeVocab = if (hot != null) s.file("bpe.vocab").absolutePath else "",
                ),
                decodingMethod = if (hot != null) "modified_beam_search" else "greedy_search",
                hotwordsFile = hot?.absolutePath ?: "", hotwordsScore = 1.0f, // starter words: gentle (2.0 made Hindi worse on the laptop test); personal words carry their own :2.5
            )
        }
        rec = OfflineRecognizer(config = cfg)
        recKey = k
        return rec!!
    }

    @Synchronized
    private fun run(key: String, picker: Boolean, samples: FloatArray): String {
        val r = recognizer(key, picker)
        val st = r.createStream()
        try { st.acceptWaveform(samples, 16000); r.decode(st); return r.getResult(st).text } finally { st.release() }
    }

    /** Pack check on the phone: transcribe the pack's sample.wav (a real FLEURS recording). Returns text and seconds taken. */
    fun selfTest(key: String): Pair<String, Double> {
        val s = store(key)?.takeIf { it.ready } ?: throw IllegalStateException(Errors.STT_PACK)
        val w = com.nunna.ambercompanion.protocol.WavReader.read(s.file("sample.wav").readBytes())
        val audio = com.nunna.ambercompanion.protocol.Resampler.toFloat(w.samples, w.sampleRate, 16000)
        val t0 = System.nanoTime()
        val text = run(key, false, audio).trim()
        val pick = if (SpeechPacks.forKey(key)?.hasPicker == true) LangPick.splitConfidence(run(key, true, audio)).first else null
        unload()
        return (text + (pick?.let { "  [picker confidence $it]" } ?: "")) to (System.nanoTime() - t0) / 1e9
    }

    /** One utterance in a known language (Translate, one side). */
    fun transcribe(samples: FloatArray, lang: String): String = run(LangPick.modelKey(lang), false, samples).trim()

    /**
     * A recording that may switch between [langs]. With one model it is transcribed directly; with several, every piece
     * (<= 12 s, cut at pauses) is scored by each Indian picker, the best language wins (LangPick), then each model
     * transcribes its own pieces. Progress: picking 0-40 %, transcribing 40-100 %.
     */
    fun transcribeLong(audio16k: FloatArray, langs: List<String>, onProgress: (Int) -> Unit): List<TranscriptSegment> {
        val keys = langs.map { LangPick.modelKey(it) }.distinct().filter { store(it)?.ready == true }
        if (keys.isEmpty()) throw IllegalStateException(Errors.STT_PACK)
        val chunks = Chunker.split(audio16k, maxSec = if (keys.size == 1) 25 else 12, searchSec = 3)
        val pickKeys: List<String> = if (keys.size == 1) List(chunks.size) { keys[0] } else {
            val indian = keys.filter { it != LangPick.EU }
            val conf = chunks.map { HashMap<String, Int>() }
            indian.forEachIndexed { li, k ->
                chunks.forEachIndexed { ci, c ->
                    LangPick.splitConfidence(run(k, true, c.samples)).first?.let { conf[ci][k] = it }
                    onProgress(((li * chunks.size + ci + 1) * 40) / (indian.size * chunks.size))
                }
            }
            LangPick.pick(chunks.mapIndexed { i, c -> LangPick.Piece(c.samples.size / 16L, conf[i]) }, euAllowed = LangPick.EU in keys)
                .map { it.ifEmpty { keys[0] } }
        }
        val text = arrayOfNulls<String>(chunks.size)
        val total = chunks.size
        var done = 0
        for (k in pickKeys.distinct()) {
            for (i in chunks.indices) if (pickKeys[i] == k) {
                text[i] = run(k, false, chunks[i].samples).trim()
                done++
                onProgress(40 + done * 60 / total)
            }
        }
        unload()
        return chunks.indices.mapNotNull { i -> text[i]?.takeIf { it.isNotBlank() }?.let { TranscriptSegment(chunks[i].startMs(), it, if (keys.size == 1) null else pickKeys[i]) } }
    }
}
