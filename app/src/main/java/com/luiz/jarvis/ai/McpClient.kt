package com.luiz.jarvis.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class McpTool(val name: String, val description: String, val inputSchema: String)

/**
 * Cliente MCP remoto básico (Streamable HTTP, JSON-RPC 2.0):
 * initialize -> notifications/initialized -> tools/list -> tools/call.
 * Aceita resposta JSON pura ou SSE (linhas "data:"). Se o servidor exigir
 * autenticação/sessão mais complexa, o erro real é mostrado — sem fingir.
 * Chamar fora da thread principal.
 */
class McpClient(private val serverUrl: String) {

    private val ids = AtomicInteger(1)
    private var sessionId: String? = null
    private var initialized = false

    private fun rpc(method: String, params: JSONObject?, isNotification: Boolean = false): JSONObject {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", method)
        if (!isNotification) payload.put("id", ids.getAndIncrement())
        if (params != null) payload.put("params", params)

        val headers = mutableMapOf(
            "Accept" to "application/json, text/event-stream",
            "MCP-Protocol-Version" to "2024-11-05"
        )
        sessionId?.let { headers["Mcp-Session-Id"] = it }

        val r = Http.request("POST", serverUrl, headers, payload.toString(), timeoutMs = 60_000)

        // captura sessão devolvida pelo servidor (header case-insensitive)
        r.headers.entries.firstOrNull { it.key.equals("Mcp-Session-Id", ignoreCase = true) }
            ?.value?.firstOrNull()?.let { sessionId = it }

        if (isNotification) {
            if (r.code in 200..299) return JSONObject()
            throw McpException(Http.errorMessage(r))
        }
        if (r.code !in 200..299) throw McpException(Http.errorMessage(r))

        val json = extractJson(r.body)
            ?: throw McpException("Resposta do servidor MCP não é JSON-RPC: ${r.body.take(200)}")
        json.optJSONObject("error")?.let { err ->
            throw McpException("Erro MCP ${err.optInt("code")}: ${err.optString("message")}")
        }
        return json.optJSONObject("result") ?: JSONObject()
    }

    /** Extrai o objeto JSON de uma resposta JSON pura ou de eventos SSE. */
    private fun extractJson(body: String): JSONObject? {
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) return try { JSONObject(trimmed) } catch (e: Exception) { null }
        // SSE: pega a última linha data: que seja JSON com result/error
        var found: JSONObject? = null
        trimmed.lineSequence().forEach { line ->
            val l = line.trim()
            if (l.startsWith("data:")) {
                val data = l.removePrefix("data:").trim()
                try {
                    val obj = JSONObject(data)
                    if (obj.has("result") || obj.has("error")) found = obj
                } catch (e: Exception) { /* linha não-JSON, ignora */ }
            }
        }
        return found
    }

    fun initialize(): String {
        val params = JSONObject()
            .put("protocolVersion", "2024-11-05")
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "Jarvis Android").put("version", "0.3.0"))
        val result = rpc("initialize", params)
        try {
            rpc("notifications/initialized", null, isNotification = true)
        } catch (e: Exception) {
            // Alguns servidores não exigem a notificação; segue mesmo assim.
        }
        initialized = true
        val server = result.optJSONObject("serverInfo")
        return if (server != null) {
            "Conectado: ${server.optString("name")} ${server.optString("version")}".trim()
        } else "Conectado (servidor não informou nome)."
    }

    fun listTools(): List<McpTool> {
        if (!initialized) initialize()
        val result = rpc("tools/list", JSONObject())
        val tools: JSONArray = result.optJSONArray("tools") ?: JSONArray()
        return (0 until tools.length()).map { i ->
            val t = tools.getJSONObject(i)
            McpTool(
                name = t.optString("name"),
                description = t.optString("description"),
                inputSchema = t.optJSONObject("inputSchema")?.toString(2) ?: "{}"
            )
        }
    }

    /** Executa uma ferramenta com argumentos JSON digitados pelo usuário. */
    fun callTool(name: String, argumentsJson: String): String {
        if (!initialized) initialize()
        val args = if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
        val params = JSONObject().put("name", name).put("arguments", args)
        val result = rpc("tools/call", params)
        val content = result.optJSONArray("content")
        val sb = StringBuilder()
        if (content != null) {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                when (item.optString("type")) {
                    "text" -> sb.appendLine(item.optString("text"))
                    else -> sb.appendLine("[${item.optString("type")}] ${item.toString().take(300)}")
                }
            }
        }
        if (result.optBoolean("isError")) sb.insert(0, "(a ferramenta retornou erro)\n")
        return sb.toString().trim().ifEmpty { result.toString(2) }
    }
}

class McpException(message: String) : Exception(message)
