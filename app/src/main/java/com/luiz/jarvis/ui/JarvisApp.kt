package com.luiz.jarvis.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.luiz.jarvis.core.JarvisController
import com.luiz.jarvis.core.JarvisState

private val TABS = listOf("Conversa", "Central", "Ferramentas", "Memória", "Config")
private val TAB_GLYPHS = listOf("◉", "✦", "⚒", "☰", "⚙")

/**
 * Casca do app: cabeçalho com estado real + abas por estado simples
 * (sem navigation-compose: menos dependência, app mais leve no A14).
 */
@Composable
fun JarvisApp(controller: JarvisController) {
    val context = LocalContext.current
    val state by controller.state.collectAsState()
    val pending by controller.pendingConfirmation.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    // Permissão de microfone: concedeu, já entra ouvindo (correção da v0.2)
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) controller.voice.startListening()
        else controller.addJarvisMessage(
            "Sem permissão de microfone eu não consigo ouvir. " +
                "Libera em Configurações > Apps > Jarvis > Permissões.", speak = false)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* lembretes funcionam melhor com notificação; sem ela, sem drama */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun onMicClick() {
        if (controller.voice.listening) {
            controller.voice.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) controller.voice.startListening()
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    Scaffold(
        containerColor = JarvisColors.Background,
        topBar = { Header(state) },
        bottomBar = {
            NavigationBar(containerColor = JarvisColors.Surface) {
                TABS.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Text(TAB_GLYPHS[index], fontSize = 18.sp) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = JarvisColors.Accent,
                            selectedTextColor = JarvisColors.Accent,
                            unselectedIconColor = JarvisColors.Muted,
                            unselectedTextColor = JarvisColors.Muted,
                            indicatorColor = JarvisColors.SurfaceAlt
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> ChatScreen(controller, onMicClick = ::onMicClick)
                1 -> CentralScreen(controller)
                2 -> ToolsScreen(controller)
                3 -> MemoryScreen(controller)
                else -> SettingsScreen(controller)
            }
        }
    }

    pending?.let { confirmation ->
        AlertDialog(
            onDismissRequest = { controller.dismissConfirmation() },
            containerColor = JarvisColors.Surface,
            title = { Text(confirmation.title, color = JarvisColors.Text) },
            text = { Text(confirmation.description, color = JarvisColors.Muted) },
            confirmButton = {
                TextButton(onClick = { confirmation.onConfirm() }) {
                    Text("Confirmar", color = JarvisColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.dismissConfirmation() }) {
                    Text("Cancelar", color = JarvisColors.Muted)
                }
            }
        )
    }
}

@Composable
private fun Header(state: JarvisState) {
    Row(
        modifier = Modifier.fillMaxWidth().background(JarvisColors.Background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // "Reator" do Jarvis: anel que muda de cor conforme o estado real
        val ringColor = when (state) {
            JarvisState.OUVINDO -> JarvisColors.Error
            JarvisState.ERRO -> JarvisColors.Error
            JarvisState.AGUARDANDO -> JarvisColors.AccentDim
            JarvisState.AGUARDANDO_AUTORIZACAO -> JarvisColors.Ok
            else -> JarvisColors.Accent
        }
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape)
                .border(3.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(16.dp).clip(CircleShape)
                    .background(ringColor)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text("JARVIS", color = JarvisColors.Text, fontSize = 22.sp, letterSpacing = 4.sp)
            Text("v0.3.0 • assistente pessoal", color = JarvisColors.Muted, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("● ${state.label}", color = ringColor, fontSize = 13.sp)
            Spacer(Modifier.size(2.dp))
            Text("estado real", color = JarvisColors.Muted, fontSize = 10.sp)
        }
    }
}
