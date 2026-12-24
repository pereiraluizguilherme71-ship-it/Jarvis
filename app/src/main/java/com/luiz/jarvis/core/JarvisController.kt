package com.luiz.jarvis.core

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.luiz.jarvis.accessibility.JarvisAccessibilityService
import com.luiz.jarvis.accessibility.ScreenElement
import com.luiz.jarvis.ai.AiClient
import com.luiz.jarvis.ai.AiResult
import com.luiz.jarvis.ai.McpClient
import com.luiz.jarvis.ai.McpTool
import com.luiz.jarvis.ai.Provider
import com.luiz.jarvis.data.McpServerConfig
import com.luiz.jarvis.data.SecureKeys
import com.luiz.jarvis.data.Store
import com.luiz.jarvis.service.TaskService
import com.luiz.jarvis.tools.DeviceTools
import com.luiz.jarvis.tools.InstalledApp
import com.luiz.jarvis.tools.ReminderScheduler
import com.luiz.jarvis.tools.WebSearch
import com.luiz.jarvis.tools.WebSearchResult
import com.luiz.jarvis.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Orquestrador do Jarvis: entende o pedido, decide a ferramenta, executa,
 * registra cada passo no painel de tarefa e responde (texto + voz).
 */
class JarvisController(app: Application) : AndroidViewModel(app) {

    internal val context get() = getApplication<Application>()
    val store = Store(app)
    val secureKeys = SecureKeys(app)
    val ai = AiClient(store, secureKeys)

    internal val _state = MutableStateFlow(JarvisState.AGUARDANDO)
    val state: StateFlow<JarvisState> = _state

    private val _mode = MutableStateFlow(Mode.CONVERSAR)
    val mode: StateFlow<Mode> = _mode

    internal val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _taskLog = MutableStateFlow<List<TaskLogEntry>>(emptyList())
    val taskLog: StateFlow<List<TaskLogEntry>> = _taskLog

    private val _partialSpeech = MutableStateFlow("")
    val partialSpeech: StateFlow<String> = _partialSpeech

    internal val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation

    internal val _memory = MutableStateFlow<List<String>>(emptyList())
    val memory: StateFlow<List<String>> = _memory

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps

    private val _screenElements = MutableStateFlow<List<ScreenElement>>(emptyList())
    val screenElements: StateFlow<List<ScreenElement>> = _screenElements

    internal val _mcpServers = MutableStateFlow<List<McpServerConfig>>(emptyList())
    val mcpServers: StateFlow<List<McpServerConfig>> = _mcpServers

    internal val _mcpTools = MutableStateFlow<List<McpTool>>(emptyList())
    val mcpTools: StateFlow<List<McpTool>> = _mcpTools

    internal val _mcpOutput = MutableStateFlow("")
    val mcpOutput: StateFlow<String> = _mcpOutput

    /** Incrementa quando chave/modelo muda, pra UI reler o estado dos provedores. */
    internal val _providersVersion = MutableStateFlow(0)
    val providersVersion: StateFlow<Int> = _providersVersion

    internal var currentJob: Job? = null

    val voice = VoiceManager(
        context = app,
        onPartial = { _partialSpeech.value = it },
        onResult = { text ->
            _partialSpeech.value = ""
            send(text)
        },
        onListeningChanged = { listening ->
            if (listening) _state.value = JarvisState.OUVINDO
            else if (_state.value == JarvisState.OUVINDO) _state.value = JarvisState.AGUARDANDO
        },
        onError = { message ->
            _partialSpeech.value = ""
            if (_state.value == JarvisState.OUVINDO) _state.value = JarvisState.AGUARDANDO
            addJarvisMessage(message, speak = false)
        }
    )

    init {
        voice.initTts()
        _memory.value = store.loadMemory()
        _mcpServers.value = store.loadMcpServers()
        val history = store.loadHistory()
        _messages.value = if (history.isNotEmpty()) history else listOf(
            ChatMessage(false, welcomeText())
        )
        TaskService.onStopRequested = { stopEverything() }
        refreshApps()
    }

    override fun onCleared() {
        voice.shutdown()
        super.onCleared()
    }

