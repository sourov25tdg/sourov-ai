package com.example.data

enum class AiMode(val id: String, val labelEn: String, val labelBn: String) {
    DK_JARVIS_AI("dk_jarvis_ai", "DK JARVIS AI", "DK JARVIS AI"),
    LOCAL_AI("local_ai", "Local AI", "লোকাল AI"),
    GEMINI_API("gemini_api", "Gemini API", "Gemini API"),
    GROQ_API("groq_api", "Groq API", "Groq API"),
    CUSTOM_API("custom_api", "Custom API", "কাস্টম API"),
}

enum class ApiProvider(val id: String, val displayName: String) {
    DK_JARVIS_SERVER("dk_jarvis_server", "DK JARVIS AI"),
    GEMINI("gemini", "Google Gemini API"),
    GROQ("groq", "Groq API"),
    CUSTOM("custom", "Custom OpenAI-Compatible API"),
}

enum class VoiceAssistantLanguageMode(val id: String, val labelEn: String, val labelBn: String) {
    AUTO("auto", "Auto Detect", "অটো ডিটেক্ট"),
    BANGLA("bn-BD", "Bangla", "বাংলা"),
    ENGLISH("en-US", "English", "ইংরেজি"),
}

data class TtsVoiceOption(
    val name: String,
    val localeTag: String,
    val displayLabel: String,
    val isNetworkRequired: Boolean = false,
)

enum class ConnectionStatus {
    DISCONNECTED,
    TESTING,
    CONNECTED,
    ERROR,
}

enum class DkJarvisConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    OFFLINE,
}

data class DkJarvisServerUiState(
    val hasSavedKey: Boolean = false,
    val status: DkJarvisConnectionStatus = DkJarvisConnectionStatus.DISCONNECTED,
    val modelName: String = "Qwen 2.5 3B",
    val detailMessage: String? = null,
    val isAuthError: Boolean = false,
)

data class ProviderUiState(
    val provider: ApiProvider,
    val selectedModel: String,
    val baseUrl: String = "",
    val hasSavedKey: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val statusMessage: String? = null,
)

enum class MessageSender {
    USER,
    ASSISTANT,
}

data class ChatMessage(
    val id: String,
    val sender: MessageSender,
    val text: String,
    val modelLabel: String = "",
    val isError: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class DownloadableModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val downloadUrl: String,
    val sourceRepo: String,
    val approximateSizeBytes: Long,
    val sizeDisplay: String,
    val supportedLanguagesEn: String,
    val supportedLanguagesBn: String,
    val descriptionEn: String,
    val descriptionBn: String,
    val minRecommendedRamMb: Long,
)

object VerifiedModelCatalog {
    const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"

    val geminiModels: List<String> = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.8-flash",
    )

    fun resolveGeminiModel(model: String?): String {
        val cleaned = model.orEmpty().trim().removePrefix("models/").trim()
        if (cleaned.isEmpty()) return DEFAULT_GEMINI_MODEL
        val lower = cleaned.lowercase()
        return if (lower.startsWith("gemini-2.") || lower.startsWith("gemini-1.")) {
            DEFAULT_GEMINI_MODEL
        } else {
            cleaned
        }
    }

    val groqModels: List<String> = listOf(
        "llama-3.3-70b-versatile",
        "llama-3.1-8b-instant",
        "gemma2-9b-it",
        "mixtral-8x7b-32768",
    )

    val customModelPresets: List<String> = listOf(
        "gpt-4o-mini",
        "gpt-4o",
        "deepseek-chat",
    )

    /**
     * Verified GGUF model download sources hosted on Hugging Face compatible with llama.cpp.
     */
    val downloadableModels: List<DownloadableModelSpec> = listOf(
        DownloadableModelSpec(
            id = "smollm2-360m-instruct-q8_0",
            name = "SmolLM2 360M Instruct (Q8_0)",
            fileName = "smollm2-360m-instruct-q8_0.gguf",
            downloadUrl = "https://huggingface.co/HuggingFaceTB/SmolLM2-360M-Instruct-GGUF/resolve/main/smollm2-360m-instruct-q8_0.gguf",
            sourceRepo = "HuggingFaceTB/SmolLM2-360M-Instruct-GGUF",
            approximateSizeBytes = 386L * 1024L * 1024L,
            sizeDisplay = "~386 MB",
            supportedLanguagesEn = "English",
            supportedLanguagesBn = "ইংরেজি",
            descriptionEn = "Ultra-lightweight 360M parameter GGUF model for fast offline chat on phones with modest RAM.",
            descriptionBn = "কম RAM যুক্ত ফোনে দ্রুত অফলাইন চ্যাটের জন্য হালকা ৩৬০M প্যারামিটার GGUF মডেল।",
            minRecommendedRamMb = 900L,
        ),
        DownloadableModelSpec(
            id = "qwen2.5-0.5b-instruct-q4_k_m",
            name = "Qwen2.5 0.5B Instruct (Q4_K_M)",
            fileName = "Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            sourceRepo = "bartowski/Qwen2.5-0.5B-Instruct-GGUF",
            approximateSizeBytes = 400L * 1024L * 1024L,
            sizeDisplay = "~400 MB",
            supportedLanguagesEn = "English, Multilingual",
            supportedLanguagesBn = "ইংরেজি ও বহুভাষিক",
            descriptionEn = "Compact multilingual GGUF instruction model balancing speed, reasoning, and memory footprint.",
            descriptionBn = "দ্রুত গতি ও বহুভাষিক বোঝাপড়ার ভারসাম্যপূর্ণ কমপ্যাক্ট Qwen2.5 GGUF মডেল।",
            minRecommendedRamMb = 1024L,
        ),
        DownloadableModelSpec(
            id = "llama-3.2-1b-instruct-q4_k_m",
            name = "Llama 3.2 1B Instruct (Q4_K_M)",
            fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            sourceRepo = "bartowski/Llama-3.2-1B-Instruct-GGUF",
            approximateSizeBytes = 810L * 1024L * 1024L,
            sizeDisplay = "~810 MB",
            supportedLanguagesEn = "English, Multilingual",
            supportedLanguagesBn = "ইংরেজি ও বহুভাষিক",
            descriptionEn = "Meta Llama 3.2 1B quantized GGUF model offering stronger instruction following and richer replies.",
            descriptionBn = "উন্নত নির্দেশনা অনুসরণ এবং সমৃদ্ধ উত্তরের জন্য Meta Llama 3.2 1B GGUF মডেল।",
            minRecommendedRamMb = 1600L,
        ),
    )
}
