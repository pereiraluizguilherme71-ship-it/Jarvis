package com.luiz.jarvis.core

import java.text.Normalizer

/** Normalização de texto pt-BR: minúsculas, sem acento, espaços simples. */
object TextNorm {

    fun normalize(text: String): String {
        val semAcento = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return semAcento
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Remove o vocativo "Jarvis," do começo e pontuação das pontas. */
    fun stripWakeWord(text: String): String {
        var t = text.trim()
        t = t.replace(Regex("^(?i)jarvis\\b[\\s,.:;!\\-]*"), "")
        return t.trim().trimEnd('.', '!', '?').trim()
    }

    /** Pontuação de semelhança simples entre nome falado e nome do app. */
    fun matchScore(spoken: String, candidate: String): Int {
        val a = normalize(spoken)
        val b = normalize(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0
        if (a == b) return 100
        if (b.startsWith(a)) return 90
        if (a.startsWith(b)) return 85
        if (b.contains(a)) return 75
        if (a.contains(b)) return 70
        val aw = a.split(" ").toSet()
        val bw = b.split(" ").toSet()
        val common = aw.intersect(bw).size
        if (common > 0) return 40 + common * 10
        // tolera erro de reconhecimento de voz: prefixo comum longo
        var prefix = 0
        while (prefix < minOf(a.length, b.length) && a[prefix] == b[prefix]) prefix++
        return if (prefix >= 4) 30 + prefix else 0
    }
}
