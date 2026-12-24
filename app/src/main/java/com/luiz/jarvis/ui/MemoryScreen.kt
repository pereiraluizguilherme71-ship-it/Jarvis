package com.luiz.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Memória persistente editável: ver, adicionar, corrigir, excluir (com confirmação). */
@Composable
fun MemoryScreen(controller: JarvisController) {
    val memory by controller.memory.collectAsState()
    var newFact by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf(-1) }
    var editingText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("MEMÓRIA DO JARVIS", color = JarvisColors.Accent, fontSize = 18.sp)
            Text(
                "O que está aqui entra no contexto da IA em toda conversa. " +
                    "Também dá pra adicionar falando \"lembra que...\".",
                color = JarvisColors.Muted, fontSize = 13.sp
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newFact, onValueChange = { newFact = it },
                    label = { Text("Novo fato/preferência") },
                    placeholder = { Text("Ex.: moro na Ceilândia, DF") },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        controller.addMemory(newFact)
                        newFact = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
                ) { Text("Guardar", color = JarvisColors.Background) }
            }
        }
        if (memory.isEmpty()) {
            item {
                Text("Memória vazia por enquanto.", color = JarvisColors.Muted, fontSize = 14.sp)
            }
        }
        itemsIndexed(memory) { index, fact ->
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(JarvisColors.Surface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (editingIndex == index) {
                    OutlinedTextField(
                        value = editingText, onValueChange = { editingText = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                controller.editMemory(index, editingText)
                                editingIndex = -1
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
                        ) { Text("Salvar", color = JarvisColors.Background) }
                        TextButton(onClick = { editingIndex = -1 }) {
                            Text("Cancelar", color = JarvisColors.Muted)
                        }
                    }
                } else {
                    Text(fact, color = JarvisColors.Text, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            editingIndex = index
                            editingText = fact
                        }) { Text("Editar", color = JarvisColors.Accent) }
                        TextButton(onClick = { controller.deleteMemory(index) }) {
                            Text("Excluir", color = JarvisColors.Error)
                        }
                    }
                }
            }
        }
    }
}
