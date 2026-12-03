package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

sealed interface DkJarvisHealthResult {
    data class Connected(val modelName: String, val detail: String) : DkJarvisHealthResult
    data class Offline(val reason: String, val isAuthFailure: Boolean = false) : DkJarvisHealthResult
}

data class DkJarvisChatResult(
    val reply: String,
    val modelName: String,
)

class DkJarvisServerException(
    message: String,
    val isServerUnreachable: Boolean = false,
) : IllegalStateException(message)

interface DkJarvisServerClient {
    suspend fun checkHealth(apiKey: String): DkJarvisHealthResult
    suspend fun sendChat(apiKey: String, message: String): DkJarvisChatResult
}

/**
 * Communicates strictly with the Termux Flask API on port 8095
 * (`http://127.0.0.1:8095/health` and `http://127.0.0.1:8095/chat`).
 * Never connects directly to the internal llama.cpp server on port 8096.
 */
class OkHttpDkJarvisServerClient(
    private val healthUrl: String = DEFAULT_HEALTH_URL,
    private val chatUrl: String = DEFAULT_CHAT_URL,
) : DkJarvisServerClient {

    private val healthClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    // Qwen 2.5 3B running on phone CPU in Termux may take longer for detailed replies.
    private val chatClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(200, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun checkHealth(apiKey: String): DkJarvisHealthResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext DkJarvisHealthResult.Offline(
                reason = "API key is required.",
                isAuthFailure = true,
            )
        }

        val request = Request.Builder()
            .url(healthUrl)
            .addHeader("Authorization", "Bearer $trimmedKey")
            .get()
            .build()

        try {
            healthClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val isAuth = response.code == 401 || response.code == 403
                    return@withContext DkJarvisHealthResult.Offline(
                        reason = extractFriendlyError(response.code, bodyStr),
                        isAuthFailure = isAuth,
                    )
                }

                val parsed = runCatching { JsonCodec.parseObject(bodyStr) }.getOrNull()
                val status = (parsed?.get("status") as? String)?.lowercase()
                if (status == "error" || status == "fail" || status == "failed") {
                    return@withContext DkJarvisHealthResult.Offline(
                        reason = extractJsonMessage(parsed) ?: "Server reported an error status.",
                    )
                }

                val model = (parsed?.get("model") as? String)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_MODEL_NAME
                val message = (parsed?.get("message") as? String)?.takeIf { it.isNotBlank() }
                    ?: "$model ready on 127.0.0.1:8095"
                DkJarvisHealthResult.Connected(modelName = model, detail = message)
            }
        } catch (e: ConnectException) {
            DkJarvisHealthResult.Offline(
                reason = "Unable to reach DK JARVIS AI server at 127.0.0.1:8095. Make sure the Termux Flask server is running.",
            )
        } catch (e: SocketTimeoutException) {
            DkJarvisHealthResult.Offline(
                reason = "Connection to DK JARVIS AI server timed out.",
            )
        } catch (e: IOException) {
            DkJarvisHealthResult.Offline(
                reason = e.localizedMessage ?: "Network error contacting DK JARVIS AI server.",
            )
        } catch (e: Exception) {
            DkJarvisHealthResult.Offline(
                reason = e.localizedMessage ?: "Failed to check DK JARVIS AI server health.",
            )
        }
    }

    override suspend fun sendChat(apiKey: String, message: String): DkJarvisChatResult =
        withContext(Dispatchers.IO) {
            val trimmedKey = apiKey.trim()
            if (trimmedKey.isEmpty()) {
                throw DkJarvisServerException(
                    message = "DK JARVIS AI API key is not saved. Open the DK JARVIS AI connection screen to connect.",
                )
            }

            val payload = JsonCodec.encode(linkedMapOf("message" to message))
            val request = Request.Builder()
                .url(chatUrl)
                .addHeader("Authorization", "Bearer $trimmedKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            try {
                chatClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw DkJarvisServerException(
                            message = extractFriendlyError(response.code, bodyStr),
                            isServerUnreachable = response.code in 502..504,
                        )
                    }

                    val json = try {
                        JsonCodec.parseObject(bodyStr)
                    } catch (_: Exception) {
                        throw DkJarvisServerException(
                            message = "DK JARVIS AI server returned an unreadable response.",
                        )
                    }

                    val status = (json["status"] as? String)?.lowercase()
                    if (status == "error" || status == "fail" || status == "failed") {
                        val serverErr = extractJsonMessage(json)
                            ?: "DK JARVIS AI server failed to process your message."
                        throw DkJarvisServerException(message = serverErr)
                    }

                    val reply = (json["reply"] as? String)?.trim().orEmpty()
                    if (reply.isEmpty()) {
                        throw DkJarvisServerException(
                            message = "DK JARVIS AI server returned an empty reply.",
                        )
                    }

                    val modelName = (json["model"] as? String)?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_MODEL_NAME
                    DkJarvisChatResult(reply = reply, modelName = modelName)
                }
            } catch (e: DkJarvisServerException) {
                throw e
            } catch (e: ConnectException) {
                throw DkJarvisServerException(
                    message = "DK JARVIS AI Offline: Cannot connect to 127.0.0.1:8095. Check your Termux server and tap Retry.",
                    isServerUnreachable = true,
                )
            } catch (e: SocketTimeoutException) {
                throw DkJarvisServerException(
                    message = "DK JARVIS AI server timed out while generating a response.",
                    isServerUnreachable = true,
                )
            } catch (e: IOException) {
                throw DkJarvisServerException(
                    message = "DK JARVIS AI network error: ${e.localizedMessage ?: "Connection failed"}",
                    isServerUnreachable = true,
                )
            }
        }

    private fun extractJsonMessage(json: Map<String, Any?>?): String? {
        if (json == null) return null
        val errField = json["error"]
        val nestedMsg = (errField as? Map<*, *>)?.get("message") as? String
        return nestedMsg?.takeIf { it.isNotBlank() }
            ?: (errField as? String)?.takeIf { it.isNotBlank() }
            ?: (json["message"] as? String)?.takeIf { it.isNotBlank() }
    }

    private fun extractFriendlyError(httpCode: Int, body: String): String {
        if (body.isNotBlank()) {
            val json = runCatching { JsonCodec.parseObject(body) }.getOrNull()
            val msg = extractJsonMessage(json)
            if (!msg.isNullOrBlank()) {
                return "HTTP $httpCode: $msg"
            }
        }
        return when (httpCode) {
            401, 403 -> "Authentication failed (HTTP $httpCode). Check your DK JARVIS AI API key."
            404 -> "DK JARVIS AI endpoint not found on 127.0.0.1:8095 (HTTP 404)."
            502, 503, 504 -> "Termux model backend unavailable (HTTP $httpCode)."
            else -> "DK JARVIS AI request failed (HTTP $httpCode)."
        }
    }

    companion object {
        const val DEFAULT_HEALTH_URL = "http://127.0.0.1:8095/health"
        const val DEFAULT_CHAT_URL = "http://127.0.0.1:8095/chat"
        const val DEFAULT_MODEL_NAME = "Qwen 2.5 3B"
    }
}
