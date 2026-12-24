package com.luiz.jarvis.core

/**
 * Parser de comandos locais — função pura, testável sem Android.
 * O que não casa com nenhum comando vira [Command.Chat] e vai pra IA
 * (ou pra resposta honesta de "IA não conectada").
 */
sealed class Command {
    data class OpenApp(val appName: String) : Command()
    data class WebSearch(val query: String) : Command()
    data class OpenUrl(val url: String) : Command()
    data class ReadPage(val url: String) : Command()
    object Time : Command()
    object Date : Command()
    object Battery : Command()
    data class OpenSettings(val kind: String) : Command() // geral|acessibilidade|wifi|bluetooth|apps
    data class Reminder(
        val delayMinutes: Long?,
        val hour: Int?,
        val minute: Int,
        val tomorrow: Boolean,
        val text: String
    ) : Command()
    data class Remember(val fact: String) : Command()
    object ReadScreen : Command()
    data class ClickText(val text: String) : Command()
    data class Scroll(val down: Boolean) : Command()
    data class GlobalAction(val kind: String) : Command() // voltar|inicio|recentes
    data class TypeText(val text: String) : Command()
    object WhoAmI : Command()
    object Help : Command()
    data class Chat(val text: String) : Command()
}

object CommandParser {

    private val URL_REGEX = Regex("(?i)\\b((https?://)?[a-z0-9-]+\\.(com\\.br|com|net|org|io|app|dev|br)(/\\S*)?)")

    fun parse(raw: String): Command {
        val clean = TextNorm.stripWakeWord(raw)
        if (clean.isEmpty()) return Command.Chat(raw.trim())
        val norm = TextNorm.normalize(clean)

        // --- memória: "lembra que meu nome é Luiz" (mantém o texto original) ---
        Regex("(?i)^(?:lembra|guarda|anota)(?:\\s+que|\\s+disso)?\\s*[:,-]?\\s+(.+)$")
            .find(clean)?.let {
                val fact = it.groupValues[1].trim()
                if (fact.length >= 3 && !norm.startsWith("lembra de ") && !norm.contains("me lembra")) {
                    return Command.Remember(fact)
                }
            }

        // --- lembrete: "me lembra em 10 minutos de beber água" / "amanhã às 9:30 de..." ---
        parseReminder(clean, norm)?.let { return it }

        // --- acessibilidade / controle de tela ---
        if (norm in setOf("le a tela", "ler a tela", "leia a tela", "o que tem na tela",
                "o que esta na tela", "descreve a tela", "descreva a tela")) return Command.ReadScreen
        Regex("^(?:clica|clique|toca|toque|aperta|aperte)(?:\\s+em|\\s+no|\\s+na)?\\s+(.+)$")
            .find(norm)?.let { return Command.ClickText(it.groupValues[1].trim()) }
        if (norm in setOf("rola pra baixo", "rola para baixo", "role pra baixo", "desce a tela",
                "descer a tela", "rola a tela")) return Command.Scroll(down = true)
        if (norm in setOf("rola pra cima", "rola para cima", "role pra cima", "sobe a tela",
                "subir a tela")) return Command.Scroll(down = false)
        if (norm in setOf("volta", "voltar", "volta a tela")) return Command.GlobalAction("voltar")
        if (norm in setOf("inicio", "tela inicial", "vai pra tela inicial", "vai para a tela inicial"))
            return Command.GlobalAction("inicio")
        if (norm in setOf("recentes", "apps recentes", "abre os recentes"))
            return Command.GlobalAction("recentes")
        Regex("(?i)^(?:digita|digite|escreve|escreva)\\s+(.+)$").find(clean)?.let {
            return Command.TypeText(it.groupValues[1].trim())
        }

        // --- configurações do Android ---
        if (norm.contains("configurac") || norm == "ajustes" || norm == "configuracoes") {
            return when {
                norm.contains("acessibilidade") -> Command.OpenSettings("acessibilidade")
                norm.contains("wifi") || norm.contains("wi fi") -> Command.OpenSettings("wifi")
                norm.contains("bluetooth") -> Command.OpenSettings("bluetooth")
                norm.contains("app") || norm.contains("aplicativo") -> Command.OpenSettings("apps")
                else -> Command.OpenSettings("geral")
            }
        }
        if (norm in setOf("abre o wifi", "abre wifi", "abre o bluetooth", "abre bluetooth")) {
            return Command.OpenSettings(if (norm.contains("wifi")) "wifi" else "bluetooth")
        }

        // --- informações do aparelho ---
        if (norm.contains("que horas") || norm == "hora" || norm == "horas" ||
            norm.contains("horario agora")) return Command.Time
        if (norm.contains("que dia") || norm == "data" || norm.contains("data de hoje") ||
            norm.contains("dia de hoje")) return Command.Date
        if (norm.contains("bateria")) return Command.Battery
        if (norm.contains("quem e voce") || norm.contains("seu nome") || norm == "quem e o jarvis")
            return Command.WhoAmI
        if (norm in setOf("ajuda", "o que voce sabe fazer", "o que voce faz", "comandos"))
            return Command.Help

        // --- ler página: "lê essa página youtube.com" / URL colada sozinha ---
        URL_REGEX.find(clean)?.let { m ->
            val url = m.value
            if (norm.startsWith("le ") || norm.startsWith("ler ") || norm.startsWith("leia ") ||
                norm.contains("resume") || norm.contains("resuma")) {
                return Command.ReadPage(url)
            }
            if (norm.startsWith("abre") || norm.startsWith("abrir") || norm.startsWith("entra") ||
                norm.startsWith("acessa") || norm.startsWith("vai para") || norm.startsWith("vai pro")) {
                return Command.OpenUrl(url)
            }
            if (clean.trim().equals(url, ignoreCase = true)) return Command.ReadPage(url)
        }

        // --- pesquisa web ---
        Regex("^(?:pesquisa|pesquise|pesquisar|procura|procure|procurar|busca|busque|buscar|google)\\s+(?:sobre\\s+|por\\s+)?(.+)$")
            .find(norm)?.let { return Command.WebSearch(it.groupValues[1].trim()) }

        // --- abrir app pelo nome ---
        Regex("^(?:abre|abrir|abra|inicia|iniciar|entra no|entra na|vai pro|vai pra|vai para o|vai para a)\\s+(?:o\\s+|a\\s+|os\\s+|as\\s+)?(.+)$")
            .find(norm)?.let {
                val name = it.groupValues[1].trim()
                if (name.isNotEmpty()) return Command.OpenApp(name)
            }

        return Command.Chat(clean)
    }

