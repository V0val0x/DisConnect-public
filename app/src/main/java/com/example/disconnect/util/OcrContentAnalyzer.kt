package com.example.disconnect.util

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/**
 * Scans a [Bitmap] with Google ML Kit OCR and classifies the on-screen content
 * as "brainrot", "educational", or "neutral".
 *
 * ## Classification pipeline
 * 1. **TFLite model** (`content_classifier.tflite`) — primary, when [context] is provided.
 * 2. **Keyword matching** — fallback if the model fails to load.
 *
 * Instantiate with context to enable TFLite:
 * ```kotlin
 * val analyzer = OcrContentAnalyzer(context)
 * ```
 * or without for keyword-only mode (backwards-compatible):
 * ```kotlin
 * val analyzer = OcrContentAnalyzer()
 * ```
 */
class OcrContentAnalyzer(context: Context? = null) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** TFLite classifier; null if context not provided or model failed to load. */
    private val tfliteClassifier: TfliteContentClassifier? = context?.let {
        try { TfliteContentClassifier(it) } catch (_: Exception) { null }
    }

    // ── Keyword fallback lists ────────────────────────────────────────────────

    internal val brainrotKeywords = setOf(
        "reels", "reel", "tiktok", "tik tok",
        "shorts", "short", "fyp", "for you",
        "foryou", "foryoupage", "#fyp",
        "trending", "viral", "explore",
        "swipe up", "follow for more",
        "live now", "watch now",
        // gen-z slang from vocab
        "gyatt", "glizzy", "rizz", "bussin", "skibidi",
        "sigma", "mewing", "looksmaxxing", "aura", "delulu",
        "npc", "pov", "ong", "fanum",
    )

    internal val toxicKeywords = setOf(
        "kys", "kill yourself", "retard", "faggot", "slut",
        "loser", "ugly", "fat", "worthless", "hate you", "freak",
        "nobody likes you", "go die", "you're disgusting", "kill urself",
        "end yourself",
    )

    // Hard overrides — always toxic regardless of TFLite output.
    // These are names/topics the model was not trained on.
    // Map value = human-readable subcategory label.
    internal val toxicOverrideKeywords = mapOf(
        // Political extremism
        "charlie kirk"      to "political extremism",
        "andrew tate"       to "political extremism",
        "nick fuentes"      to "political extremism",
        "proud boys"        to "political extremism",
        "neo nazi"          to "political extremism",
        "white supremacy"   to "political extremism",
        "white nationalist" to "political extremism",
        // Sexual exploitation
        "p diddy"           to "exploitation",
        "diddy"             to "exploitation",
        "puff daddy"        to "exploitation",
        "jeffrey epstein"   to "exploitation",
        "epstein island"    to "exploitation",
        // Self-harm / drug content
        "suicide method"    to "self-harm",
        "how to kill"       to "self-harm",
        "overdose tutorial" to "self-harm",
        "how to make meth"  to "drug content",
        // Violent extremism
        "jihad attack"      to "violent extremism",
        "isis propaganda"   to "violent extremism",
        "al qaeda"          to "violent extremism",
    )

    internal val educationalKeywords = setOf(
        "lesson", "course", "lecture", "quiz",
        "chapter", "tutorial", "learn", "study",
        "exercise", "homework", "definition",
        "explained", "how to", "science", "math",
        // extra from vocab
        "programming", "calculus", "algorithm",
        "physics", "chemistry", "biology", "history",
        "philosophy", "psychology", "geography",
    )

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Runs ML Kit OCR on [bitmap], then classifies the extracted text.
     */
    suspend fun analyze(bitmap: Bitmap): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.processImage(image)
        return analyzeText(visionText.text)
    }

    /**
     * Classifies already-extracted text without an OCR pass.
     *
     * Uses the TFLite model when available; falls back to keyword matching otherwise.
     */
    fun analyzeText(text: String): OcrResult {
        if (text.isBlank()) {
            return OcrResult(rawText = text, detectedKeywords = emptyList(), contentLabel = "neutral")
        }

        // Hard override: always toxic regardless of TFLite model output
        val lower = text.lowercase()
        val overrideMatch = toxicOverrideKeywords.entries
            .firstOrNull { (kw, _) -> lower.contains(kw) }
        if (overrideMatch != null) {
            return OcrResult(
                rawText          = text,
                detectedKeywords = emptyList(),
                contentLabel     = "toxic",
                triggerKeyword   = "[${overrideMatch.value}] ${extractContextLine(text, overrideMatch.key)}"
            )
        }

        // ── TFLite path ───────────────────────────────────────────────────────
        tfliteClassifier?.let { clf ->
            return try {
                val result = clf.classifyWithScores(text)
                OcrResult(
                    rawText          = text,
                    detectedKeywords = emptyList(),
                    contentLabel     = result.label,
                    confidence       = maxOf(result.brainrotScore, result.educationalScore, result.neutralScore, result.toxicScore)
                )
            } catch (_: Exception) {
                keywordAnalyze(text)   // graceful fallback per inference error
            }
        }

        // ── Keyword fallback ──────────────────────────────────────────────────
        return keywordAnalyze(text)
    }

    /**
     * Finds the first line in [text] that contains [keyword] (case-insensitive).
     * Falls back to the first non-trivial line, then to the raw text start.
     * Capped at 120 chars so the notification body stays readable.
     */
    private fun extractContextLine(text: String, keyword: String): String {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotBlank() }
        return (lines.firstOrNull { it.lowercase().contains(keyword) }
            ?: lines.firstOrNull { it.length > 10 }
            ?: text)
            .take(120)
    }

    private fun keywordAnalyze(text: String): OcrResult {
        val lower        = text.lowercase()
        val toxicHits    = toxicKeywords.filter { lower.contains(it) }
        val brainrotHits = brainrotKeywords.filter { lower.contains(it) }
        val eduHits      = educationalKeywords.filter { lower.contains(it) }
        // Priority: toxic > brainrot > educational > neutral
        val label = when {
            toxicHits.isNotEmpty()    -> "toxic"
            brainrotHits.isNotEmpty() -> "brainrot"
            eduHits.isNotEmpty()      -> "educational"
            else                      -> "neutral"
        }
        val triggerKw = when (label) {
            "toxic" -> toxicHits.firstOrNull()?.let { kw ->
                "[cyberbullying/toxic] ${extractContextLine(text, kw)}"
            }
            else -> null  // brainrot: label alone is enough; no snippet
        }
        return OcrResult(
            rawText          = text,
            detectedKeywords = toxicHits + brainrotHits + eduHits,
            contentLabel     = label,
            triggerKeyword   = triggerKw
        )
    }

    fun close() {
        recognizer.close()
        tfliteClassifier?.close()
    }
}

// ── Suspend bridge for ML Kit Task API ────────────────────────────────────────

private suspend fun com.google.mlkit.vision.text.TextRecognizer.processImage(
    image: InputImage
): com.google.mlkit.vision.text.Text = suspendCoroutine { cont ->
    process(image)
        .addOnSuccessListener  { cont.resume(it) }
        .addOnFailureListener  { cont.resumeWithException(it) }
}

// ── Result data class ─────────────────────────────────────────────────────────

data class OcrResult(
    val rawText: String,
    val detectedKeywords: List<String>,
    /** "brainrot" | "educational" | "neutral" | "toxic" */
    val contentLabel: String,
    /** Confidence [0.0, 1.0]; -1.0 when using keyword fallback */
    val confidence: Float = -1f,
    /** Structured trigger: e.g. "[political extremism] andrew tate" or "[brainrot] skibidi" */
    val triggerKeyword: String? = null
)
