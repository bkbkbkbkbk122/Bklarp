package com.baryal.invention.ai

import com.baryal.invention.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Any OpenAI-compatible AI: OpenRouter, OpenAI, Cloudflare Workers AI, Ollama / LM Studio, or your own server. */
object Ai {
    data class Provider(val name: String, val base: String, val model: String, val needsKey: Boolean, val hint: String)

    val providers = listOf(
        Provider("OpenRouter", "https://openrouter.ai/api/v1", "openrouter/auto", true, "Free models available. Key: openrouter.ai/keys"),
        Provider("Cloudflare", "https://api.cloudflare.com/client/v4/accounts/{account}/ai/v1", "@cf/meta/llama-3.1-8b-instruct", true, "Workers AI. Needs your Account ID and an API token with Workers AI access"),
        Provider("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", true, "Key: platform.openai.com/api-keys"),
        Provider("Ollama / LM Studio", "http://192.168.1.10:11434/v1", "llama3.2", false, "AI running on your PC. Use its Wi-Fi IP (LM Studio uses port 1234)"),
        Provider("Custom", "https://", "", false, "Any OpenAI-compatible server"),
    )

    data class Msg(val role: String, val content: String)

    /** The real base URL (fills in the Cloudflare account ID). */
    fun baseUrl(): String = Prefs.aiBase.value.trim().trimEnd('/').replace("{account}", Prefs.cfAccount.value.trim())

    /** Streams the reply, calling [onToken] for each new piece of text. */
    suspend fun chat(history: List<Msg>, onToken: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val url = URL(baseUrl() + "/chat/completions")
        val c = url.openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 15_000
        c.readTimeout = 120_000
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept", "text/event-stream")
        val key = Prefs.aiKey.value.trim()
        if (key.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $key")
        c.setRequestProperty("HTTP-Referer", "https://github.com/bkbkbkbkbk122/Bklarp")
        c.setRequestProperty("X-Title", "Heros")
        val messages = JSONArray()
        Prefs.aiSystem.value.takeIf { it.isNotBlank() }?.let { messages.put(JSONObject().put("role", "system").put("content", it)) }
        history.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content)) }
        val body = JSONObject().put("model", Prefs.aiModel.value.trim()).put("messages", messages).put("stream", true)
        c.outputStream.use { it.write(body.toString().toByteArray()) }

        val code = c.responseCode
        if (code !in 200..299) {
            val err = (c.errorStream ?: c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            c.disconnect()
            val msg = try { JSONObject(err).let { o -> o.optJSONObject("error")?.optString("message") ?: o.optJSONArray("errors")?.optJSONObject(0)?.optString("message") ?: err } } catch (_: Exception) { err }
            throw IllegalStateException("AI server answered $code: ${msg.take(300)}")
        }
        val full = StringBuilder()
        try {
            val isStream = c.contentType?.contains("event-stream") == true
            c.inputStream.bufferedReader().use { r ->
                if (!isStream) {
                    val o = JSONObject(r.readText())
                    val text = o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                    full.append(text); onToken(text)
                } else {
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = r.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val piece = try {
                            JSONObject(data).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")?.optString("content").orEmpty()
                        } catch (_: Exception) { "" }
                        if (piece.isNotEmpty() && piece != "null") { full.append(piece); onToken(piece) }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        full.toString()
    }
}
