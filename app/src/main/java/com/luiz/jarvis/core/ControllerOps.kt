package com.luiz.jarvis.core

import androidx.lifecycle.viewModelScope
import com.luiz.jarvis.ai.AiResult
import com.luiz.jarvis.ai.McpClient
import com.luiz.jarvis.ai.Provider
import com.luiz.jarvis.data.McpServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Operações da Central de Inteligência, MCP, memória e histórico.
 * Extensões do JarvisController pra manter cada arquivo enxuto.
 */

// ------------------------------------------------------------------ central / MCP / memória

fun JarvisController.saveProviderKey(provider: Provider, key: String) {
    secureKeys.put("key_${provider.id}", key.trim())
    _providersVersion.value++
    log("Central", if (key.isBlank()) "Chave de ${provider.displayName} removida"
        else "Chave de ${provider.displayName} salva cifrada")
}

fun JarvisController.setPrimaryProvider(provider: Provider) {
    store.primaryProvider = provider.id
    _providersVersion.value++
}

fun JarvisController.testProvider(provider: Provider, onResult: (String) -> Unit) {
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { ai.testConnection(provider) }
        val message = when (result) {
            is AiResult.Ok -> "OK — ${result.text}"
            is AiResult.Error -> "Erro — ${result.message}"
        }
        log("Teste ${provider.displayName}", message, ok = result is AiResult.Ok)
        onResult(message)
    }
}

fun JarvisController.addMcpServer(name: String, url: String) {
    val updated = _mcpServers.value + McpServerConfig(name.ifBlank { url }, url.trim())
    _mcpServers.value = updated
    store.saveMcpServers(updated)
}

fun JarvisController.removeMcpServer(server: McpServerConfig) {
    val updated = _mcpServers.value - server
    _mcpServers.value = updated
    store.saveMcpServers(updated)
    _mcpTools.value = emptyList()
}

fun JarvisController.mcpListTools(server: McpServerConfig) {
    viewModelScope.launch {
        _mcpOutput.value = "Conectando em ${server.url}…"
        try {
            val (info, tools) = withContext(Dispatchers.IO) {
                val client = McpClient(server.url)
                val info = client.initialize()
                info to client.listTools()
            }
            _mcpTools.value = tools
            _mcpOutput.value = "$info\n${tools.size} ferramenta(s) descoberta(s)."
            log("MCP", "${server.name}: ${tools.size} ferramentas")
        } catch (e: Exception) {
            _mcpTools.value = emptyList()
            _mcpOutput.value = "Erro MCP: ${e.message}"
            log("MCP erro", e.message ?: "", ok = false)
        }
    }
}

fun JarvisController.mcpCallTool(server: McpServerConfig, toolName: String, argsJson: String) {
    viewModelScope.launch {
        _mcpOutput.value = "Executando $toolName…"
        try {
            val output = withContext(Dispatchers.IO) {
                McpClient(server.url).callTool(toolName, argsJson)
            }
            _mcpOutput.value = output
            log("MCP $toolName", output.take(160))
        } catch (e: Exception) {
            _mcpOutput.value = "Erro ao executar $toolName: ${e.message}"
            log("MCP erro", e.message ?: "", ok = false)
        }
    }
}

fun JarvisController.addMemory(fact: String) {
    val clean = fact.trim()
    if (clean.isEmpty()) return
    val updated = (_memory.value + clean).distinct()
    _memory.value = updated
    store.saveMemory(updated)
}

fun JarvisController.editMemory(index: Int, newText: String) {
    val updated = _memory.value.toMutableList()
    if (index in updated.indices && newText.isNotBlank()) {
        updated[index] = newText.trim()
        _memory.value = updated
        store.saveMemory(updated)
    }
}

fun JarvisController.deleteMemory(index: Int) {
    val fact = _memory.value.getOrNull(index) ?: return
    _state.value = JarvisState.AGUARDANDO_AUTORIZACAO
    _pendingConfirmation.value = PendingConfirmation(
        title = "Excluir da memória?",
        description = "\"$fact\" vai ser apagado da memória do Jarvis.",
        onConfirm = {
            val updated = _memory.value.toMutableList().apply { removeAt(index) }
            _memory.value = updated
            store.saveMemory(updated)
            _pendingConfirmation.value = null
            _state.value = JarvisState.AGUARDANDO
        }
    )
}

fun JarvisController.clearHistory() {
    _state.value = JarvisState.AGUARDANDO_AUTORIZACAO
    _pendingConfirmation.value = PendingConfirmation(
        title = "Limpar histórico?",
        description = "Todas as mensagens desta conversa serão apagadas do aparelho.",
        onConfirm = {
            _messages.value = listOf(ChatMessage(false, "Histórico limpo. Bora de novo, Luiz."))
            store.clearHistory()
            _pendingConfirmation.value = null
            _state.value = JarvisState.AGUARDANDO
        }
    )
}
