package com.luiz.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luiz.jarvis.ai.McpTool
import com.luiz.jarvis.ai.Provider
import com.luiz.jarvis.core.JarvisController
import com.luiz.jarvis.core.addMemory
import com.luiz.jarvis.core.addMcpServer
import com.luiz.jarvis.core.clearHistory
import com.luiz.jarvis.core.deleteMemory
import com.luiz.jarvis.core.editMemory
import com.luiz.jarvis.core.mcpCallTool
import com.luiz.jarvis.core.mcpListTools
import com.luiz.jarvis.core.removeMcpServer
import com.luiz.jarvis.core.reviewWithOtherProvider
import com.luiz.jarvis.core.saveProviderKey
import com.luiz.jarvis.core.setPrimaryProvider
import com.luiz.jarvis.core.testProvider
import com.luiz.jarvis.data.McpServerConfig

/**
 * Central de Inteligência: provedores, chaves cifradas, modelo, teste real,
 * Jarvis Cloud e servidores MCP.
 */
@Composable
fun CentralScreen(controller: JarvisController) {
    val version by controller.providersVersion.collectAsState()
    val primary = remember(version) { controller.ai.primary() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("CENTRAL DE INTELIGÊNCIA", color = JarvisColors.Accent, fontSize = 18.sp)
        Text(
            "Chaves ficam cifradas no aparelho (Android Keystore), nunca em texto puro e nunca vão pro GitHub. " +
                "O caminho R$ 0 é o Gemini grátis. O Jarvis Cloud é a sala de trabalho na nuvem " +
                "(repositório irmão): aqui tu só cola a URL do servidor e o token.",
            color = JarvisColors.Muted, fontSize = 13.sp
        )

        Provider.entries.forEach { provider ->
            ProviderCard(
                controller = controller,
                provider = provider,
                isPrimary = provider == primary,
                version = version
            )
        }

        McpSection(controller)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProviderCard(
    controller: JarvisController,
    provider: Provider,
    isPrimary: Boolean,
    version: Int
) {
    val hasKey = remember(version, provider) { controller.ai.hasKey(provider) }
    var keyInput by remember(provider) { mutableStateOf("") }
    var model by remember(provider, version) { mutableStateOf(controller.ai.modelOf(provider)) }
    var baseUrl by remember(provider, version) { mutableStateOf(controller.ai.baseUrlOf(provider)) }
    var testResult by remember(provider) { mutableStateOf("") }
    var testing by remember(provider) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(JarvisColors.Surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = isPrimary,
                onClick = { controller.setPrimaryProvider(provider) }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(provider.displayName, color = JarvisColors.Text, fontSize = 16.sp)
                Text(
                    when {
                        isPrimary && hasKey -> "Principal • conectado"
                        isPrimary -> "Principal • sem chave"
                        hasKey -> "Conectado"
                        else -> "Não conectado"
                    },
                    color = if (hasKey) JarvisColors.Ok else JarvisColors.Muted,
                    fontSize = 12.sp
                )
            }
        }
        Text(provider.keyHint, color = JarvisColors.Muted, fontSize = 12.sp)

        if (provider.editableBaseUrl) {
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text(if (provider.isCloud) "URL do servidor" else "URL base da API") },
                placeholder = {
                    Text(
                        if (provider.isCloud) "https://jarvis-cloud.onrender.com"
                        else "https://api.exemplo.com/v1"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        if (!provider.isCloud) {
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Modelo") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = {
                Text(
                    if (hasKey) (if (provider.isCloud) "Token salvo (cola outro pra trocar)"
                    else "Chave salva (cola outra pra trocar)")
                    else if (provider.isCloud) "Token de acesso" else "Chave de API"
                )
            },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (provider.editableBaseUrl) {
                        controller.store.setProviderBaseUrl(provider.id, baseUrl.trim())
                    }
                    if (!provider.isCloud) {
                        controller.store.setProviderModel(provider.id, model.trim())
                    }
                    if (keyInput.isNotBlank()) {
                        controller.saveProviderKey(provider, keyInput)
                        keyInput = ""
                    } else {
                        // força reler estado mesmo salvando só modelo/URL
                        controller.setPrimaryProvider(controller.ai.primary())
                    }
                    testResult = "Salvo."
                },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
            ) { Text("Salvar", color = JarvisColors.Background) }

            Button(
                onClick = {
                    testing = true
                    testResult = "Testando conexão de verdade…"
                    controller.testProvider(provider) { result ->
                        testing = false
                        testResult = result
                    }
                },
                enabled = !testing,
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.SurfaceAlt)
            ) { Text("Testar conexão", color = JarvisColors.Text) }

            if (hasKey) {
                TextButton(onClick = {
                    controller.saveProviderKey(provider, "")
                    testResult = "Chave removida."
                }) { Text("Remover", color = JarvisColors.Error) }
            }
        }
        if (testResult.isNotBlank()) {
            Text(testResult, color = JarvisColors.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun McpSection(controller: JarvisController) {
    val servers by controller.mcpServers.collectAsState()
    val tools by controller.mcpTools.collectAsState()
    val output by controller.mcpOutput.collectAsState()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedServer by remember { mutableStateOf<McpServerConfig?>(null) }
    val argsByTool = remember { mutableStateMapOf<String, String>() }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(JarvisColors.Surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("SERVIDORES MCP", color = JarvisColors.Accent, fontSize = 16.sp)
        Text(
            "Model Context Protocol remoto (HTTP): cadastra a URL, o Jarvis descobre as " +
                "ferramentas (tools/list) e executa (tools/call). Se o servidor exigir login " +
                "complexo, o erro real aparece aqui.",
            color = JarvisColors.Muted, fontSize = 12.sp
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Nome (ex.: GitHub MCP)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = url, onValueChange = { url = it },
            label = { Text("URL do servidor MCP") },
            placeholder = { Text("https://servidor.exemplo.com/mcp") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = {
                if (url.isNotBlank()) {
                    controller.addMcpServer(name, url)
                    name = ""; url = ""
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
        ) { Text("Cadastrar servidor", color = JarvisColors.Background) }

        servers.forEach { server ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(JarvisColors.SurfaceAlt).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(server.name, color = JarvisColors.Text, fontSize = 14.sp)
                    Text(server.url, color = JarvisColors.Muted, fontSize = 11.sp)
                }
                TextButton(onClick = {
                    selectedServer = server
                    controller.mcpListTools(server)
                }) { Text("Ferramentas", color = JarvisColors.Accent) }
                TextButton(onClick = { controller.removeMcpServer(server) }) {
                    Text("Excluir", color = JarvisColors.Error)
                }
            }
        }

        if (output.isNotBlank()) {
            Text(output, color = JarvisColors.Text, fontSize = 13.sp)
        }

        tools.forEach { tool ->
            McpToolRow(
                tool = tool,
                args = argsByTool[tool.name] ?: "{}",
                onArgsChange = { argsByTool[tool.name] = it },
                onRun = {
                    selectedServer?.let { server ->
                        controller.mcpCallTool(server, tool.name, argsByTool[tool.name] ?: "{}")
                    }
                }
            )
        }
    }
}

@Composable
private fun McpToolRow(
    tool: McpTool,
    args: String,
    onArgsChange: (String) -> Unit,
    onRun: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(JarvisColors.SurfaceAlt).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(tool.name, color = JarvisColors.Accent, fontSize = 14.sp)
        if (tool.description.isNotBlank()) {
            Text(tool.description, color = JarvisColors.Muted, fontSize = 12.sp)
        }
        Text("Parâmetros: ${tool.inputSchema}", color = JarvisColors.Muted, fontSize = 11.sp)
        OutlinedTextField(
            value = args, onValueChange = onArgsChange,
            label = { Text("Argumentos (JSON)") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = onRun,
            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.AccentDim)
        ) { Text("Executar", color = JarvisColors.Text) }
    }
}
