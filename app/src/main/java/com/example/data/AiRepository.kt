package com.example.data

import com.example.ai.DkJarvisServerClient
import com.example.ai.LocalLlmEngine
import com.example.ai.OkHttpDkJarvisServerClient
import com.example.ai.RemoteAiClient
import com.example.ai.ResponsePolicy
import com.example.data.local.LocalModelRepository
import com.example.security.ApiKeyStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface AiStreamChunk {
    data class Delta(val accumulatedText: String, val modelLabel: String) : AiStreamChunk
    data class Complete(val finalText: String, val modelLabel: String) : AiStreamChunk
}

interface AiRepository {
    fun streamReply(
        prompt: String,
        history: List<ChatMessage>,
        settings: UserSettings,
    ): Flow<AiStreamChunk>
}

class AiInferenceRouter(
    private val localModelRepository: LocalModelRepository,
    private val localLlmEngine: LocalLlmEngine,
    private val apiKeyStorage: ApiKeyStorage,
    private val remoteAiClient: RemoteAiClient,
    private val dkJarvisServerClient: DkJarvisServerClient = OkHttpDkJarvisServerClient(),
) : AiRepository {

    override fun streamReply(
        prompt: String,
        history: List<ChatMessage>,
        settings: UserSettings,
    ): Flow<AiStreamChunk> = flow {
        when (settings.aiMode) {
            AiMode.DK_JARVIS_AI -> {
                val apiKey = apiKeyStorage.getApiKey(ApiProvider.DK_JARVIS_SERVER)
                    ?: throw IllegalStateException(
                        "DK JARVIS AI is not connected. Open DK JARVIS AI settings and paste your Termux server API key.",
                    )
                val result = dkJarvisServerClient.sendChat(
                    apiKey = apiKey,
                    message = prompt,
                )
                val modelLabel = "DK JARVIS AI • ${result.modelName}"
                val finalText = ResponsePolicy.applyIfPubgTopic(result.reply, prompt, history)
                emit(AiStreamChunk.Complete(finalText, modelLabel))
            }

            AiMode.LOCAL_AI -> {
                val activeModel = localModelRepository.getActiveModel()
                    ?: throw IllegalStateException(
                        "No active local GGUF model selected. Open Settings -> Local AI Models to download, import, and activate a model.",
                    )
                val modelLabel = "Local • ${activeModel.name}"
                val builder = StringBuilder()
                localLlmEngine.generateStreamingReply(
                    model = activeModel,
                    prompt = prompt,
                    history = history,
                    preferredLanguage = settings.appLanguage,
                ).collect { delta ->
                    builder.append(delta)
                    val formattedDelta = ResponsePolicy.formatStreamingAccumulated(
                        accumulatedRaw = builder.toString(),
                        prompt = prompt,
                        history = history,
                    )
                    if (formattedDelta != null) {
                        emit(AiStreamChunk.Delta(formattedDelta, modelLabel))
                    }
                }
                val rawFinal = builder.toString().trim()
                if (rawFinal.isEmpty()) {
                    throw IllegalStateException("Local model returned an empty response.")
                }
                val finalText = ResponsePolicy.applyIfPubgTopic(rawFinal, prompt, history)
                emit(AiStreamChunk.Complete(finalText, modelLabel))
            }

            AiMode.GEMINI_API -> {
                val apiKey = apiKeyStorage.getApiKey(ApiProvider.GEMINI)
                    ?: throw IllegalStateException("Gemini API key is not configured. Add it in Settings -> API Providers.")
                val resolvedModel = VerifiedModelCatalog.resolveGeminiModel(settings.geminiModel)
                val modelLabel = "Gemini • $resolvedModel"
                val rawReply = remoteAiClient.generateReply(
                    mode = AiMode.GEMINI_API,
                    apiKey = apiKey,
                    model = resolvedModel,
                    customBaseUrl = "",
                    history = history,
                    prompt = prompt,
                    preferredLanguage = settings.appLanguage,
                )
                val finalText = ResponsePolicy.applyIfPubgTopic(rawReply, prompt, history)
                emit(AiStreamChunk.Complete(finalText, modelLabel))
            }

            AiMode.GROQ_API -> {
                val apiKey = apiKeyStorage.getApiKey(ApiProvider.GROQ)
                    ?: throw IllegalStateException("Groq API key is not configured. Add it in Settings -> API Providers.")
                val modelLabel = "Groq • ${settings.groqModel}"
                val rawReply = remoteAiClient.generateReply(
                    mode = AiMode.GROQ_API,
                    apiKey = apiKey,
                    model = settings.groqModel,
                    customBaseUrl = "",
                    history = history,
                    prompt = prompt,
                    preferredLanguage = settings.appLanguage,
                )
                val finalText = ResponsePolicy.applyIfPubgTopic(rawReply, prompt, history)
                emit(AiStreamChunk.Complete(finalText, modelLabel))
            }

            AiMode.CUSTOM_API -> {
                val apiKey = apiKeyStorage.getApiKey(ApiProvider.CUSTOM)
                    ?: throw IllegalStateException("Custom API key is not configured. Add it in Settings -> API Providers.")
                val modelLabel = "Custom • ${settings.customModel}"
                val rawReply = remoteAiClient.generateReply(
                    mode = AiMode.CUSTOM_API,
                    apiKey = apiKey,
                    model = settings.customModel,
                    customBaseUrl = settings.customBaseUrl,
                    history = history,
                    prompt = prompt,
                    preferredLanguage = settings.appLanguage,
                )
                val finalText = ResponsePolicy.applyIfPubgTopic(rawReply, prompt, history)
                emit(AiStreamChunk.Complete(finalText, modelLabel))
            }
        }
    }
}
