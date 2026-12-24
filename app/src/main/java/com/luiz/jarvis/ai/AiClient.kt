package com.luiz.jarvis.ai

import com.luiz.jarvis.core.ChatMessage
import com.luiz.jarvis.core.Mode
import com.luiz.jarvis.data.SecureKeys
import com.luiz.jarvis.data.Store
import org.json.JSONArray
import org.json.JSONObject

sealed class AiResult {
    data class Ok(val text: String) : AiResult()
    data class Error(val message: String) : AiResult()
}

/**
 * Cliente multimodelo: Gemini, OpenAI, Claude, OpenRouter, endpoint
 * compatível com OpenAI e o Jarvis Cloud (sala de trabalho na nuvem).
 * Chamadas reais via HTTPS; erro volta como erro, nunca resposta inventada.
 * Deve ser chamado fora da thread principal (Dispatchers.IO).
 */
class AiClient(private val store: Store, private val keys: SecureKeys) {

    fun hasKey(provider: Provider): Boolean = keys.has("key_${provider.id}")

    fun connectedProviders(): List<Provider> = Provider.entries.filter { hasKey(it) }

    fun primary(): Provider = Provider.byId(store.primaryProvider)

    fun modelOf(provider: Provider): String = store.providerModel(provider.id, provider.defaultModel)

    fun baseUrlOf(provider: Provider): String =
        store.providerBaseUrl(provider.id, provider.defaultBaseUrl).trimEnd('/')

    private fun keyOf(provider: Provider): String? = keys.get("key_${provider.id}")