    private fun welcomeText(): String {
        val aiStatus = if (ai.connectedProviders().isEmpty())
            "Nenhuma IA conectada ainda — conecta o Gemini grátis na aba Central pra eu conversar de verdade. Enquanto isso, os comandos locais já funcionam."
        else "IA conectada: ${ai.primary().displayName}."
        return "Fala, Luiz. Sou o Jarvis. $aiStatus\n\n" +
            "Testa aí: \"abre o WhatsApp\", \"que horas são\", \"pesquisa casas pra alugar em Jequié\", " +
            "\"me lembra em 10 minutos de beber água\" ou \"lembra que eu moro na Ceilândia\"."
    }

    fun setMode(mode: Mode) { _mode.value = mode }

    // ------------------------------------------------------------------ envio

    fun send(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        currentJob?.cancel()
        addUserMessage(text)
        _state.value = JarvisState.PROCESSANDO
        log("Pedido recebido", "Modo ${_mode.value.label}: $text")
        currentJob = viewModelScope.launch {
            try {
                handle(text)
            } catch (e: CancellationException) {
                log("Cancelado", "Tarefa interrompida pelo botão Parar.", ok = false)
                _state.value = JarvisState.AGUARDANDO
            } catch (e: Exception) {
                _state.value = JarvisState.ERRO
                log("Erro", e.message ?: e.javaClass.simpleName, ok = false)
                addJarvisMessage("Deu erro aqui: ${e.message ?: "erro desconhecido"}")
                _state.value = JarvisState.AGUARDANDO
            } finally {
                TaskService.stop(context)
                store.lastTaskState = _taskLog.value.lastOrNull()
                    ?.let { "${it.step}: ${it.detail}" } ?: ""
            }
        }
    }

    /** Botão PARAR: cancela tarefa, fala e reconhecimento de verdade. */
    fun stopEverything() {
        currentJob?.cancel()
        voice.stopSpeaking()
        voice.stopListening()
        _partialSpeech.value = ""
        TaskService.stop(context)
        _state.value = JarvisState.AGUARDANDO
        log("Parado", "Você interrompeu. Nada continua rodando.")
    }

    private suspend fun handle(text: String) {
        val command = CommandParser.parse(text)
        if (command !is Command.Chat) {
            _state.value = JarvisState.EXECUTANDO
            executeLocal(command)
            finish()
            return
        }
        when (_mode.value) {
            Mode.PESQUISAR -> research(command.text)
            Mode.EXECUTAR -> executeWithAgent(command.text)
            Mode.CONVERSAR -> chat(command.text)
        }
        finish()
    }

    private fun finish() {
        if (_state.value != JarvisState.AGUARDANDO_AUTORIZACAO) {
            _state.value = JarvisState.FINALIZANDO
            _state.value = JarvisState.AGUARDANDO
        }
    }

    // ------------------------------------------------------------- comandos locais

