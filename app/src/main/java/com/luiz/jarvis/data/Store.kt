package com.luiz.jarvis.data

import android.content.Context
import com.luiz.jarvis.core.ChatMessage
import org.json.JSONArray
import org.json.JSONObject

data class McpServerConfig(val name: String, val url: String)

/**
 * Persistência local simples (SharedPreferences + org.json).
 * Sem Room/kapt nesta fase: mais leve pro A14 e menos risco de build.
 * A troca pra Room fica documentada como melhoria futura no README.
 */
class Store(context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_store", Context.MODE_PRIVATE)

    // ---------- histórico de conversa ----------
    fun loadHistory(): List<ChatMessage> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChatMessage(o.getBoolean("u"), o.getString("t"), o.optLong("ts"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveHistory(messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(200).forEach { m ->
            arr.put(JSONObject().put("u", m.fromUser).put("t", m.text).put("ts", m.timeMillis))
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun clearHistory() = prefs.edit().remove(KEY_HISTORY).apply()

    // ---------- memória persistente editável ----------
    fun loadMemory(): List<String> {
        val raw = prefs.getString(KEY_MEMORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveMemory(facts: List<String>) {
        prefs.edit().putString(KEY_MEMORY, JSONArray(facts).toString()).apply()
    }

    // ---------- configurações ----------
    var ttsEnabled: Boolean
        get() = prefs.getBoolean("tts_enabled", true)
        set(v) = prefs.edit().putBoolean("tts_enabled", v).apply()

    var ttsRate: Float
        get() = prefs.getFloat("tts_rate", 1.0f)
        set(v) = prefs.edit().putFloat("tts_rate", v).apply()

    var primaryProvider: String
        get() = prefs.getString("primary_provider", "gemini") ?: "gemini"
        set(v) = prefs.edit().putString("primary_provider", v).apply()

    fun providerModel(providerId: String, default: String): String =
        prefs.getString("model_$providerId", default) ?: default

    fun setProviderModel(providerId: String, model: String) =
        prefs.edit().putString("model_$providerId", model).apply()

    fun providerBaseUrl(providerId: String, default: String): String =
        prefs.getString("base_$providerId", default) ?: default

    fun setProviderBaseUrl(providerId: String, url: String) =
        prefs.edit().putString("base_$providerId", url).apply()

    // ---------- servidores MCP cadastrados ----------
    fun loadMcpServers(): List<McpServerConfig> {
        val raw = prefs.getString(KEY_MCP, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                McpServerConfig(o.getString("name"), o.getString("url"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveMcpServers(servers: List<McpServerConfig>) {
        val arr = JSONArray()
        servers.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url)) }
        prefs.edit().putString(KEY_MCP, arr.toString()).apply()
    }

    // ---------- estado da última tarefa (pra consultar depois) ----------
    var lastTaskState: String
        get() = prefs.getString("last_task", "") ?: ""
        set(v) = prefs.edit().putString("last_task", v).apply()

    companion object {
        private const val KEY_HISTORY = "history"
        private const val KEY_MEMORY = "memory"
        private const val KEY_MCP = "mcp_servers"
    }
}
