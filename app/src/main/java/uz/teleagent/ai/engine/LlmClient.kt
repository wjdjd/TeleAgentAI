package uz.teleagent.ai.engine

import org.json.JSONArray
import org.json.JSONObject
import uz.teleagent.ai.data.AgentStore
import uz.teleagent.ai.data.LlmProvider
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class LlmClient(private val store: AgentStore) {

    data class LlmResult(val ok: Boolean, val text: String, val error: String = "")

    fun complete(systemPrompt: String, userPrompt: String): LlmResult {
        val provider = store.llmProvider
        val apiKey = store.apiKey
        if (provider == LlmProvider.LOCAL_SMART || apiKey.isBlank()) {
            return LlmResult(false, "", "API kalit kiritilmagan")
        }

        return try {
            when (provider) {
                LlmProvider.GEMINI -> callGemini(systemPrompt, userPrompt, apiKey)
                LlmProvider.ANTHROPIC -> callAnthropic(systemPrompt, userPrompt, apiKey)
                LlmProvider.OPENAI, LlmProvider.OPENROUTER, LlmProvider.CUSTOM ->
                    callOpenAiCompatible(systemPrompt, userPrompt, apiKey, provider)
                LlmProvider.LOCAL_SMART -> LlmResult(false, "", "Local mode")
            }
        } catch (e: Exception) {
            LlmResult(false, "", e.message ?: "Tarmoq xatoligi")
        }
    }

    private fun callGemini(systemPrompt: String, userPrompt: String, apiKey: String): LlmResult {
        val model = store.modelName.ifBlank { LlmProvider.GEMINI.defaultModel }
        val base = store.baseUrl.ifBlank { LlmProvider.GEMINI.defaultBaseUrl }.trimEnd('/')
        val url = URL("$base/v1beta/models/$model:generateContent?key=$apiKey")

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            .put("generationConfig", JSONObject().put("temperature", 0.35).put("maxOutputTokens", 1024))

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12000
            readTimeout = 25000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        conn.disconnect()

        if (code !in 200..299) {
            return LlmResult(false, "", "Gemini HTTP $code: ${body.take(180)}")
        }
        val root = JSONObject(body)
        val text = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            .orEmpty()
        return if (text.isNotBlank()) LlmResult(true, text.trim())
        else LlmResult(false, "", "Bo'sh javob qaytdi")
    }

    private fun callOpenAiCompatible(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        provider: LlmProvider
    ): LlmResult {
        val base = store.baseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
        val model = store.modelName.ifBlank { provider.defaultModel }
        val url = URL("$base/chat/completions")

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.35)
            .put("max_tokens", 1024)

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12000
            readTimeout = 25000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer $apiKey")
            if (provider == LlmProvider.OPENROUTER) {
                setRequestProperty("HTTP-Referer", "https://teleagent.ai")
                setRequestProperty("X-Title", "TeleAgent AI Android")
            }
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        conn.disconnect()

        if (code !in 200..299) {
            return LlmResult(false, "", "${provider.displayName} HTTP $code: ${body.take(180)}")
        }
        val root = JSONObject(body)
        val text = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
        return if (text.isNotBlank()) LlmResult(true, text.trim())
        else LlmResult(false, "", "Bo'sh javob qaytdi")
    }

    private fun callAnthropic(systemPrompt: String, userPrompt: String, apiKey: String): LlmResult {
        val base = store.baseUrl.ifBlank { LlmProvider.ANTHROPIC.defaultBaseUrl }.trimEnd('/')
        val model = store.modelName.ifBlank { LlmProvider.ANTHROPIC.defaultModel }
        val url = URL("$base/messages")

        val payload = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", userPrompt))
            )

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12000
            readTimeout = 25000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        conn.disconnect()

        if (code !in 200..299) {
            return LlmResult(false, "", "Anthropic HTTP $code: ${body.take(180)}")
        }
        val root = JSONObject(body)
        val text = root.optJSONArray("content")
            ?.optJSONObject(0)
            ?.optString("text")
            .orEmpty()
        return if (text.isNotBlank()) LlmResult(true, text.trim())
        else LlmResult(false, "", "Bo'sh javob qaytdi")
    }
}
