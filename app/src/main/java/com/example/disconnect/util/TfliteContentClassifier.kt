package com.example.disconnect.util

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * On-device text classifier backed by [content_classifier.tflite].
 *
 * ## Model spec
 * - Architecture: Embedding(5000, 32) → GlobalAveragePooling → Dense(64, relu) → Dense(4, softmax)
 * - Input : int32 [1 × 64]  — token IDs, post-padded with 0
 * - Output: float32 [1 × 4] — softmax scores for [brainrot, educational, neutral, toxic]
 *
 * ## Vocabulary
 * [vocab.txt] maps line-index → token-id via the formula: token_id = line_index − 1
 * (lines 0–2 are <PAD>/<OOV>/<OOV> artifacts from the Keras export; real words start at line 3).
 * Unknown words → token 1 (OOV). Padding → token 0.
 *
 * ## Usage
 * ```kotlin
 * val classifier = TfliteContentClassifier(context)
 * val label = classifier.classify("skibidi toilet viral trending dance")  // "brainrot"
 * classifier.close()
 * ```
 */
class TfliteContentClassifier(context: Context) {

    private val interpreter: Interpreter
    private val vocab: Map<String, Int>

    companion object {
        private const val MODEL_FILE = "content_classifier.tflite"
        private const val VOCAB_FILE = "vocab.txt"
        private const val MAX_LEN    = 64
        val LABELS = listOf("brainrot", "educational", "neutral", "toxic")

        // Same filter characters as Keras Tokenizer default
        private val FILTER_REGEX = Regex("""[!"#${'$'}%&()*+,\-./:;<=>?@\[\\\]^_`{|}~\t\n]""")
    }

    init {
        interpreter = Interpreter(loadModelFile(context))
        vocab = loadVocab(context)
    }

    /**
     * Classifies [text] and returns one of "brainrot", "educational", or "neutral".
     */
    fun classify(text: String): String {
        val tokens  = tokenize(text)
        val input   = Array(1) { tokens }
        val output  = Array(1) { FloatArray(4) }
        interpreter.run(input, output)
        val scores  = output[0]
        val maxIdx  = scores.indices.maxByOrNull { scores[it] } ?: 0
        return LABELS[maxIdx]
    }

    /**
     * Returns the full [ClassifierResult] including all scores.
     */
    fun classifyWithScores(text: String): ClassifierResult {
        val tokens = tokenize(text)
        val input  = Array(1) { tokens }
        val output = Array(1) { FloatArray(3) }
        interpreter.run(input, output)
        val scores = output[0]
        val maxIdx = scores.indices.maxByOrNull { scores[it] } ?: 0
        return ClassifierResult(
            label            = LABELS[maxIdx],
            brainrotScore    = scores[0],
            educationalScore = scores[1],
            neutralScore     = scores[2],
            toxicScore       = scores[3]
        )
    }

    fun close() = interpreter.close()

    // ── Preprocessing ─────────────────────────────────────────────────────────

    private fun tokenize(text: String): IntArray {
        val cleaned = text.lowercase().replace(FILTER_REGEX, " ")
        val words   = cleaned.split("\\s+".toRegex()).filter { it.isNotEmpty() }
        val ids     = IntArray(MAX_LEN) { 0 }   // 0 = PAD
        for (i in 0 until minOf(words.size, MAX_LEN)) {
            ids[i] = vocab[words[i]] ?: 1       // 1 = OOV
        }
        return ids
    }

    // ── Asset loading ─────────────────────────────────────────────────────────

    private fun loadModelFile(context: Context): MappedByteBuffer {
        val afd = context.assets.openFd(MODEL_FILE)
        return FileInputStream(afd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
    }

    /**
     * Reads vocab.txt and builds word → token_id map.
     *
     * vocab.txt structure (from Keras Tokenizer export):
     *   line 0  : <PAD>  → token 0
     *   line 1  : <OOV>  → token 1  (hardcoded)
     *   line 2  : <OOV>  → token 1  (from sorted word_index; same token, skip)
     *   line 3+ : words  → token = line_index − 1
     *
     * Formula: token_id = line_index − 1  (for line_index ≥ 3)
     */
    private fun loadVocab(context: Context): Map<String, Int> {
        val map   = mutableMapOf<String, Int>()
        val lines = context.assets.open(VOCAB_FILE).bufferedReader().readLines()
        for (i in 2 until lines.size) {
            val word = lines[i].trim()
            if (word.isNotEmpty() && !word.startsWith("<")) {
                map[word] = i - 1   // line 3 → token 2, line 4 → token 3, …
            }
        }
        return map
    }
}

data class ClassifierResult(
    val label: String,
    val brainrotScore: Float,
    val educationalScore: Float,
    val neutralScore: Float,
    val toxicScore: Float
)
