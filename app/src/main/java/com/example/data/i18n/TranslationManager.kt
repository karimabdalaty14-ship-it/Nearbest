package com.example.data.i18n

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

@Immutable
data class AppLanguage(
    val code: String,
    val name: String,
    val isRtl: Boolean
)

/**
 * Loads modular JSON translation files from assets/translations/<code>.json
 * and merges live Admin Panel overrides from Firestore.
 */
class TranslationManager(private val context: Context) {

    private val _languages = MutableStateFlow<List<AppLanguage>>(emptyList())
    val languages: StateFlow<List<AppLanguage>> = _languages.asStateFlow()

    private val _currentLanguage = MutableStateFlow(AppLanguage("ar", "العربية", true))
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    private val fallbackAr: Map<String, String>
    private val fallbackEn: Map<String, String>
    private var activeStrings: Map<String, String> = emptyMap()
    private var adminOverrides: Map<String, Map<String, String>> = emptyMap()

    init {
        val loadedLangs = loadLanguageManifest()
        _languages.value = loadedLangs
        fallbackAr = loadTranslationFile("ar")
        fallbackEn = loadTranslationFile("en")

        val detectedCode = detectInitialLanguageCode(loadedLangs)
        setLanguage(detectedCode)
    }

    private fun loadLanguageManifest(): List<AppLanguage> {
        return try {
            val raw = context.assets.open("translations/languages.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                AppLanguage(
                    code = obj.getString("code"),
                    name = obj.getString("name"),
                    isRtl = obj.optBoolean("rtl", false)
                )
            }
        } catch (_: Exception) {
            listOf(
                AppLanguage("ar", "العربية", true),
                AppLanguage("en", "English", false)
            )
        }
    }

    private fun detectInitialLanguageCode(supported: List<AppLanguage>): String {
        val locale = Locale.getDefault()
        val lang = locale.language.lowercase()
        val country = locale.country.uppercase()
        // Arabic is default for users in Egypt or Arabic system locales
        if (country == "EG" || lang == "ar") return "ar"
        val exactTag = "$lang-$country"
        return supported.firstOrNull { it.code.equals(exactTag, ignoreCase = true) }?.code
            ?: supported.firstOrNull { it.code.equals(lang, ignoreCase = true) }?.code
            ?: "ar"
    }

    private fun loadTranslationFile(code: String): Map<String, String> {
        return try {
            val raw = context.assets.open("translations/$code.json").bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    if (key != "_meta") {
                        put(key, json.optString(key, ""))
                    }
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun setLanguage(code: String) {
        val meta = _languages.value.firstOrNull { it.code == code }
            ?: AppLanguage("ar", "العربية", true)
        _currentLanguage.value = meta
        activeStrings = loadTranslationFile(meta.code)
    }

    fun applyAdminOverrides(overrides: Map<String, Map<String, String>>) {
        adminOverrides = overrides
    }

    fun tr(key: String): String {
        val code = _currentLanguage.value.code
        val overrideVal = adminOverrides[code]?.get(key)
        if (!overrideVal.isNullOrBlank()) return overrideVal
        val activeVal = activeStrings[key]
        if (!activeVal.isNullOrBlank()) return activeVal
        // Fallback to English for non-Arabic languages, or Arabic if Arabic is selected
        return if (_currentLanguage.value.isRtl) {
            fallbackAr[key] ?: fallbackEn[key] ?: key
        } else {
            fallbackEn[key] ?: fallbackAr[key] ?: key
        }
    }
}