    /** Teste de conexão real e mínimo por provedor. */
    fun testConnection(provider: Provider): AiResult {
        val key = keyOf(provider)
            ?: return AiResult.Error("Nenhuma chave/token salvo para ${provider.displayName}.")
        return try {
            when (provider) {
                Provider.JARVIS_CLOUD -> {
                    val base = baseUrlOf(provider)
                    if (base.isBlank()) return AiResult.Error("Informe a URL do servidor Jarvis Cloud.")
                    val r = Http.request("GET", "$base/health",
                        mapOf("Authorization" to "Bearer $key"), timeoutMs = 20_000)
                    if (r.code in 200..299) AiResult.Ok("Jarvis Cloud respondeu: ${r.body.take(200)}")
                    else AiResult.Error(Http.errorMessage(r))
                }
                Provider.GEMINI -> {
                    val r = Http.request("GET",
                        "${baseUrlOf(provider)}/v1beta/models/${modelOf(provider)}",
                        mapOf("x-goog-api-key" to key), timeoutMs = 20_000)
                    if (r.code in 200..299) AiResult.Ok("Modelo ${modelOf(provider)} acessível.")
                    else AiResult.Error(Http.errorMessage(r))
                }
                Provider.CLAUDE -> {
                    val body = JSONObject()
                        .put("model", modelOf(provider))
                        .put("max_tokens", 1)
                        .put("messages", JSONArray().put(
                            JSONObject().put("role", "user").put("content", "oi")))
                        .toString()
                    val r = Http.request("POST", "${baseUrlOf(provider)}/v1/messages",
                        mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
                        body, timeoutMs = 30_000)
                    if (r.code in 200..299) AiResult.Ok("Claude respondeu (modelo ${modelOf(provider)}).")
                    else AiResult.Error(Http.errorMessage(r))
                }
                else -> { // OpenAI / OpenRouter / custom: lista de modelos
                    val base = baseUrlOf(provider)
                    if (base.isBlank()) return AiResult.Error("Informe a URL base da API.")
                    val r = Http.request("GET", "$base/models",
                        mapOf("Authorization" to "Bearer $key"), timeoutMs = 20_000)
                    if (r.code in 200..299) AiResult.Ok("Conexão ok com ${provider.displayName}.")
                    else AiResult.Error(Http.errorMessage(r))
                }
            }
        } catch (e: Exception) {
            AiResult.Error("Falha de conexão: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Chat real. [history] são as últimas mensagens (sem a atual),
     * [systemPrompt] já inclui memória e instruções do modo.
     */
    fun chat(
        provider: Provider,
        systemPrompt: String,
        history: List<ChatMessage>,
        userText: String,
        mode: Mode
    ): AiResult {
        val key = keyOf(provider)
            ?: return AiResult.Error("IA não conectada: falta a chave de ${provider.displayName}.")
        return try {
            when (provider) {
                Provider.JARVIS_CLOUD -> chatCloud(provider, key, history, userText, mode)
                Provider.GEMINI -> chatGemini(provider, key, systemPrompt, history, userText)
                Provider.CLAUDE -> chatClaude(provider, key, systemPrompt, history, userText)
                else -> chatOpenAiLike(provider, key, systemPrompt, history, userText)
            }
        } catch (e: Exception) {
            AiResult.Error("Falha de conexão: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun chatCloud(
        provider: Provider, token: String,
        history: List<ChatMessage>, userText: String, mode: Mode
    ): AiResult {
        val base = baseUrlOf(provider)
        if (base.isBlank()) return AiResult.Error("Informe a URL do servidor Jarvis Cloud na Central.")
        val hist = JSONArray()
        history.takeLast(20).forEach { m ->
            hist.put(JSONObject()
                .put("role", if (m.fromUser) "user" else "assistant")
                .put("content", m.text))
        }
        val body = JSONObject()
            .put("message", userText)
            .put("mode", mode.name.lowercase())
            .put("history", hist)
            .toString()
        val r = Http.request("POST", "$base/chat",
            mapOf("Authorization" to "Bearer $token"), body, timeoutMs = 180_000)
        if (r.code !in 200..299) return AiResult.Error(Http.errorMessage(r))
        val reply = JSONObject(r.body).optString("reply")
        return if (reply.isNotBlank()) AiResult.Ok(reply)
        else AiResult.Error("Jarvis Cloud respondeu sem campo 'reply': ${r.body.take(200)}")
    }

    private fun chatGemini(
        provider: Provider, key: String,
        systemPrompt: String, history: List<ChatMessage>, userText: String
    ): AiResult {
        val contents = JSONArray()
        history.takeLast(20).forEach { m ->
            contents.put(JSONObject()
                .put("role", if (m.fromUser) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.text))))
        }
        contents.put(JSONObject().put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", userText))))
        val body = JSONObject()
            .put("systemInstruction", JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .toString()
        val url = "${baseUrlOf(provider)}/v1beta/models/${modelOf(provider)}:generateContent"
        val r = Http.request("POST", url, mapOf("x-goog-api-key" to key), body, timeoutMs = 120_000)
        if (r.code !in 200..299) return AiResult.Error(Http.errorMessage(r))
        val parts = JSONObject(r.body)
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        val text = StringBuilder()
        if (parts != null) for (i in 0 until parts.length()) {
            text.append(parts.optJSONObject(i)?.optString("text") ?: "")
        }
        return if (text.isNotBlank()) AiResult.Ok(text.toString().trim())
        else AiResult.Error("Gemini respondeu vazio: ${r.body.take(200)}")
    }

    private fun chatClaude(
        provider: Provider, key: String,
        systemPrompt: String, history: List<ChatMessage>, userText: String
    ): AiResult {
        val messages = JSONArray()
        history.takeLast(20).forEach { m ->
            messages.put(JSONObject()
                .put("role", if (m.fromUser) "user" else "assistant")
                .put("content", m.text))
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject()
            .put("model", modelOf(provider))
            .put("max_tokens", 2048)
            .put("system", systemPrompt)
            .put("messages", messages)
            .toString()
        val r = Http.request("POST", "${baseUrlOf(provider)}/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body, timeoutMs = 120_000)
        if (r.code !in 200..299) return AiResult.Error(Http.errorMessage(r))
        val content = JSONObject(r.body).optJSONArray("content")
        val text = StringBuilder()
        if (content != null) for (i in 0 until content.length()) {
            val block = content.optJSONObject(i)
            if (block?.optString("type") == "text") text.append(block.optString("text"))
        }
        return if (text.isNotBlank()) AiResult.Ok(text.toString().trim())
        else AiResult.Error("Claude respondeu vazio: ${r.body.take(200)}")
    }

    private fun chatOpenAiLike(
        provider: Provider, key: String,
        systemPrompt: String, history: List<ChatMessage>, userText: String
    ): AiResult {
        val base = baseUrlOf(provider)
        if (base.isBlank()) return AiResult.Error("Informe a URL base da API na Central.")
        val model = modelOf(provider)
        if (model.isBlank()) return AiResult.Error("Informe o nome do modelo na Central.")
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.takeLast(20).forEach { m ->
            messages.put(JSONObject()
                .put("role", if (m.fromUser) "user" else "assistant")
                .put("content", m.text))
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject().put("model", model).put("messages", messages).toString()
        val r = Http.request("POST", "$base/chat/completions",
            mapOf("Authorization" to "Bearer $key"), body, timeoutMs = 120_000)
        if (r.code !in 200..299) return AiResult.Error(Http.errorMessage(r))
        val text = JSONObject(r.body)
            .optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content") ?: ""
        return if (text.isNotBlank()) AiResult.Ok(text.trim())
        else AiResult.Error("${provider.displayName} respondeu vazio: ${r.body.take(200)}")
    }
}