    /** Executa comando local. Retorna descrição do resultado (pro agente). */
    suspend fun executeLocal(command: Command): String {
        val reply: String = when (command) {
            is Command.OpenApp -> {
                val app = withContext(Dispatchers.IO) { DeviceTools.findApp(context, command.appName) }
                when {
                    app == null -> "Não achei nenhum app parecido com \"${command.appName}\" instalado. " +
                        "Confere o nome ou olha a lista na aba Ferramentas."
                    DeviceTools.openApp(context, app) -> "Abrindo ${app.label}."
                    else -> "Achei ${app.label}, mas o Android não deixou abrir."
                }
            }
            is Command.WebSearch -> {
                _state.value = JarvisState.PESQUISANDO
                webSearchReply(command.query)
            }
            is Command.OpenUrl ->
                if (DeviceTools.openUrl(context, command.url)) "Abrindo ${command.url} no navegador."
                else "Não consegui abrir ${command.url}."
            is Command.ReadPage -> {
                _state.value = JarvisState.PESQUISANDO
                TaskService.start(context, "Lendo página ${command.url}")
                when (val r = withContext(Dispatchers.IO) { WebSearch.readPage(command.url) }) {
                    is WebSearchResult.Ok ->
                        "Texto que li da página ${command.url} (leitura direta, sem resumo inventado):\n\n" +
                            r.results.first().snippet
                    is WebSearchResult.Error -> "Não consegui ler a página: ${r.message}"
                }
            }
            Command.Time -> "Agora são ${DeviceTools.timeNow()}."
            Command.Date -> "Hoje é ${DeviceTools.dateNow()}."
            Command.Battery -> {
                val pct = DeviceTools.batteryPercent(context)
                when {
                    pct == null -> "Não consegui ler a bateria agora."
                    DeviceTools.isCharging(context) -> "Bateria em $pct%, carregando."
                    else -> "Bateria em $pct%."
                }
            }
            is Command.OpenSettings -> {
                val label = when (command.kind) {
                    "acessibilidade" -> "Configurações de acessibilidade"
                    "wifi" -> "Configurações de Wi-Fi"
                    "bluetooth" -> "Configurações de Bluetooth"
                    "apps" -> "Configurações de aplicativos"
                    else -> "Configurações"
                }
                if (DeviceTools.openSettings(context, command.kind)) "Abrindo $label."
                else "Não consegui abrir $label."
            }
            is Command.Reminder -> scheduleReminder(command)
            is Command.Remember -> {
                addMemory(command.fact)
                "Guardado na memória: \"${command.fact}\". Dá pra ver/editar na aba Memória."
            }
            Command.ReadScreen -> readScreenReply()
            is Command.ClickText -> clickReply(command.text)
            is Command.Scroll -> {
                val service = JarvisAccessibilityService.instance
                when {
                    service == null -> accessibilityOffMessage()
                    service.scroll(command.down) ->
                        if (command.down) "Rolei pra baixo." else "Rolei pra cima."
                    else -> "Não consegui rolar essa tela."
                }
            }
            is Command.GlobalAction -> {
                val service = JarvisAccessibilityService.instance
                when {
                    service == null -> accessibilityOffMessage()
                    service.globalAction(command.kind) -> when (command.kind) {
                        "voltar" -> "Voltei."
                        "inicio" -> "Tela inicial."
                        else -> "Apps recentes."
                    }
                    else -> "O Android não executou essa ação."
                }
            }
            is Command.TypeText -> {
                val service = JarvisAccessibilityService.instance
                when {
                    service == null -> accessibilityOffMessage()
                    service.typeText(command.text) ->
                        "Digitei \"${command.text}\" no campo. Não enviei nada — enviar é contigo."
                    else -> "Não achei campo de texto focado nessa tela. Toca no campo primeiro e pede de novo."
                }
            }
            Command.WhoAmI ->
                "Sou o Jarvis, teu assistente pessoal no Android. Controlo o celular com tua permissão, " +
                    "pesquiso na web, lembro das coisas e converso com a IA que tu conectar na Central."
            Command.Help -> helpText()
            is Command.Chat -> "" // não chega aqui
        }
        if (reply.isNotEmpty()) {
            log("Ação executada", reply.take(160))
            addJarvisMessage(reply)
        }
        return reply
    }

    private fun accessibilityOffMessage(): String =
        "O controle de tela está desligado. Ativa em Configurações > Acessibilidade > " +
            "Apps instalados > Jarvis — ou toca no botão na aba Ferramentas que eu te levo lá. " +
            "Sem isso eu não leio nem toco na tela de outros apps."

    private fun readScreenReply(): String {
        val service = JarvisAccessibilityService.instance ?: return accessibilityOffMessage()
        val elements = service.readScreen()
        _screenElements.value = elements
        if (elements.isEmpty()) return "Não consegui ler nada dessa tela (pode ser tela protegida)."
        val pkg = JarvisAccessibilityService.currentPackage
        val lines = elements.take(40).joinToString("\n") { el ->
            "• ${el.text}" + when {
                el.editable -> "  [campo de texto]"
                el.clickable -> "  [botão]"
                else -> ""
            }
        }
        return "O que está visível na tela agora" +
            (if (pkg.isNotBlank()) " ($pkg)" else "") + ":\n$lines"
    }

    private fun clickReply(target: String): String {
        val service = JarvisAccessibilityService.instance ?: return accessibilityOffMessage()
        if (CommandParser.isSensitiveClick(target)) {
            _state.value = JarvisState.AGUARDANDO_AUTORIZACAO
            _pendingConfirmation.value = PendingConfirmation(
                title = "Confirmar ação sensível",
                description = "Você pediu pra clicar em \"$target\". Isso pode enviar, pagar ou excluir algo. Confirmo o clique?",
                onConfirm = {
                    _pendingConfirmation.value = null
                    _state.value = JarvisState.EXECUTANDO
                    val ok = service.clickByText(target)
                    addJarvisMessage(
                        if (ok) "Cliquei em \"$target\" com tua confirmação."
                        else "Não achei \"$target\" na tela pra clicar."
                    )
                    _state.value = JarvisState.AGUARDANDO
                }
            )
            return "Isso é ação sensível (\"$target\"). Confirma na tela pra eu clicar."
        }
        return if (service.clickByText(target)) "Cliquei em \"$target\"."
        else "Não achei \"$target\" visível nessa tela. Pede \"lê a tela\" pra eu te mostrar o que tem."
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
        _state.value = JarvisState.AGUARDANDO
        addJarvisMessage("Beleza, não fiz nada.", speak = false)
    }

