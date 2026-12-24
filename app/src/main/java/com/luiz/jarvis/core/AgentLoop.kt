package com.luiz.jarvis.core

import com.luiz.jarvis.ai.AiResult
import com.luiz.jarvis.ai.Provider
import com.luiz.jarvis.service.TaskService
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Modo EXECUTAR com IA (agente) + cooperação entre IAs.
 * Extensões do JarvisController pra manter cada arquivo enxuto.
 */

/**
 * Modo EXECUTAR com IA: a IA planeja em passos usando as ferramentas locais.
 * Protocolo simples e real: ela responde "ACAO: ..." ou "RESPOSTA: ...".
 * Máximo 5 passos, tudo registrado no painel, Parar cancela.
 */
internal suspend fun JarvisController.executeWithAgent(goal: String) {
    val provider = ai.connectedProviders().let { connected ->
        connected.firstOrNull { it == ai.primary() } ?: connected.firstOrNull()
    }
    if (provider == null) {
        addJarvisMessage(
            "Pra executar tarefa complexa eu preciso de uma IA conectada pra planejar " +
                "(Gemini grátis na aba Central). Comandos diretos já funcionam sem IA: " +
                "\"abre o WhatsApp\", \"lê a tela\", \"clica em...\", \"pesquisa...\"."
        )
        return
    }
    _state.value = JarvisState.PLANEJANDO
    TaskService.start(context, "Executando: $goal")
    log("Planejamento", "Objetivo: $goal (IA: ${provider.displayName})")

    val toolPrompt = systemPrompt(
        """
        Você está no modo EXECUTAR controlando o celular do Luiz pelas ferramentas abaixo.
        Responda com UMA linha só, neste formato exato:
        ACAO: ABRIR_APP <nome do app>
        ACAO: PESQUISAR_WEB <consulta>
        ACAO: LER_TELA
        ACAO: CLICAR <texto do botão>
        ACAO: ROLAR_BAIXO
        ACAO: ROLAR_CIMA
        ACAO: VOLTAR
        ACAO: DIGITAR <texto>
        RESPOSTA: <resposta final pro Luiz>
        Regras: um passo por vez; depois de cada ação você recebe o resultado real e decide o próximo.
        Nunca clique em enviar/pagar/comprar/excluir. Se o objetivo já foi cumprido, responda RESPOSTA.
        """.trimIndent()
    )

    var conversation = "Objetivo do Luiz: $goal"
    repeat(5) { step ->
        _state.value = if (step == 0) JarvisState.PLANEJANDO else JarvisState.EXECUTANDO
        val result = withContext(Dispatchers.IO) {
            ai.chat(provider, toolPrompt, emptyList(), conversation, Mode.EXECUTAR)
        }
        when (result) {
            is AiResult.Error -> {
                log("Erro da IA", result.message, ok = false)
                addJarvisMessage("A IA retornou erro durante a execução: ${result.message}")
                return
            }
            is AiResult.Ok -> {
                val line = result.text.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("ACAO:") || it.startsWith("RESPOSTA:") }
                if (line == null || line.startsWith("RESPOSTA:")) {
                    val finalText = line?.removePrefix("RESPOSTA:")?.trim()
                        ?: result.text.trim()
                    log("Concluído", finalText.take(160))
                    addJarvisMessage(finalText)
                    return
                }
                val action = line.removePrefix("ACAO:").trim()
                log("Passo ${step + 1}", action)
                val outcome = executeAgentAction(action)
                conversation += "\n\nAção executada: $action\nResultado real: ${outcome.take(1200)}\nQual o próximo passo?"
            }
        }
    }
    addJarvisMessage("Parei depois de 5 passos pra não entrar em ciclo. Olha o painel de tarefa " +
        "na aba Ferramentas e me diz como continuar.")
}

private suspend fun JarvisController.executeAgentAction(action: String): String {
    val upper = action.uppercase()
    val arg = action.substringAfter(" ", "").trim()
    val command: Command = when {
        upper.startsWith("ABRIR_APP") -> Command.OpenApp(arg)
        upper.startsWith("PESQUISAR_WEB") -> Command.WebSearch(arg)
        upper.startsWith("LER_TELA") -> Command.ReadScreen
        upper.startsWith("CLICAR") -> Command.ClickText(arg)
        upper.startsWith("ROLAR_BAIXO") -> Command.Scroll(true)
        upper.startsWith("ROLAR_CIMA") -> Command.Scroll(false)
        upper.startsWith("VOLTAR") -> Command.GlobalAction("voltar")
        upper.startsWith("DIGITAR") -> Command.TypeText(arg)
        else -> return "Ação desconhecida: $action"
    }
    _state.value = JarvisState.EXECUTANDO
    return executeLocal(command)
}

/** Cooperação entre IAs: pede revisão da última resposta a outro provedor. */
fun JarvisController.reviewWithOtherProvider() {
    val connected = ai.connectedProviders()
    val lastAssistant = _messages.value.lastOrNull { !it.fromUser }?.text
    if (connected.size < 2 || lastAssistant == null) {
        addJarvisMessage(
            "Pra revisão entre IAs preciso de 2 provedores com chave na Central " +
                "(hoje: ${connected.size}).", speak = false)
        return
    }
    val reviewer = connected.firstOrNull { it != ai.primary() } ?: connected[1]
    currentJob?.cancel()
    _state.value = JarvisState.PROCESSANDO
    log("Revisão entre IAs", "Pedindo revisão a ${reviewer.displayName}")
    currentJob = viewModelScope.launch {
        try {
            TaskService.start(context, "Revisão com ${reviewer.displayName}")
            val prompt = systemPrompt(
                "\nVocê vai revisar uma resposta de outra IA. Aponte erros, o que falta e dê tua versão melhorada, direto ao ponto."
            )
            when (val r = withContext(Dispatchers.IO) {
                ai.chat(reviewer, prompt, emptyList(),
                    "Revise esta resposta:\n\n$lastAssistant", Mode.CONVERSAR)
            }) {
                is AiResult.Ok -> addJarvisMessage("Revisão do ${reviewer.displayName}:\n\n${r.text}")
                is AiResult.Error -> addJarvisMessage(
                    "A revisão falhou (${reviewer.displayName}): ${r.message}", speak = false)
            }
        } finally {
            TaskService.stop(context)
            _state.value = JarvisState.AGUARDANDO
        }
    }
}
