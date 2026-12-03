package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.localization.VoiceInputLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dk_jarvis_settings",
)

data class UserSettings(
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.BANGLA,
    val autoSpeakResponses: Boolean = true,
    val speechRate: Float = 1.0f,
    val aiMode: AiMode = AiMode.LOCAL_AI,
    val geminiModel: String = VerifiedModelCatalog.geminiModels.first(),
    val groqModel: String = VerifiedModelCatalog.groqModels.first(),
    val customBaseUrl: String = "https://api.openai.com/v1",
    val customModel: String = VerifiedModelCatalog.customModelPresets.first(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val voiceAssistantLanguageMode: VoiceAssistantLanguageMode = VoiceAssistantLanguageMode.AUTO,
    val voiceContinuousConversation: Boolean = true,
    val selectedTtsVoiceName: String = "",
    val sandboxBaseUrl: String = DEFAULT_STUDIO_BACKEND_URL,
) {
    companion object {
        const val DEFAULT_STUDIO_BACKEND_URL = "http://127.0.0.1:8098"
    }
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun setAppLanguage(language: AppLanguage)
    suspend fun setVoiceInputLanguage(language: VoiceInputLanguage)
    suspend fun setAutoSpeakResponses(enabled: Boolean)
    suspend fun setSpeechRate(rate: Float)
    suspend fun setAiMode(mode: AiMode)
    suspend fun setProviderModel(provider: ApiProvider, model: String)
    suspend fun setCustomBaseUrl(baseUrl: String)
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setVoiceAssistantLanguageMode(mode: VoiceAssistantLanguageMode)
    suspend fun setVoiceContinuousConversation(enabled: Boolean)
    suspend fun setSelectedTtsVoiceName(voiceName: String)
    suspend fun setSandboxBaseUrl(baseUrl: String)
}

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {
    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_responses")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val AI_MODE = stringPreferencesKey("ai_mode")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_ASSISTANT_LANG_MODE = stringPreferencesKey("voice_assistant_lang_mode")
        val VOICE_CONTINUOUS = booleanPreferencesKey("voice_continuous_conversation")
        val SELECTED_TTS_VOICE = stringPreferencesKey("selected_tts_voice_name")
        val SANDBOX_BASE_URL = stringPreferencesKey("sandbox_base_url")
    }

    override val settings: Flow<UserSettings> = context.jarvisDataStore.data.map { prefs ->
        val appLang = prefs[Keys.APP_LANGUAGE]
            ?.let { code -> AppLanguage.entries.firstOrNull { it.code == code } }
            ?: AppLanguage.ENGLISH
        val voiceLang = prefs[Keys.VOICE_LANGUAGE]
            ?.let { tag -> VoiceInputLanguage.entries.firstOrNull { it.localeTag == tag } }
            ?: VoiceInputLanguage.BANGLA
        val autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true
        val rate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.7f, 1.5f)
        val aiMode = prefs[Keys.AI_MODE]
            ?.let { id -> AiMode.entries.firstOrNull { it.id == id } }
            ?: AiMode.LOCAL_AI
        val themeMode = prefs[Keys.THEME_MODE]
            ?.let { id -> ThemeMode.entries.firstOrNull { it.id == id } }
            ?: ThemeMode.DARK
        val voiceAssistantLang = prefs[Keys.VOICE_ASSISTANT_LANG_MODE]
            ?.let { id -> VoiceAssistantLanguageMode.entries.firstOrNull { it.id == id } }
            ?: VoiceAssistantLanguageMode.AUTO

        UserSettings(
            appLanguage = appLang,
            voiceInputLanguage = voiceLang,
            autoSpeakResponses = autoSpeak,
            speechRate = rate,
            aiMode = aiMode,
            geminiModel = VerifiedModelCatalog.resolveGeminiModel(prefs[Keys.GEMINI_MODEL]),
            groqModel = prefs[Keys.GROQ_MODEL]?.takeIf { it.isNotBlank() }
                ?: VerifiedModelCatalog.groqModels.first(),
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL]?.takeIf { it.isNotBlank() }
                ?: "https://api.openai.com/v1",
            customModel = prefs[Keys.CUSTOM_MODEL]?.takeIf { it.isNotBlank() }
                ?: VerifiedModelCatalog.customModelPresets.first(),
            themeMode = themeMode,
            voiceAssistantLanguageMode = voiceAssistantLang,
            voiceContinuousConversation = prefs[Keys.VOICE_CONTINUOUS] ?: true,
            selectedTtsVoiceName = prefs[Keys.SELECTED_TTS_VOICE].orEmpty(),
            sandboxBaseUrl = migrateLegacyStudioUrl(prefs[Keys.SANDBOX_BASE_URL]),
        )
    }

    override suspend fun setAppLanguage(language: AppLanguage) {
        context.jarvisDataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }

    override suspend fun setVoiceInputLanguage(language: VoiceInputLanguage) {
        context.jarvisDataStore.edit { it[Keys.VOICE_LANGUAGE] = language.localeTag }
    }

    override suspend fun setAutoSpeakResponses(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    override suspend fun setSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.7f, 1.5f) }
    }

    override suspend fun setAiMode(mode: AiMode) {
        context.jarvisDataStore.edit { it[Keys.AI_MODE] = mode.id }
    }

    override suspend fun setProviderModel(provider: ApiProvider, model: String) {
        val trimmed = model.trim()
        if (trimmed.isEmpty()) return
        context.jarvisDataStore.edit { prefs ->
            when (provider) {
                ApiProvider.GEMINI -> prefs[Keys.GEMINI_MODEL] = VerifiedModelCatalog.resolveGeminiModel(trimmed)
                ApiProvider.GROQ -> prefs[Keys.GROQ_MODEL] = trimmed
                ApiProvider.CUSTOM -> prefs[Keys.CUSTOM_MODEL] = trimmed
                ApiProvider.DK_JARVIS_SERVER -> Unit
            }
        }
    }

    override suspend fun setCustomBaseUrl(baseUrl: String) {
        context.jarvisDataStore.edit { it[Keys.CUSTOM_BASE_URL] = baseUrl.trim() }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        context.jarvisDataStore.edit { it[Keys.THEME_MODE] = themeMode.id }
    }

    override suspend fun setVoiceAssistantLanguageMode(mode: VoiceAssistantLanguageMode) {
        context.jarvisDataStore.edit { it[Keys.VOICE_ASSISTANT_LANG_MODE] = mode.id }
    }

    override suspend fun setVoiceContinuousConversation(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.VOICE_CONTINUOUS] = enabled }
    }

    override suspend fun setSelectedTtsVoiceName(voiceName: String) {
        context.jarvisDataStore.edit { it[Keys.SELECTED_TTS_VOICE] = voiceName.trim() }
    }

    override suspend fun setSandboxBaseUrl(baseUrl: String) {
        context.jarvisDataStore.edit { it[Keys.SANDBOX_BASE_URL] = migrateLegacyStudioUrl(baseUrl) }
    }

    companion object {
        fun migrateLegacyStudioUrl(raw: String?): String {
            var trimmed = raw?.trim()?.trimEnd('/').orEmpty()
            if (trimmed.lowercase().endsWith("/health")) {
                trimmed = trimmed.dropLast("/health".length).trimEnd('/')
            }
            if (trimmed.isEmpty()) return UserSettings.DEFAULT_STUDIO_BACKEND_URL
            val lower = trimmed.lowercase()
            return if (lower == "http://127.0.0.1:8097" || lower == "http://localhost:8097") {
                UserSettings.DEFAULT_STUDIO_BACKEND_URL
            } else {
                trimmed
            }
        }
    }
}

class InMemorySettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state.asStateFlow()

    override suspend fun setAppLanguage(language: AppLanguage) {
        state.value = state.value.copy(appLanguage = language)
    }

    override suspend fun setVoiceInputLanguage(language: VoiceInputLanguage) {
        state.value = state.value.copy(voiceInputLanguage = language)
    }

    override suspend fun setAutoSpeakResponses(enabled: Boolean) {
        state.value = state.value.copy(autoSpeakResponses = enabled)
    }

    override suspend fun setSpeechRate(rate: Float) {
        state.value = state.value.copy(speechRate = rate.coerceIn(0.7f, 1.5f))
    }

    override suspend fun setAiMode(mode: AiMode) {
        state.value = state.value.copy(aiMode = mode)
    }

    override suspend fun setProviderModel(provider: ApiProvider, model: String) {
        val trimmed = model.trim()
        if (trimmed.isEmpty()) return
        state.value = when (provider) {
            ApiProvider.GEMINI -> state.value.copy(geminiModel = VerifiedModelCatalog.resolveGeminiModel(trimmed))
            ApiProvider.GROQ -> state.value.copy(groqModel = trimmed)
            ApiProvider.CUSTOM -> state.value.copy(customModel = trimmed)
            ApiProvider.DK_JARVIS_SERVER -> state.value
        }
    }

    override suspend fun setCustomBaseUrl(baseUrl: String) {
        state.value = state.value.copy(customBaseUrl = baseUrl.trim())
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        state.value = state.value.copy(themeMode = themeMode)
    }

    override suspend fun setVoiceAssistantLanguageMode(mode: VoiceAssistantLanguageMode) {
        state.value = state.value.copy(voiceAssistantLanguageMode = mode)
    }

    override suspend fun setVoiceContinuousConversation(enabled: Boolean) {
        state.value = state.value.copy(voiceContinuousConversation = enabled)
    }

    override suspend fun setSelectedTtsVoiceName(voiceName: String) {
        state.value = state.value.copy(selectedTtsVoiceName = voiceName.trim())
    }

    override suspend fun setSandboxBaseUrl(baseUrl: String) {
        state.value = state.value.copy(
            sandboxBaseUrl = DataStoreSettingsRepository.migrateLegacyStudioUrl(baseUrl),
        )
    }
}
