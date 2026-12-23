package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

object GeminiVoiceTranslator {
    private const val TAG = "GeminiVoiceTranslator"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
    )

    private val voiceTranslationSchema = Schema.obj(
        properties = mapOf(
            "speechDetected" to Schema.boolean(description = "True if intelligible human speech is present in the audio"),
            "transcript" to Schema.string(description = "Verbatim transcription of spoken words in their original language"),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("ur", "en", "other"),
                description = "Primary language spoken in the audio: 'ur' for Urdu, 'en' for English, 'other' otherwise",
            ),
            "translatedText" to Schema.string(description = "Natural translation in the requested target language (or verbatim transcript if already in target language)"),
        ),
    )

    private val textTranslationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.enumeration(
                values = listOf("ur", "en", "other"),
                description = "Primary language of the source text: 'ur' for Urdu/Roman Urdu, 'en' for English, 'other' otherwise",
            ),
            "translatedText" to Schema.string(description = "Natural translation in the requested target language (or cleaned original text if already in target language)"),
        ),
    )

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
    )

    private val primaryVoiceModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, voiceTranslationSchema)
    }

    private val fallbackVoiceModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, voiceTranslationSchema)
    }

    private val primaryTextModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, textTranslationSchema)
    }

    private val fallbackTextModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, textTranslationSchema)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun transcribeAndTranslateAudio(
        audioBytes: ByteArray,
        mimeType: String,
        targetLang: String,
    ): Result<String> {
        if (audioBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Voice clip is empty."))
        }
        if (audioBytes.size > MAX_INLINE_AUDIO_BYTES) {
            return Result.failure(IllegalArgumentException("Voice clip exceeds maximum size."))
        }
        val cleanMime = mimeType.ifBlank { "audio/mp4" }
        val targetLangName = if (targetLang == "ur") "Urdu (Arabic/Nastaliq Urdu script)" else "English"
        val promptText = buildString {
            appendLine("Listen carefully to the spoken words in this voice message.")
            appendLine("1. Transcribe the exact spoken words verbatim into 'transcript' and set 'speechDetected' = true. If there is no intelligible speech (only silence or noise), set 'speechDetected' = false and 'transcript' = \"\".")
            appendLine("2. Set 'detectedLanguage' to 'ur' (if Urdu/Hindi spoken), 'en' (if English spoken), or 'other'.")
            appendLine("3. For 'translatedText':")
            if (targetLang == "en") {
                appendLine("   - If 'detectedLanguage' is 'ur' or 'other', translate the spoken transcript accurately into natural English.")
                appendLine("   - If 'detectedLanguage' is 'en', keep the clean English transcript as-is.")
            } else {
                appendLine("   - If 'detectedLanguage' is 'en' or 'other', translate the spoken transcript accurately into natural $targetLangName.")
                appendLine("   - If 'detectedLanguage' is 'ur', keep the spoken Urdu transcript written cleanly in Urdu script.")
            }
            appendLine("Do NOT output placeholder phrases like 'Voice message' or duration labels unless the speaker literally spoke those words.")
        }

        return try {
            val jsonStr = runWithFallback(primaryVoiceModel, fallbackVoiceModel) { model ->
                val req = content {
                    inlineData(audioBytes, cleanMime)
                    text(promptText)
                }
                val buffer = StringBuilder()
                model.generateContentStream(req).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("Could not transcribe voice message."))
            }
            val json = JSONObject(jsonStr)
            val speechDetected = json.optBoolean("speechDetected", false)
            val transcript = json.optString("transcript").trim()
            val detectedLang = json.optString("detectedLanguage").trim().lowercase()
            val translated = json.optString("translatedText").trim()

            if (!speechDetected || transcript.isBlank()) {
                return Result.success("Could not detect speech in this voice message.")
            }

            val finalOutput = when {
                detectedLang == targetLang -> transcript
                translated.isNotBlank() -> translated
                else -> transcript
            }
            val label = if (targetLang == "ur") "UR" else "EN"
            Result.success("$label: $finalOutput".take(1500))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice transcription timed out", e)
            Result.failure(IllegalStateException("Voice translation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice transcription failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Voice translation failed. Please try again."))
        }
    }

    suspend fun translateText(
        sourceText: String,
        targetLang: String,
    ): Result<String> {
        val clean = sourceText.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("No text available to translate."))
        }
        val targetLangName = if (targetLang == "ur") "Urdu (Urdu script)" else "English"
        val prompt = buildString {
            appendLine("Detect the language of the message below ('ur' for Urdu/Roman Urdu, 'en' for English, 'other' otherwise).")
            if (targetLang == "en") {
                appendLine("Translate the message accurately into natural English (or keep clean English if already in English).")
            } else {
                appendLine("Translate the message accurately into natural $targetLangName (or write cleanly in Urdu script if already in Urdu/Roman Urdu).")
            }
            appendLine()
            append("Message: ")
            append(clean.take(1500))
        }

        return try {
            val jsonStr = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("Translation returned empty response."))
            }
            val json = JSONObject(jsonStr)
            val translated = json.optString("translatedText").trim().ifBlank { clean }
            val label = if (targetLang == "ur") "UR" else "EN"
            Result.success("$label: $translated".take(1500))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Text translation timed out", e)
            Result.failure(IllegalStateException("Translation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Text translation failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Translation failed. Please try again."))
        }
    }
}
