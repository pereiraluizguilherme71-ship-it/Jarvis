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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luiz.jarvis.accessibility.JarvisAccessibilityService
import com.luiz.jarvis.core.JarvisController
import com.luiz.jarvis.core.TextNorm
import com.luiz.jarvis.tools.DeviceTools

/** Ferramentas/Tarefas: controle de tela, painel de execução e apps instalados. */
@Composable
fun ToolsScreen(controller: JarvisController) {
    val context = LocalContext.current
    val apps by controller.apps.collectAsState()
    val taskLog by controller.taskLog.collectAsState()
    val screenElements by controller.screenElements.collectAsState()
    var search by remember { mutableStateOf("") }
    var accessibilityActive by remember { mutableStateOf(JarvisAccessibilityService.isActive) }

    LaunchedEffect(Unit) {
        accessibilityActive = JarvisAccessibilityService.isActive
        controller.refreshApps()
        controller.refreshScreen()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(JarvisColors.Surface).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("CONTROLE DE TELA", color = JarvisColors.Accent, fontSize = 16.sp)
                Text(
                    if (accessibilityActive)
                        "Serviço de acessibilidade ATIVO. Comandos: \"lê a tela\", \"clica em X\", " +
                            "\"rola pra baixo\", \"volta\", \"digita X\". Clique em enviar/pagar/excluir " +
                            "sempre pede tua confirmação."
                    else
                        "Serviço de acessibilidade DESLIGADO. Sem ele eu não leio nem toco na tela " +
                            "de outros apps (ex.: WhatsApp só o que estiver visível, com tua permissão).",
                    color = if (accessibilityActive) JarvisColors.Ok else JarvisColors.Muted,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { DeviceTools.openSettings(context, "acessibilidade") },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
                    ) { Text("Abrir acessibilidade", color = JarvisColors.Background) }
                    Button(
                        onClick = {
                            accessibilityActive = JarvisAccessibilityService.isActive
                            controller.refreshScreen()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.SurfaceAlt)
                    ) { Text("Atualizar", color = JarvisColors.Text) }
                }
                if (screenElements.isNotEmpty()) {
                    Text("Última tela lida:", color = JarvisColors.Text, fontSize = 13.sp)
                    screenElements.take(25).forEach { el ->
                        Text(
                            "• ${el.text}" + when {
                                el.editable -> "  [campo]"
                                el.clickable -> "  [botão]"
                                else -> ""
                            },
                            color = JarvisColors.Muted, fontSize = 12.sp
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(JarvisColors.Surface).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("PAINEL DE TAREFA", color = JarvisColors.Accent, fontSize = 16.sp)
                if (taskLog.isEmpty()) {
                    Text("Nenhuma tarefa executada ainda nesta sessão.",
                        color = JarvisColors.Muted, fontSize = 13.sp)
                } else {
                    taskLog.takeLast(20).reversed().forEach { entry ->
                        Text(
                            "${if (entry.ok) "✓" else "✗"} ${entry.step} — ${entry.detail}",
                            color = if (entry.ok) JarvisColors.Text else JarvisColors.Error,
                            fontSize = 12.sp
                        )
                    }
                }
                val last = controller.store.lastTaskState
                if (last.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Última tarefa salva: $last", color = JarvisColors.Muted, fontSize = 11.sp)
                }
            }
        }

        item {
            Text("APPS INSTALADOS (${apps.size}) — toca pra abrir",
                color = JarvisColors.Accent, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                label = { Text("Buscar app") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }

        val filtered = if (search.isBlank()) apps else apps.filter {
            TextNorm.normalize(it.label).contains(TextNorm.normalize(search))
        }
        items(filtered) { app ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(JarvisColors.Surface)
                    .clickable { controller.openAppFromList(app) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(app.label, color = JarvisColors.Text, fontSize = 15.sp,
                    modifier = Modifier.weight(1f))
                Text("abrir ›", color = JarvisColors.Accent, fontSize = 13.sp)
            }
        }
    }
}
