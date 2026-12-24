package com.luiz.jarvis.tools

import com.luiz.jarvis.ai.Http
import java.net.URLDecoder
import java.net.URLEncoder

data class WebResult(val title: String, val url: String, val snippet: String)

sealed class WebSearchResult {
    data class Ok(val results: List<WebResult>) : WebSearchResult()
    data class Error(val message: String) : WebSearchResult()
}

/**
 * Pesquisa web real sem chave, via DuckDuckGo HTML.
 * Mostra títulos/links/trechos de verdade — nada inventado.
 * Se o DDG bloquear, o erro é honesto e o app oferece abrir no navegador.
 * Chamar fora da thread principal.
 */
object WebSearch {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-A145M) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    fun search(query: String, maxResults: Int = 6): WebSearchResult {
        return try {
            val url = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8")
            val r = Http.request("GET", url, mapOf("User-Agent" to USER_AGENT), timeoutMs = 30_000)
            if (r.code !in 200..299) {
                return WebSearchResult.Error("DuckDuckGo respondeu HTTP ${r.code}.")
            }
            val results = parseDuckDuckGo(r.body).take(maxResults)
            if (results.isEmpty()) {
                WebSearchResult.Error("Nenhum resultado encontrado (ou o DuckDuckGo bloqueou a busca).")
            } else WebSearchResult.Ok(results)
        } catch (e: Exception) {
            WebSearchResult.Error("Falha na pesquisa: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun parseDuckDuckGo(html: String): List<WebResult> {
        val results = mutableListOf<WebResult>()
        // cada resultado: <a class="result__a" href="...">título</a> ... <a class="result__snippet">trecho</a>
        val linkRegex = Regex(
            """<a[^>]+class="result__a"[^>]+href="([^"]+)"[^>]*>(.*?)</a>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val snippetRegex = Regex(
            """<a[^>]+class="result__snippet"[^>]*>(.*?)</a>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val snippets = snippetRegex.findAll(html).map { stripTags(it.groupValues[1]) }.toList()
        linkRegex.findAll(html).forEachIndexed { index, match ->
            val rawUrl = decodeHtml(match.groupValues[1])
            val title = stripTags(match.groupValues[2])
            val url = extractRealUrl(rawUrl)
            if (title.isNotBlank() && url.startsWith("http")) {
                results.add(WebResult(title, url, snippets.getOrElse(index) { "" }))
            }
        }
        return results
    }

    /** Links do DDG vêm como //duckduckgo.com/l/?uddg=<url codificada> */
    private fun extractRealUrl(raw: String): String {
        val uddg = Regex("[?&]uddg=([^&]+)").find(raw)?.groupValues?.get(1)
        if (uddg != null) {
            return try { URLDecoder.decode(uddg, "UTF-8") } catch (e: Exception) { raw }
        }
        return if (raw.startsWith("//")) "https:$raw" else raw
    }

    /** Lê uma página e devolve o texto principal (sem HTML), truncado. */
    fun readPage(url: String, maxChars: Int = 4000): WebSearchResult {
        val full = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        return try {
            val r = Http.request("GET", full, mapOf("User-Agent" to USER_AGENT), timeoutMs = 30_000)
            if (r.code !in 200..299) return WebSearchResult.Error("A página respondeu HTTP ${r.code}.")
            val text = htmlToText(r.body)
            if (text.length < 80) {
                WebSearchResult.Error("Não consegui extrair texto dessa página (pode ser um app/JS).")
            } else {
                WebSearchResult.Ok(listOf(WebResult(full, full, text.take(maxChars))))
            }
        } catch (e: Exception) {
            WebSearchResult.Error("Falha ao ler a página: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun htmlToText(html: String): String {
        var text = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?is)<noscript.*?</noscript>"), " ")
            .replace(Regex("(?i)</(p|div|li|h[1-6]|tr)>"), "\n")
            .replace(Regex("(?i)<br[^>]*>"), "\n")
        text = stripTags(text)
        return text.lines().map { it.trim() }.filter { it.length > 2 }
            .joinToString("\n").take(8000)
    }

    private fun stripTags(html: String): String =
        decodeHtml(html.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ").trim()

    private fun decodeHtml(s: String): String = s
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'")
        .replace("&nbsp;", " ")
}
