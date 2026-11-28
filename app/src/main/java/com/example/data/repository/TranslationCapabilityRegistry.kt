package com.example.data.repository

import android.speech.tts.TextToSpeech
import com.example.domain.model.IndianLanguage
import java.util.Locale

data class TranslationLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val ttsLocaleTag: String,
    val isIndianLanguage: Boolean
)

data class TranslationProviderCapability(
    val providerId: String,
    val providerVersion: String,
    val supportedLanguageCodes: Set<String>,
    val supportsAutoDetect: Boolean = true,
    val supportsTtsSynthesis: Boolean = true
)

/**
 * Capability registry for on-demand multilingual translation and TTS.
 * Allows updating supported languages or switching provider versions without UI/app redesign.
 */
object TranslationCapabilityRegistry {
    const val ACTIVE_PROVIDER_ID = "firebase_ai_gemini"
    const val ACTIVE_PROVIDER_VERSION = "gemini-3.5-flash-lite-v2"

    val ALL_LANGUAGES: List<TranslationLanguage> = buildList {
        IndianLanguage.entries.forEach { lang ->
            add(
                TranslationLanguage(
                    code = lang.code,
                    displayName = lang.displayName,
                    nativeLabel = lang.nativeLabel,
                    ttsLocaleTag = lang.ttsLocaleTag,
                    isIndianLanguage = true
                )
            )
        }
        // Full Indian Local Languages
        add(TranslationLanguage("ml", "Malayalam", "മലയാളം", "ml-IN", isIndianLanguage = true))
        add(TranslationLanguage("pa", "Punjabi", "ਪੰਜਾਬੀ", "pa-IN", isIndianLanguage = true))
        add(TranslationLanguage("or", "Odia", "ଓଡ଼ିଆ", "or-IN", isIndianLanguage = true))
        add(TranslationLanguage("ur", "Urdu", "اردو", "ur-IN", isIndianLanguage = true))
        add(TranslationLanguage("as", "Assamese", "অসমীয়া", "as-IN", isIndianLanguage = true))
        add(TranslationLanguage("bho", "Bhojpuri", "भोजपुरी", "hi-IN", isIndianLanguage = true))
        add(TranslationLanguage("mai", "Maithili", "मैथिली", "hi-IN", isIndianLanguage = true))
        add(TranslationLanguage("kok", "Konkani", "कोंकणी", "kok-IN", isIndianLanguage = true))
        add(TranslationLanguage("ne", "Nepali", "नेपाली", "ne-NP", isIndianLanguage = true))
        add(TranslationLanguage("ks", "Kashmiri", "कॉशुर / کٲشُر", "ks-IN", isIndianLanguage = true))
        add(TranslationLanguage("sd", "Sindhi", "सिंधी / سنڌي", "sd-IN", isIndianLanguage = true))
        add(TranslationLanguage("doi", "Dogri", "डोगरी", "doi-IN", isIndianLanguage = true))
        add(TranslationLanguage("mni", "Manipuri", "ꯃꯩꯇꯩꯂꯣꯟ", "mni-IN", isIndianLanguage = true))
        add(TranslationLanguage("sat", "Santali", "ᱥᱟᱱᱛᱟᱲᱤ", "sat-IN", isIndianLanguage = true))
        add(TranslationLanguage("brx", "Bodo", "बड़ो", "brx-IN", isIndianLanguage = true))
        add(TranslationLanguage("sa", "Sanskrit", "संस्कृतम्", "sa-IN", isIndianLanguage = true))

        // Global / International Languages
        add(TranslationLanguage("en-gb", "English (Global)", "English", "en-GB", isIndianLanguage = false))
        add(TranslationLanguage("es", "Spanish", "Español", "es-ES", isIndianLanguage = false))
        add(TranslationLanguage("fr", "French", "Français", "fr-FR", isIndianLanguage = false))
        add(TranslationLanguage("de", "German", "Deutsch", "de-DE", isIndianLanguage = false))
        add(TranslationLanguage("ar", "Arabic", "العربية", "ar-SA", isIndianLanguage = false))
        add(TranslationLanguage("ja", "Japanese", "日本語", "ja-JP", isIndianLanguage = false))
        add(TranslationLanguage("ko", "Korean", "한국어", "ko-KR", isIndianLanguage = false))
        add(TranslationLanguage("pt", "Portuguese", "Português", "pt-BR", isIndianLanguage = false))
        add(TranslationLanguage("zh", "Chinese (Simplified)", "中文", "zh-CN", isIndianLanguage = false))
        add(TranslationLanguage("ru", "Russian", "Русский", "ru-RU", isIndianLanguage = false))
        add(TranslationLanguage("it", "Italian", "Italiano", "it-IT", isIndianLanguage = false))
        add(TranslationLanguage("tr", "Turkish", "Türkçe", "tr-TR", isIndianLanguage = false))
        add(TranslationLanguage("id", "Indonesian", "Bahasa Indonesia", "id-ID", isIndianLanguage = false))
        add(TranslationLanguage("ms", "Malay", "Bahasa Melayu", "ms-MY", isIndianLanguage = false))
        add(TranslationLanguage("th", "Thai", "ไทย", "th-TH", isIndianLanguage = false))
        add(TranslationLanguage("vi", "Vietnamese", "Tiếng Việt", "vi-VN", isIndianLanguage = false))
        add(TranslationLanguage("nl", "Dutch", "Nederlands", "nl-NL", isIndianLanguage = false))
        add(TranslationLanguage("sw", "Swahili", "Kiswahili", "sw-KE", isIndianLanguage = false))
    }

