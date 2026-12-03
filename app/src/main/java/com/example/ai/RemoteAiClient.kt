package com.example.ai

import com.example.data.AiMode
import com.example.data.ApiProvider
import com.example.data.ChatMessage
import com.example.data.MessageSender
import com.example.data.VerifiedModelCatalog
import com.example.localization.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

interface RemoteAiClient {
    suspend fun testConnection(
        provider: ApiProvider,
        apiKey: String,
        model: String,
        customBaseUrl: String,
    ): Result<String>

    suspend fun generateReply(
        mode: AiMode,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        history: List<ChatMessage>,
        prompt: String,
        preferredLanguage: AppLanguage,
    ): String

    fun resetGeminiConversation() {}
}

class OkHttpRemoteAiClient(
    private val geminiInteractionsUrl: String = DEFAULT_GEMINI_INTERACTIONS_URL,
    private val groqBaseUrl: String = DEFAULT_GROQ_BASE_URL,
) : RemoteAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val interactionLock = Any()

    @Volatile
    private var lastGeminiInteractionId: String? = null

    @Volatile
    private var lastGeminiModel: String? = null

    override fun resetGeminiConversation() {
        synchronized(interactionLock) {
            lastGeminiInteractionId = null
            lastGeminiModel = null
        }
    }

    override suspend fun testConnection(
        provider: ApiProvider,
        apiKey: String,
        model: String,
        customBaseUrl: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter and save an API key first."))
        }

        try {
            when (provider) {
                ApiProvider.GEMINI -> {
                    val safeModel = VerifiedModelCatalog.resolveGeminiModel(model)
                    val payload = linkedMapOf<String, Any?>(
                        "model" to safeModel,
                        "input" to "Reply with OK",
                        "store" to false,
                    )
                    val request = Request.Builder()
                        .url(geminiInteractionsUrl)
                        .addHeader("x-goog-api-key", trimmedKey)
                        .addHeader("Api-Revision", GEMINI_API_REVISION)
                        .post(JsonCodec.encode(payload).toRequestBody(jsonMediaType))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val bodyStr = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException(parseErrorMessage(response.code, bodyStr)),
                            )
                        }
                        val jsonMap = JsonCodec.parseObject(bodyStr)
                        checkInteractionStatusForError(jsonMap)
                        val replyText = extractInteractionsText(jsonMap)
                        if (replyText.isEmpty()) {
                            return@withContext Result.failure(
                                IllegalStateException("Gemini Interactions API returned an empty response."),
                            )
                        }
                        Result.success("Connected to Gemini ($safeModel)")
                    }
                }

                ApiProvider.GROQ -> {
                    val request = Request.Builder()
                        .url("$groqBaseUrl/models")
                        .addHeader("Authorization", "Bearer $trimmedKey")
                        .get()
                        .build()
                    client.newCall(request).execute().use { response ->
                        val bodyStr = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException(parseErrorMessage(response.code, bodyStr)),
                            )
                        }
                        Result.success("Connected to Groq ($model)")
                    }
                }

                ApiProvider.CUSTOM -> {
                    val normalizedBase = validateAndNormalizeBaseUrl(customBaseUrl)
                    val request = Request.Builder()
                        .url("$normalizedBase/models")
                        .addHeader("Authorization", "Bearer $trimmedKey")
                        .get()
                        .build()
                    client.newCall(request).execute().use { response ->
                        val bodyStr = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            return@withContext Result.success("Connected to Custom API ($model)")
                        }
                        // Some OpenAI-compatible gateways do not implement GET /models; verify via chat/completions
                        if (response.code == 404 || response.code == 405) {
                            val pingPayload = linkedMapOf<String, Any?>(
                                "model" to model.trim(),
                                "messages" to listOf(
                                    linkedMapOf(
                                        "role" to "user",
                                        "content" to "Reply with OK",
                                    ),
                                ),
                                "max_tokens" to 8,
                            )
                            val chatReq = Request.Builder()
                                .url("$normalizedBase/chat/completions")
                                .addHeader("Authorization", "Bearer $trimmedKey")
                                .post(JsonCodec.encode(pingPayload).toRequestBody(jsonMediaType))
                                .build()
                            client.newCall(chatReq).execute().use { chatRes ->
                                val chatStr = chatRes.body?.string().orEmpty()
                                if (!chatRes.isSuccessful) {
                                    return@withContext Result.failure(
                                        IllegalStateException(parseErrorMessage(chatRes.code, chatStr)),
                                    )
                                }
                                return@withContext Result.success("Connected to Custom API ($model)")
                            }
                        }
                        Result.failure(IllegalStateException(parseErrorMessage(response.code, bodyStr)))
                    }
                }

                ApiProvider.DK_JARVIS_SERVER -> {
                    Result.failure(IllegalArgumentException("DK JARVIS AI connects via the Termux server client."))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Connection test failed.", e))
        }
    }

    override suspend fun generateReply(
        mode: AiMode,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        history: List<ChatMessage>,
        prompt: String,
        preferredLanguage: AppLanguage,
    ): String = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        require(trimmedKey.isNotEmpty()) { "API key is missing. Configure it in Settings." }

        val systemInstruction = ResponsePolicy.buildSystemInstruction(
            preferredLanguage = preferredLanguage,
            prompt = prompt,
            history = history,
        )

        when (mode) {
            AiMode.GEMINI_API -> callGeminiInteractions(trimmedKey, model, systemInstruction, history, prompt)
            AiMode.GROQ_API -> callOpenAiCompatible(
                endpointUrl = "$groqBaseUrl/chat/completions",
                apiKey = trimmedKey,
                model = model,
                systemInstruction = systemInstruction,
                history = history,
                prompt = prompt,
            )
            AiMode.CUSTOM_API -> {
                val base = validateAndNormalizeBaseUrl(customBaseUrl)
                callOpenAiCompatible(
                    endpointUrl = "$base/chat/completions",
                    apiKey = trimmedKey,
                    model = model,
                    systemInstruction = systemInstruction,
                    history = history,
                    prompt = prompt,
                )
            }
            AiMode.LOCAL_AI -> error("LOCAL_AI mode should be routed through LocalLlmEngine.")
            AiMode.DK_JARVIS_AI -> error("DK_JARVIS_AI mode should be routed through DkJarvisServerClient.")
        }
    }

    private fun callGeminiInteractions(
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        prompt: String,
    ): String {
        val safeModel = VerifiedModelCatalog.resolveGeminiModel(model)
        val previousId = synchronized(interactionLock) {
            if (lastGeminiModel == safeModel) lastGeminiInteractionId else null
        }

        return try {
            executeGeminiInteractionRequest(
                apiKey = apiKey,
                model = safeModel,
                systemInstruction = systemInstruction,
                previousInteractionId = previousId,
                history = history,
                prompt = prompt,
            )
        } catch (e: PreviousInteractionExpiredException) {
            // Reset expired server-side interaction ID and replay with explicit turn history once.
            resetGeminiConversation()
            executeGeminiInteractionRequest(
                apiKey = apiKey,
                model = safeModel,
                systemInstruction = systemInstruction,
                previousInteractionId = null,
                history = history,
                prompt = prompt,
            )
        }
    }

    private fun executeGeminiInteractionRequest(
        apiKey: String,
        model: String,
        systemInstruction: String,
        previousInteractionId: String?,
        history: List<ChatMessage>,
        prompt: String,
    ): String {
        val inputValue: Any = if (!previousInteractionId.isNullOrBlank()) {
            prompt
        } else {
            val cleanHistory = history.filter { !it.isError }.takeLast(10)
            if (cleanHistory.isEmpty()) {
                prompt
            } else {
                buildList {
                    cleanHistory.forEach { msg ->
                        add(
                            linkedMapOf(
                                "type" to if (msg.sender == MessageSender.USER) "user_input" else "model_output",
                                "content" to listOf(
                                    linkedMapOf(
                                        "type" to "text",
                                        "text" to msg.text,
                                    ),
                                ),
                            ),
                        )
                    }
                    // Final entry must always represent the new user prompt.
                    add(
                        linkedMapOf(
                            "type" to "user_input",
                            "content" to listOf(
                                linkedMapOf(
                                    "type" to "text",
                                    "text" to prompt,
                                ),
                            ),
                        ),
                    )
                }
            }
        }

        val payload = linkedMapOf<String, Any?>(
            "model" to model,
            "system_instruction" to systemInstruction,
            "input" to inputValue,
            "store" to true,
        )
        if (!previousInteractionId.isNullOrBlank()) {
            payload["previous_interaction_id"] = previousInteractionId
        }

        val request = Request.Builder()
            .url(geminiInteractionsUrl)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Api-Revision", GEMINI_API_REVISION)
            .post(JsonCodec.encode(payload).toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (!previousInteractionId.isNullOrBlank() && (response.code == 400 || response.code == 404)) {
                    throw PreviousInteractionExpiredException(parseErrorMessage(response.code, bodyStr))
                }
                throw IllegalStateException(parseErrorMessage(response.code, bodyStr))
            }

            val jsonMap = JsonCodec.parseObject(bodyStr)
            checkInteractionStatusForError(jsonMap)

            val interactionId = jsonMap["id"] as? String
            if (!interactionId.isNullOrBlank()) {
                synchronized(interactionLock) {
                    lastGeminiInteractionId = interactionId
                    lastGeminiModel = model
                }
            }

            val text = extractInteractionsText(jsonMap)
            if (text.isEmpty()) {
                throw IllegalStateException("Gemini Interactions API returned blank text.")
            }
            return text
        }
    }

    private fun checkInteractionStatusForError(jsonMap: Map<String, Any?>) {
        val status = (jsonMap["status"] as? String)?.lowercase()
        if (status == "failed" || status == "cancelled" || status == "error") {
            val errObj = jsonMap["error"] as? Map<*, *>
            val errMsg = (errObj?.get("message") as? String)?.takeIf { it.isNotBlank() }
                ?: (jsonMap["message"] as? String)?.takeIf { it.isNotBlank() }
                ?: "Gemini interaction failed with status '$status'."
            throw IllegalStateException(errMsg)
        }
    }

    private fun callOpenAiCompatible(
        endpointUrl: String,
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        prompt: String,
    ): String {
        val messages = buildList {
            add(linkedMapOf("role" to "system", "content" to systemInstruction))
            history.filter { !it.isError }.takeLast(10).forEach { msg ->
                add(
                    linkedMapOf(
                        "role" to if (msg.sender == MessageSender.USER) "user" else "assistant",
                        "content" to msg.text,
                    ),
                )
            }
            add(linkedMapOf("role" to "user", "content" to prompt))
        }

        val payload = linkedMapOf<String, Any?>(
            "model" to model.trim(),
            "messages" to messages,
        )

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(JsonCodec.encode(payload).toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(parseErrorMessage(response.code, bodyStr))
            }
            val json = JsonCodec.parseObject(bodyStr)
            val choices = json["choices"] as? List<*>
                ?: throw IllegalStateException("API returned no choices.")
            if (choices.isEmpty()) {
                throw IllegalStateException("API returned an empty choices array.")
            }
            val firstChoice = choices.firstOrNull() as? Map<*, *>
            val message = firstChoice?.get("message") as? Map<*, *>
            val text = (message?.get("content") as? String)?.trim().orEmpty()
            if (text.isEmpty()) {
                throw IllegalStateException("API returned empty message content.")
            }
            return text
        }
    }

    private class PreviousInteractionExpiredException(message: String) : RuntimeException(message)

    companion object {
        const val DEFAULT_GEMINI_INTERACTIONS_URL =
            "https://generativelanguage.googleapis.com/v1beta/interactions"
        const val DEFAULT_GROQ_BASE_URL = "https://api.groq.com/openai/v1"
        const val GEMINI_API_REVISION = "2026-05-20"

        fun validateAndNormalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            val uri = try {
                URI(trimmed)
            } catch (_: Exception) {
                throw IllegalArgumentException("Invalid Custom API base URL.")
            }
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") {
                throw IllegalArgumentException("Custom API URL must start with https:// or http://")
            }
            if (uri.host.isNullOrBlank()) {
                throw IllegalArgumentException("Custom API URL must include a valid host.")
            }
            return trimmed
        }

        fun extractInteractionsText(jsonMap: Map<String, Any?>): String {
            // 1. Primary Interactions API schema (`steps` timeline with `model_output`)
            val steps = jsonMap["steps"] as? List<*>
            if (!steps.isNullOrEmpty()) {
                val collected = StringBuilder()
                for (stepObj in steps) {
                    val step = stepObj as? Map<*, *> ?: continue
                    val stepType = (step["type"] as? String)?.lowercase()
                    if (stepType == "user_input" || stepType == "thought") continue
                    if (stepType == null || stepType == "model_output") {
                        appendContentBlocks(step["content"], collected)
                        val directText = step["text"] as? String
                        if (!directText.isNullOrEmpty() && collected.isEmpty()) {
                            collected.append(directText)
                        }
                    }
                }
                val result = collected.toString().trim()
                if (result.isNotEmpty()) return result
            }

            // 2. Compatibility fallback (`outputs` array)
            val outputs = jsonMap["outputs"] as? List<*>
            if (!outputs.isNullOrEmpty()) {
                val collected = StringBuilder()
                for (outObj in outputs) {
                    val out = outObj as? Map<*, *> ?: continue
                    val directText = out["text"] as? String
                    if (!directText.isNullOrEmpty()) {
                        collected.append(directText)
                    } else {
                        appendContentBlocks(out["content"], collected)
                    }
                }
                val result = collected.toString().trim()
                if (result.isNotEmpty()) return result
            }

            // 3. Fallback for legacy `candidates` envelope if proxied
            val candidates = jsonMap["candidates"] as? List<*>
            if (!candidates.isNullOrEmpty()) {
                val first = candidates.firstOrNull() as? Map<*, *>
                val content = first?.get("content") as? Map<*, *>
                val parts = content?.get("parts") as? List<*>
                if (!parts.isNullOrEmpty()) {
                    val collected = StringBuilder()
                    for (partObj in parts) {
                        val part = partObj as? Map<*, *> ?: continue
                        val t = part["text"] as? String
                        if (!t.isNullOrEmpty()) collected.append(t)
                    }
                    val result = collected.toString().trim()
                    if (result.isNotEmpty()) return result
                }
            }

            return ""
        }

        private fun appendContentBlocks(contentField: Any?, out: StringBuilder) {
            when (contentField) {
                is String -> out.append(contentField)
                is List<*> -> {
                    for (blockObj in contentField) {
                        val block = blockObj as? Map<*, *> ?: continue
                        val blockType = (block["type"] as? String)?.lowercase()
                        if (blockType == null || blockType == "text") {
                            val text = block["text"] as? String
                            if (!text.isNullOrEmpty()) {
                                out.append(text)
                            }
                        }
                    }
                }
            }
        }

        fun parseErrorMessage(httpCode: Int, body: String): String {
            if (body.isNotBlank()) {
                try {
                    val json = JsonCodec.parseObject(body)
                    val err = json["error"] as? Map<*, *>
                    val msg = (err?.get("message") as? String)?.takeIf { it.isNotBlank() }
                        ?: (json["message"] as? String)?.takeIf { it.isNotBlank() }
                    if (!msg.isNullOrBlank()) {
                        return "HTTP $httpCode: $msg"
                    }
                } catch (_: Exception) {
                }
            }
            return when (httpCode) {
                401, 403 -> "Authentication failed (HTTP $httpCode). Check your API key."
                404 -> "Endpoint or model not found (HTTP 404)."
                429 -> "Rate limit or quota exceeded (HTTP 429)."
                else -> "Request failed with HTTP $httpCode."
            }
        }
    }
}
