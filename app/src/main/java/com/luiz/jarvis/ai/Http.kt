package com.luiz.jarvis.ai

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class HttpResult(val code: Int, val body: String, val headers: Map<String, List<String>>)

/** HTTP mínimo com HttpURLConnection — sem Retrofit/OkHttp, pra manter o app leve. */
object Http {

    fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutMs: Int = 60_000
    ): HttpResult {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""
            @Suppress("UNCHECKED_CAST")
            val headers = conn.headerFields.filterKeys { it != null } as Map<String, List<String>>
            return HttpResult(code, text, headers)
        } finally {
            conn.disconnect()
        }
    }

    /** Mensagem de erro honesta a partir da resposta HTTP. */
    fun errorMessage(result: HttpResult): String {
        val snippet = result.body.replace(Regex("\\s+"), " ").take(300)
        return "HTTP ${result.code}" + if (snippet.isNotBlank()) ": $snippet" else ""
    }
}
