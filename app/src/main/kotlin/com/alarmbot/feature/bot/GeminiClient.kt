package com.alarmbot.feature.bot

import com.alarmbot.BuildConfig
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One chat turn; role is [AiBotConfig.ROLE_USER] or [AiBotConfig.ROLE_MODEL]. */
data class ChatTurn(val role: String, val text: String)

/**
 * Minimal Gemini REST client.
 *
 * The deprecated `generativeai` Android SDK cannot set `thinkingConfig`, and the
 * model's default thinking made each answer take ~6s. Calling the REST API
 * directly lets the bot use minimal thinking (~1.6s).
 */
object GeminiClient {
    private val gson = Gson()

    suspend fun generate(systemPrompt: String, history: List<ChatTurn>): String? =
        withContext(Dispatchers.IO) {
            check(BuildConfig.GEMINI_API_KEY.isNotBlank()) {
                "GEMINI_API_KEY가 없습니다. local.properties에 키를 설정하세요."
            }
            val body = mapOf(
                "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to systemPrompt))),
                "contents" to history.map { turn ->
                    mapOf("role" to turn.role, "parts" to listOf(mapOf("text" to turn.text)))
                },
                "generationConfig" to mapOf(
                    "thinkingConfig" to mapOf("thinkingLevel" to AiBotConfig.THINKING_LEVEL)
                )
            )
            val connection = (URL(ENDPOINT.format(AiBotConfig.MODEL_NAME)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
            }
            try {
                connection.outputStream.use { it.write(gson.toJson(body).toByteArray()) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IOException("HTTP $code: ${response.take(500)}")
                extractText(response)
            } finally {
                connection.disconnect()
            }
        }

    private fun extractText(response: String): String? {
        val parts = gson.fromJson(response, JsonObject::class.java)
            ?.getAsJsonArray("candidates")?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("content")
            ?.getAsJsonArray("parts")
            ?: return null
        return parts.mapNotNull { part ->
            part.asJsonObject.takeUnless { it.get("thought")?.asBoolean == true }
                ?.get("text")?.asString
        }.joinToString("").trim().ifEmpty { null }
    }

    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent"
    private const val TIMEOUT_MS = 30_000
}
