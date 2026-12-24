package com.luiz.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luiz.jarvis.core.ChatMessage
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
import com.luiz.jarvis.core.JarvisState
import com.luiz.jarvis.core.Mode

@Composable
fun ChatScreen(controller: JarvisController, onMicClick: () -> Unit) {
    val messages by controller.messages.collectAsState()
    val state by controller.state.collectAsState()
    val mode by controller.mode.collectAsState()
    val partial by controller.partialSpeech.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Modos: Conversar / Pesquisar / Executar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Mode.entries.forEach { m ->
                val selected = m == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) JarvisColors.Accent else JarvisColors.SurfaceAlt)
                        .clickable { controller.setMode(m) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        m.label.uppercase(),
                        color = if (selected) JarvisColors.Background else JarvisColors.Muted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Histórico
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { message -> MessageBubble(message) }
            if (partial.isNotBlank()) {
                item {
                    Text(
                        "Ouvindo: $partial…",
                        color = JarvisColors.Accent,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
        }

        // Ações rápidas
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { controller.reviewWithOtherProvider() }) {
                Text("Pedir revisão a outra IA", color = JarvisColors.Muted, fontSize = 12.sp)
            }
            TextButton(onClick = { controller.clearHistory() }) {
                Text("Limpar histórico", color = JarvisColors.Muted, fontSize = 12.sp)
            }
        }

        // Entrada: texto + enviar + microfone + parar
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Fala comigo, Luiz…", color = JarvisColors.Muted) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                maxLines = 3
            )
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        controller.send(input)
                        input = ""
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent),
                modifier = Modifier.size(52.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                Text("➤", color = JarvisColors.Background, fontSize = 18.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val listening = state == JarvisState.OUVINDO
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(if (listening) JarvisColors.Error else JarvisColors.AccentDim)
                    .border(2.dp, JarvisColors.Accent, RoundedCornerShape(32.dp))
                    .clickable { onMicClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (listening) "● OUVINDO… toca pra parar" else "🎙  FALAR COM O JARVIS",
                    color = JarvisColors.Text,
                    fontSize = 16.sp
                )
            }
            Button(
                onClick = { controller.stopEverything() },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Error),
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier.height(64.dp)
            ) {
                Text("■ PARAR", color = JarvisColors.Background, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (message.fromUser) JarvisColors.UserBubble else JarvisColors.JarvisBubble)
                .padding(12.dp)
        ) {
            Column {
                Text(
                    if (message.fromUser) "Luiz" else "Jarvis",
                    color = JarvisColors.Accent,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(linkified(message.text), color = JarvisColors.Text, fontSize = 15.sp)
            }
        }
    }
}

/** Links clicáveis de verdade nas respostas (fontes da pesquisa). */
@Composable
private fun linkified(text: String) = remember(text) {
    val urlRegex = Regex("https?://\\S+")
    buildAnnotatedString {
        var last = 0
        urlRegex.findAll(text).forEach { match ->
            append(text.substring(last, match.range.first))
            val url = match.value.trimEnd('.', ',', ')')
            withLink(LinkAnnotation.Url(url)) {
                withStyle(
                    SpanStyle(
                        color = JarvisColors.Accent,
                        textDecoration = TextDecoration.Underline
                    )
                ) { append(url) }
            }
            last = match.range.first + url.length
        }
        append(text.substring(last))
    }
}