    private fun parseReminder(clean: String, norm: String): Command.Reminder? {
        val isReminder = norm.contains("me lembra") || norm.contains("me lembre") ||
            norm.startsWith("lembrete") || norm.contains("cria um lembrete") ||
            norm.contains("criar lembrete")
        if (!isReminder) return null

        // texto do lembrete: depois de "de/para/pra" final, senão o resto
        fun extractText(s: String): String {
            val m = Regex("(?i)\\b(?:de|para|pra)\\s+(.+)$").find(s)
            return (m?.groupValues?.get(1) ?: s).trim().ifEmpty { "lembrete" }
        }

        // "em 10 minutos" / "daqui a 2 horas" / "em 1 hora"
        Regex("(?:em|daqui a|daqui)\\s+(\\d+)\\s*(minuto|minutos|min|hora|horas|h)\\b")
            .find(norm)?.let { m ->
                val n = m.groupValues[1].toLong()
                val minutes = if (m.groupValues[2].startsWith("h")) n * 60 else n
                // texto original depois do trecho de tempo
                val after = clean.substringAfterLast(Regex("(?i)(minutos?|horas?|min|h)\\b"))
                return Command.Reminder(minutes, null, 0, false, extractText(after.ifBlank { clean }))
            }

        // "amanhã às 9" / "às 09:30" / "as 9 e meia"
        val tomorrow = norm.contains("amanha")
        // obs.: no texto normalizado "9:30" vira "9 30", por isso o separador aceita espaço
        Regex("(?:as|a)\\s+(\\d{1,2})(?:[:h ]\\s?(\\d{2}))?\\b").find(norm)?.let { m ->
            val hour = m.groupValues[1].toInt()
            if (hour in 0..23) {
                val minute = m.groupValues[2].toIntOrNull() ?: if (norm.contains("e meia")) 30 else 0
                val after = clean.substringAfterLast(Regex("(?i)\\b(?:de|para|pra)\\s+"))
                return Command.Reminder(null, hour, minute, tomorrow,
                    after.trim().ifEmpty { extractText(clean) })
            }
        }
        if (tomorrow) {
            return Command.Reminder(null, 9, 0, true, extractText(clean))
        }
        return null
    }

    /** Palavras que exigem confirmação antes de clicar na tela de outro app. */
    private val SENSITIVE = listOf(
        "enviar", "envia", "pagar", "paga", "comprar", "compra", "excluir", "apagar",
        "deletar", "confirmar compra", "finalizar compra", "transferir", "pix",
        "publicar", "postar", "assinar", "contratar", "aceitar e continuar"
    )

    fun isSensitiveClick(text: String): Boolean {
        val n = TextNorm.normalize(text)
        return SENSITIVE.any { n == it || n.startsWith("$it ") || n.contains(" $it ") }
    }
}

private fun String.substringAfterLast(regex: Regex): String {
    val matches = regex.findAll(this).toList()
    if (matches.isEmpty()) return this
    return substring(matches.last().range.last + 1).trim()
}
