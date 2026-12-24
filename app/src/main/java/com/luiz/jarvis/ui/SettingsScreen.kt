package com.luiz.jarvis.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luiz.jarvis.core.JarvisController
import com.luiz.jarvis.tools.DeviceTools

/** Configurações: voz, permissões, bateria Samsung e limites honestos. */
@Composable
fun SettingsScreen(controller: JarvisController) {
    val context = LocalContext.current
    var ttsEnabled by remember { mutableStateOf(controller.store.ttsEnabled) }
    var ttsRate by remember { mutableFloatStateOf(controller.store.ttsRate) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("CONFIGURAÇÕES", color = JarvisColors.Accent, fontSize = 18.sp)

        Section("VOZ") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Jarvis responde falando", color = JarvisColors.Text,
                    modifier = Modifier.weight(1f))
                Switch(
                    checked = ttsEnabled,
                    onCheckedChange = {
                        ttsEnabled = it
                        controller.store.ttsEnabled = it
                        if (!it) controller.voice.stopSpeaking()
                    }
                )
            }
            Text("Velocidade da voz: ${"%.1f".format(ttsRate)}x",
                color = JarvisColors.Muted, fontSize = 13.sp)
            Slider(
                value = ttsRate,
                onValueChange = {
                    ttsRate = it
                    controller.store.ttsRate = it
                },
                valueRange = 0.6f..1.6f,
                steps = 9
            )
            Button(
                onClick = { controller.voice.speak("Fala, Luiz. Sou o Jarvis, pronto pra trabalhar.", ttsRate) },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.SurfaceAlt)
            ) { Text("Testar voz", color = JarvisColors.Text) }
            Text(
                "Palavra de ativação contínua (\"Jarvis\" sem tocar) ainda NÃO existe: " +
                    "escuta permanente gasta muita bateria no A14 e precisa de fase própria. " +
                    "Hoje é tocar em FALAR e falar.",
                color = JarvisColors.Muted, fontSize = 12.sp
            )
        }

        Section("PERMISSÕES") {
            Text(
                "• Microfone: pra ouvir comandos.\n" +
                    "• Notificações: lembretes e tarefa em segundo plano.\n" +
                    "• Acessibilidade: ler/tocar na tela de outros apps (só com tua ativação manual).",
                color = JarvisColors.Muted, fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Accent)
                ) { Text("Permissões do app", color = JarvisColors.Background) }
                Button(
                    onClick = { DeviceTools.openSettings(context, "acessibilidade") },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.SurfaceAlt)
                ) { Text("Acessibilidade", color = JarvisColors.Text) }
            }
        }

        Section("BATERIA (SAMSUNG)") {
            Text(
                "Pra tarefa em segundo plano e lembretes não serem mortos: " +
                    "Configurações > Apps > Jarvis > Bateria > Sem restrições. " +
                    "Mesmo assim o Android tem limites — segundo plano não é ilimitado, " +
                    "e tarefa que mexe na tela precisa da tela ligada e desbloqueada.",
                color = JarvisColors.Muted, fontSize = 13.sp
            )
        }

        Section("SOBRE") {
            Text(
                "Jarvis v0.3.0 — Fase 1 (fundação) + início das Fases 2/3/5.\n" +
                    "App Android = controle remoto do Jarvis Cloud + controle do celular.\n" +
                    "Segurança: enviar/pagar/comprar/excluir sempre pede tua confirmação. " +
                    "Nunca contorno senha, biometria ou bloqueio de outro app.",
                color = JarvisColors.Muted, fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(JarvisColors.Surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = JarvisColors.Accent, fontSize = 15.sp)
        content()
    }
}