    private fun scheduleReminder(command: Command.Reminder): String {
        val delayMinutes: Long = when {
            command.delayMinutes != null -> command.delayMinutes
            command.hour != null -> {
                val target = Calendar.getInstance().apply {
                    if (command.tomorrow) add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, command.hour)
                    set(Calendar.MINUTE, command.minute)
                    set(Calendar.SECOND, 0)
                }
                if (!command.tomorrow && target.timeInMillis <= System.currentTimeMillis()) {
                    target.add(Calendar.DAY_OF_YEAR, 1)
                }
                ((target.timeInMillis - System.currentTimeMillis()) / 60000).coerceAtLeast(1)
            }
            else -> return "Não entendi pra quando é o lembrete. Fala tipo: \"me lembra em 10 minutos de beber água\"."
        }
        ReminderScheduler.schedule(context, delayMinutes, command.text)
        val whenText = when {
            delayMinutes < 60 -> "daqui a $delayMinutes min"
            delayMinutes < 60 * 24 -> "daqui a ${delayMinutes / 60}h${(delayMinutes % 60).let { if (it > 0) "%02d".format(it) else "" }}"
            else -> "daqui a ${delayMinutes / (60 * 24)} dia(s)"
        }
        return "Lembrete criado: \"${command.text}\" $whenText. Te aviso por notificação " +
            "(se as notificações do Jarvis estiverem liberadas)."
    }

    private fun helpText(): String =
        "O que eu faço de verdade hoje:\n" +
            "• Abrir qualquer app pelo nome: \"abre o WhatsApp\"\n" +
            "• Pesquisar na web com fontes: \"pesquisa casas pra alugar em Jequié\"\n" +
            "• Ler página: cola um link ou \"lê a página g1.com.br\"\n" +
            "• Hora, data, bateria, configurações\n" +
            "• Lembrete: \"me lembra em 10 minutos de beber água\" / \"amanhã às 9 de...\"\n" +
            "• Memória: \"lembra que eu moro na Ceilândia\"\n" +
            "• Controle de tela (com acessibilidade ativa): \"lê a tela\", \"clica em Pesquisar\", " +
            "\"rola pra baixo\", \"volta\", \"digita oi\"\n" +
            "• Conversa e tarefas com IA: conecta uma chave na aba Central (Gemini é grátis).\n" +
            "• Modo Executar com IA: ela planeja e usa as ferramentas acima passo a passo."

    // ------------------------------------------------------------------ IA / pesquisa

    internal fun systemPrompt(extra: String = ""): String {
        val memoryText = if (_memory.value.isEmpty()) "Nenhuma memória salva ainda."
        else _memory.value.joinToString("\n") { "- $it" }
        return "Você é o Jarvis, assistente pessoal do Luiz, rodando no celular Android dele. " +
            "Responda em português brasileiro, direto e útil, sem enrolação. " +
            "Nunca invente fontes, preços ou fatos; se não souber, diga que não sabe. " +
            "Nunca peça senhas ou dados bancários.\n\nMemória do Luiz:\n$memoryText\n$extra"
    }

    private suspend fun chat(text: String) {
        val provider = ai.primary()
        if (!ai.hasKey(provider)) {
            // tenta qualquer outro provedor conectado antes de desistir
            val fallback = ai.connectedProviders().firstOrNull()
            if (fallback == null) {
                addJarvisMessage(noAiMessage())
                return
            }
            chatWith(fallback, text, systemPrompt())
            return
        }
        chatWith(provider, text, systemPrompt())
    }

    private suspend fun chatWith(provider: Provider, text: String, prompt: String) {
        _state.value = JarvisState.PROCESSANDO
        TaskService.start(context, "Conversando com ${provider.displayName}")
        log("IA", "Enviando pra ${provider.displayName} (${ai.modelOf(provider).ifBlank { "cloud" }})")
        val history = _messages.value.dropLast(1)
        when (val result = withContext(Dispatchers.IO) {
            ai.chat(provider, prompt, history, text, _mode.value)
        }) {
            is AiResult.Ok -> {
                log("IA respondeu", result.text.take(160))
                addJarvisMessage(result.text)
            }
            is AiResult.Error -> {
                _state.value = JarvisState.ERRO
                log("Erro da IA", result.message, ok = false)
                addJarvisMessage("A IA (${provider.displayName}) retornou erro: ${result.message}\n" +
                    "Confere a chave/modelo na aba Central.")
            }
        }
    }

    private fun noAiMessage(): String =
        "Ainda não tenho IA conectada, então não consigo conversar sobre isso de verdade — " +
            "e não vou fingir resposta.\n\n" +
            "Caminho grátis (R$ 0): aba Central de Inteligência > Google Gemini > pega a chave grátis " +
            "em aistudio.google.com > cola aqui > Testar conexão.\n\n" +
            "Enquanto isso, comandos locais funcionam: \"abre o WhatsApp\", \"pesquisa ...\", " +
            "\"me lembra em 10 minutos de...\", \"que horas são\". Pede \"ajuda\" pra lista completa."

    private suspend fun research(query: String) {
        val provider = ai.connectedProviders().let { connected ->
            connected.firstOrNull { it == ai.primary() } ?: connected.firstOrNull()
        }
        if (provider != null) {
            _state.value = JarvisState.PESQUISANDO
            val prompt = systemPrompt(
                "\nModo PESQUISAR: responda com análise organizada, compare opções quando fizer sentido, " +
                    "use tabela se ajudar e cite as fontes/links que você realmente conhece. " +
                    "Se você não tem navegação ao vivo nesta chamada, diga isso claramente em vez de inventar fonte."
            )
            chatWith(provider, query, prompt)
        } else {
            _state.value = JarvisState.PESQUISANDO
            addJarvisMessage(webSearchReply(query))
        }
    }

    private suspend fun webSearchReply(query: String): String {
        TaskService.start(context, "Pesquisando: $query")
        log("Pesquisa web", query)
        return when (val r = withContext(Dispatchers.IO) { WebSearch.search(query) }) {
            is WebSearchResult.Ok -> {
                log("Resultados", "${r.results.size} fontes encontradas")
                buildString {
                    append("Pesquisei \"$query\" na web. Fontes reais:\n")
                    r.results.forEachIndexed { i, res ->
                        append("\n${i + 1}. ${res.title}\n${res.url}")
                        if (res.snippet.isNotBlank()) append("\n${res.snippet}")
                        append("\n")
                    }
                    append("\nResumo honesto: isso é o que as fontes dizem acima — sem IA conectada eu não " +
                        "sintetizo além dos trechos. Conecta o Gemini grátis na Central pra análise completa, " +
                        "ou pede \"lê a página <link>\" pra eu ler uma fonte.")
                }
            }
            is WebSearchResult.Error -> {
                log("Pesquisa falhou", r.message, ok = false)
                "A pesquisa web falhou: ${r.message}\n" +
                    "Posso abrir no navegador: fala \"pesquisa no google $query\" — ou toca em Ferramentas. " +
                    "Na verdade, vou abrir pra ti agora se tu confirmar: escreve \"abre google.com\"."
            }
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) { DeviceTools.installedApps(context) }
        }
    }

    fun openAppFromList(app: InstalledApp) {
        val ok = DeviceTools.openApp(context, app)
        log("Abrir app", "${app.label}: ${if (ok) "aberto" else "falhou"}", ok = ok)
        if (!ok) addJarvisMessage("Não consegui abrir ${app.label}.", speak = false)
    }

    fun refreshScreen() {
        val service = JarvisAccessibilityService.instance
        _screenElements.value = service?.readScreen() ?: emptyList()
    }

    // ------------------------------------------------------------------ mensagens/log

    private fun addUserMessage(text: String) {
        _messages.value = _messages.value + ChatMessage(true, text)
        store.saveHistory(_messages.value)
    }

    fun addJarvisMessage(text: String, speak: Boolean = true) {
        _messages.value = _messages.value + ChatMessage(false, text)
        store.saveHistory(_messages.value)
        if (speak && store.ttsEnabled) {
            voice.speak(text, store.ttsRate)
        }
    }

    internal fun log(step: String, detail: String, ok: Boolean = true) {
        _taskLog.value = (_taskLog.value + TaskLogEntry(step, detail, ok)).takeLast(80)
    }
}
