package com.luiz.jarvis.core

/** Estado real do Jarvis, mostrado na interface. Nada de estado fingido. */
enum class JarvisState(val label: String) {
    AGUARDANDO("Aguardando"),
    OUVINDO("Ouvindo"),
    PROCESSANDO("Processando"),
    PLANEJANDO("Planejando"),
    PESQUISANDO("Pesquisando"),
    EXECUTANDO("Executando"),
    AGUARDANDO_AUTORIZACAO("Aguardando autorização"),
    FINALIZANDO("Finalizando"),
    ERRO("Erro")
}

enum class Mode(val label: String) {
    CONVERSAR("Conversar"),
    PESQUISAR("Pesquisar"),
    EXECUTAR("Executar")
}

data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val timeMillis: Long = System.currentTimeMillis()
)

/** Linha do painel de tarefa: o que o Jarvis fez de verdade, passo a passo. */
data class TaskLogEntry(
    val step: String,
    val detail: String,
    val ok: Boolean = true,
    val timeMillis: Long = System.currentTimeMillis()
)

/** Ação sensível esperando o "sim" do Luiz na tela. */
data class PendingConfirmation(
    val title: String,
    val description: String,
    val onConfirm: () -> Unit
)