    val INDIAN_LOCAL_LANGUAGES: List<TranslationLanguage> = ALL_LANGUAGES.filter { it.isIndianLanguage }
    val GLOBAL_LANGUAGES: List<TranslationLanguage> = ALL_LANGUAGES.filter { !it.isIndianLanguage }

    private var activeCapability = TranslationProviderCapability(
        providerId = ACTIVE_PROVIDER_ID,
        providerVersion = ACTIVE_PROVIDER_VERSION,
        supportedLanguageCodes = ALL_LANGUAGES.map { it.code }.toSet(),
        supportsAutoDetect = true,
        supportsTtsSynthesis = true
    )

    fun currentCapability(): TranslationProviderCapability = activeCapability

    fun updateCapabilityForTestingOrRemoteConfig(capability: TranslationProviderCapability) {
        activeCapability = capability
    }

    fun resetDefaultCapability() {
        activeCapability = TranslationProviderCapability(
            providerId = ACTIVE_PROVIDER_ID,
            providerVersion = ACTIVE_PROVIDER_VERSION,
            supportedLanguageCodes = ALL_LANGUAGES.map { it.code }.toSet(),
            supportsAutoDetect = true,
            supportsTtsSynthesis = true
        )
    }

    fun isLanguageSupported(code: String): Boolean =
        activeCapability.supportedLanguageCodes.any { it.equals(code, ignoreCase = true) }

    fun findLanguage(code: String?): TranslationLanguage? =
        ALL_LANGUAGES.firstOrNull { it.code.equals(code, ignoreCase = true) }

    fun resolveOrFallback(code: String?): TranslationLanguage =
        findLanguage(code) ?: ALL_LANGUAGES.first()

    fun buildCacheId(
        postId: String,
        postVersion: Long,
        targetLangCode: String,
        providerVersion: String = activeCapability.providerVersion
    ): String {
        val safeLang = targetLangCode.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
        val safeProv = providerVersion.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "${postId}_v${postVersion}_${safeLang}_${safeProv}"
    }

    fun buildDocKey(
        postVersion: Long,
        targetLangCode: String,
        providerVersion: String = activeCapability.providerVersion
    ): String {
        val safeLang = targetLangCode.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
        val safeProv = providerVersion.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "v${postVersion}_${safeLang}_${safeProv}"
    }

    fun isTtsLocaleAvailable(tts: TextToSpeech?, localeTag: String): Boolean {
        val engine = tts ?: return false
        return runCatching {
            val res = engine.isLanguageAvailable(Locale.forLanguageTag(localeTag))
            res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }.getOrDefault(false)
    }
}
