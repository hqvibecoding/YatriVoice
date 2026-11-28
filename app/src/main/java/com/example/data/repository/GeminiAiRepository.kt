package com.example.data.repository

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.domain.model.IndianLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class UnsupportedLanguageException(
    val languageCode: String,
    message: String = "Translation to '$languageCode' is currently unavailable with active provider."
) : UnsupportedOperationException(message)

data class TranscriptionResult(
    val transcript: String,
    val detectedLanguageCode: String,
    val detectedLanguageName: String
)

data class TranslationResult(
    val translatedText: String,
    val detectedSourceLanguage: String,
    val providerVersion: String = TranslationCapabilityRegistry.currentCapability().providerVersion,
    val translatedAudioRef: String = "",
    val isMachineGenerated: Boolean = true
)

data class SynthesizedAudio(
    val bytes: ByteArray,
    val mimeType: String
)

class GeminiAiRepository {

    private val transcriptionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "transcript" to Schema.string("Accurate transcription in the original spoken language"),
                "detectedLanguageCode" to Schema.string("ISO 639-1 or ISO 639-3 language code"),
                "detectedLanguageName" to Schema.string("Human readable language name")
            )
        )
    }

    private val translationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "translatedText" to Schema.string("Natural, context-accurate translation in target language preserving railway codes, train numbers, and real passenger intent"),
                "detectedSourceLanguage" to Schema.string("Auto-detected source language name and code, e.g. Hindi (hi) or Hinglish (hi-en)")
            )
        )
    }

    private val primaryTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.1f
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
            }
        )
    }

    private val fallbackTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.1f
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
            }
        )
    }

    // Ultra-fast low-latency primary translation model
    private val primaryTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = translationSchema
            }
        )
    }

    private val fallbackTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = translationSchema
            }
        )
    }

    private val ttsAudioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            }
        )
    }

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4"
    ): Result<TranscriptionResult> = withContext(Dispatchers.IO) {
        if (audioBytes.size < 256) {
            return@withContext Result.failure(IllegalArgumentException("Voice recording is too short or empty."))
        }
        if (audioBytes.size > 15_000_000) {
            return@withContext Result.failure(IllegalArgumentException("Voice recording exceeds 15 MB inline limit."))
        }
        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                "Transcribe this Indian railway passenger voice note accurately in its spoken language. " +
                    "Detect the ISO 639-1 language code and preserve exact train, coach, and station meaning."
            )
        }
        try {
            val response = try {
                withTimeout(35_000L) {
                    primaryTranscriptionModel.generateContent(promptContent)
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    Log.w(TAG, "Fast transcription timed out, retrying with gemini-3.8-flash")
                    withTimeout(45_000L) {
                        fallbackTranscriptionModel.generateContent(promptContent)
                    }
                } else {
                    throw e
                }
            } catch (primaryErr: Exception) {
                Log.w(TAG, "Fast transcription error, retrying with gemini-3.8-flash: ${primaryErr.message}")
                withTimeout(45_000L) {
                    fallbackTranscriptionModel.generateContent(promptContent)
                }
            }

            val raw = response.text ?: return@withContext Result.failure(
                IllegalStateException("Empty transcription response")
            )
            val json = JSONObject(raw)
            Result.success(
                TranscriptionResult(
                    transcript = json.optString("transcript", "").trim(),
                    detectedLanguageCode = json.optString("detectedLanguageCode", "en").lowercase(),
                    detectedLanguageName = json.optString("detectedLanguageName", "English")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out", e)
            Result.failure(IllegalStateException("Transcription timed out. Tap Retry or type a summary."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            Result.failure(e)
        }
    }

    suspend fun translatePostText(
        originalText: String,
        sourceLanguage: String,
        targetLanguage: TranslationLanguage
    ): Result<TranslationResult> = withContext(Dispatchers.IO) {
        if (originalText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No text or transcript available to translate"))
        }
        val capability = TranslationCapabilityRegistry.currentCapability()
        if (!TranslationCapabilityRegistry.isLanguageSupported(targetLanguage.code)) {
            return@withContext Result.failure(
                UnsupportedLanguageException(
                    languageCode = targetLanguage.code,
                    message = "${targetLanguage.displayName} is not supported by translation provider ${capability.providerVersion}."
                )
            )
        }
        val sourceHint = if (sourceLanguage.isBlank() || sourceLanguage.equals("auto", ignoreCase = true)) {
            "auto-detect the source language (including Hinglish, regional mixed speech, or voice transcripts)"
        } else {
            "auto-detect (hint: '$sourceLanguage', handling mixed regional speech/Hinglish naturally)"
        }
        val promptText = "You are an expert multilingual Indian Railways passenger communication translator. " +
            "Please $sourceHint, deeply understand the passenger's real situation, colloquial phrasing, and tone, " +
            "and translate cleanly and naturally into fluent ${targetLanguage.displayName} (${targetLanguage.nativeLabel}, code '${targetLanguage.code}') " +
            "as a helpful native speaker would say it—never literal word-for-word gibberish. " +
            "Preserve train numbers, coach codes (like B1, S3), platform numbers, and station codes accurately.\n\n" +
            originalText

        try {
            val response = try {
                withTimeout(30_000L) {
                    primaryTranslationModel.generateContent(promptText)
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    Log.w(TAG, "Fast translation timed out, retrying with gemini-3.8-flash")
                    withTimeout(40_000L) {
                        fallbackTranslationModel.generateContent(promptText)
                    }
                } else {
                    throw e
                }
            } catch (primaryErr: Exception) {
                Log.w(TAG, "Fast translation error, retrying with gemini-3.8-flash: ${primaryErr.message}")
                withTimeout(40_000L) {
                    fallbackTranslationModel.generateContent(promptText)
                }
            }

            val raw = response.text ?: return@withContext Result.failure(
                IllegalStateException("Empty translation response")
            )
            val json = JSONObject(raw)
            val translated = json.optString("translatedText", "").trim()
            if (translated.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Translation returned empty content"))
            }
            Result.success(
                TranslationResult(
                    translatedText = translated,
                    detectedSourceLanguage = json.optString("detectedSourceLanguage", sourceLanguage.ifBlank { "Auto" }),
                    providerVersion = capability.providerVersion,
                    translatedAudioRef = if (capability.supportsTtsSynthesis) "tts:${targetLanguage.ttsLocaleTag}" else "",
                    isMachineGenerated = true
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out", e)
            Result.failure(IllegalStateException("Translation timed out. Please tap Retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            Result.failure(e)
        }
    }

    suspend fun translateAudio(
        audioBytes: ByteArray,
        targetLanguage: TranslationLanguage,
        mimeType: String = "audio/mp4"
    ): Result<TranslationResult> = withContext(Dispatchers.IO) {
        if (audioBytes.size < 256) {
            return@withContext Result.failure(IllegalArgumentException("Voice note is empty or too short to translate."))
        }
        val capability = TranslationCapabilityRegistry.currentCapability()
        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                "Listen carefully to this railway passenger voice note, understand the speaker's real meaning, " +
                    "colloquial idioms, and context, auto-detect the spoken language, and translate it naturally into fluent " +
                    "${targetLanguage.displayName} (${targetLanguage.nativeLabel}, code '${targetLanguage.code}'). " +
                    "Preserve station codes, train numbers, and coach numbers accurately."
            )
        }
        try {
            val response = try {
                withTimeout(35_000L) {
                    primaryTranslationModel.generateContent(promptContent)
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    withTimeout(45_000L) {
                        fallbackTranslationModel.generateContent(promptContent)
                    }
                } else {
                    throw e
                }
            } catch (_: Exception) {
                withTimeout(45_000L) {
                    fallbackTranslationModel.generateContent(promptContent)
                }
            }

            val raw = response.text ?: return@withContext Result.failure(
                IllegalStateException("Empty audio translation response")
            )
            val json = JSONObject(raw)
            val translated = json.optString("translatedText", "").trim()
            if (translated.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Translation returned empty content"))
            }
            Result.success(
                TranslationResult(
                    translatedText = translated,
                    detectedSourceLanguage = json.optString("detectedSourceLanguage", "Voice Auto"),
                    providerVersion = capability.providerVersion,
                    translatedAudioRef = if (capability.supportsTtsSynthesis) "tts:${targetLanguage.ttsLocaleTag}" else "",
                    isMachineGenerated = true
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio translation timed out", e)
            Result.failure(IllegalStateException("Audio translation timed out. Please tap Retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio translation failed", e)
            Result.failure(e)
        }
    }

    /**
     * Cloud TTS fallback via Gemini 3.1 Flash TTS when on-device Android TTS lacks voice packs
     * for regional Indian or international languages.
     */
    suspend fun synthesizeSpeechAudio(
        text: String,
        targetLanguage: TranslationLanguage
    ): Result<SynthesizedAudio> = withContext(Dispatchers.IO) {
        if (text.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No text to speak."))
        }
        try {
            val response = withTimeout(35_000L) {
                ttsAudioModel.generateContent(
                    "Read the following message aloud clearly and naturally in ${targetLanguage.displayName} " +
                        "(${targetLanguage.nativeLabel}, locale ${targetLanguage.ttsLocaleTag}). Speak only this message:\n\n$text"
                )
            }
            val audioPart = response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.inlineData.isNotEmpty() }
            if (audioPart != null) {
                Result.success(
                    SynthesizedAudio(
                        bytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType
                    )
                )
            } else {
                Result.failure(IllegalStateException("Cloud TTS returned no audio stream."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud TTS synthesis failed for ${targetLanguage.code}", e)
            Result.failure(e)
        }
    }

    suspend fun translatePostText(
        originalText: String,
        sourceLanguage: String,
        targetLanguage: IndianLanguage
    ): Result<TranslationResult> = translatePostText(
        originalText = originalText,
        sourceLanguage = sourceLanguage,
        targetLanguage = TranslationCapabilityRegistry.resolveOrFallback(targetLanguage.code)
    )

    companion object {
        private const val TAG = "GeminiAiRepository"
    }
}

class TranslatedTtsPlayer(context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            isReady = status == TextToSpeech.SUCCESS
        }
    }

    fun isLanguageAvailable(language: TranslationLanguage): Boolean {
        val engine = tts ?: return false
        if (!isReady) return false
        return TranslationCapabilityRegistry.isTtsLocaleAvailable(engine, language.ttsLocaleTag)
    }

    fun speak(text: String, language: TranslationLanguage): Boolean {
        val engine = tts ?: return false
        if (!isReady || text.isBlank()) return false
        val locale = Locale.forLanguageTag(language.ttsLocaleTag)
        val avail = engine.isLanguageAvailable(locale)
        if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
            val baseLang = language.ttsLocaleTag.substringBefore("-")
            val fallbackLocale = Locale.forLanguageTag(baseLang)
            val fallbackRes = engine.isLanguageAvailable(fallbackLocale)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                return false
            }
            engine.language = fallbackLocale
        } else {
            engine.language = locale
        }
        val result = engine.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "yatrivoice_tts_${System.currentTimeMillis()}"
        )
        return result == TextToSpeech.SUCCESS
    }

    fun speak(text: String, language: IndianLanguage): Boolean =
        speak(text, TranslationCapabilityRegistry.resolveOrFallback(language.code))

    fun stop() {
        tts?.stop()
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
