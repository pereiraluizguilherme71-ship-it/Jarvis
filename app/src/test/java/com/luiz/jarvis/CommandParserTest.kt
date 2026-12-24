package com.luiz.jarvis

import com.luiz.jarvis.core.Command
import com.luiz.jarvis.core.CommandParser
import com.luiz.jarvis.core.TextNorm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun `remove vocativo Jarvis do comeco`() {
        assertEquals("pesquisa casas em Jequié", TextNorm.stripWakeWord("Jarvis, pesquisa casas em Jequié"))
        assertEquals("abre o WhatsApp", TextNorm.stripWakeWord("Jarvis abre o WhatsApp"))
    }

    @Test
    fun `normaliza acentos e caixa`() {
        assertEquals("configuracoes de acessibilidade",
            TextNorm.normalize("Configurações de Acessibilidade!"))
        assertEquals("amanha as 9", TextNorm.normalize("Amanhã às 9"))
    }

    @Test
    fun `abre qualquer app pelo nome`() {
        assertEquals(Command.OpenApp("whatsapp"), CommandParser.parse("Jarvis, abre o WhatsApp"))
        assertEquals(Command.OpenApp("mercado livre"), CommandParser.parse("abrir Mercado Livre"))
        assertEquals(Command.OpenApp("roblox"), CommandParser.parse("entra no Roblox"))
    }

    @Test
    fun `pesquisa web com e sem vocativo`() {
        assertEquals(Command.WebSearch("casas para alugar em jequie"),
            CommandParser.parse("Jarvis, pesquise casas para alugar em Jequié"))
        assertEquals(Command.WebSearch("emprego em ceilandia"),
            CommandParser.parse("procura emprego em Ceilândia"))
    }

    @Test
    fun `hora data bateria`() {
        assertEquals(Command.Time, CommandParser.parse("que horas são?"))
        assertEquals(Command.Date, CommandParser.parse("que dia é hoje"))
        assertEquals(Command.Battery, CommandParser.parse("como tá a bateria"))
    }

    @Test
    fun `configuracoes especificas`() {
        assertEquals(Command.OpenSettings("acessibilidade"),
            CommandParser.parse("abre as configurações de acessibilidade"))
        assertEquals(Command.OpenSettings("wifi"), CommandParser.parse("abre o wifi"))
        assertEquals(Command.OpenSettings("geral"), CommandParser.parse("abre as configurações"))
    }

    @Test
    fun `lembrete em minutos e horas`() {
        val a = CommandParser.parse("me lembra em 10 minutos de beber água") as Command.Reminder
        assertEquals(10L, a.delayMinutes)
        assertTrue(a.text.contains("beber"))
        val b = CommandParser.parse("Jarvis, me lembra daqui a 2 horas de estudar") as Command.Reminder
        assertEquals(120L, b.delayMinutes)
    }

    @Test
    fun `lembrete amanha com hora`() {
        val r = CommandParser.parse("me lembra amanhã às 9:30 de ligar pro cliente") as Command.Reminder
        assertEquals(9, r.hour)
        assertEquals(30, r.minute)
        assertTrue(r.tomorrow)
        assertTrue(r.text.contains("ligar"))
    }

    @Test
    fun `memoria guarda fato com texto original`() {
        val r = CommandParser.parse("lembra que eu moro na Ceilândia") as Command.Remember
        assertEquals("eu moro na Ceilândia", r.fact)
    }

    @Test
    fun `controle de tela`() {
        assertEquals(Command.ReadScreen, CommandParser.parse("lê a tela"))
        assertEquals(Command.ClickText("pesquisar"), CommandParser.parse("clica em Pesquisar"))
        assertEquals(Command.Scroll(true), CommandParser.parse("rola pra baixo"))
        assertEquals(Command.Scroll(false), CommandParser.parse("rola pra cima"))
        assertEquals(Command.GlobalAction("voltar"), CommandParser.parse("volta"))
        assertEquals(Command.GlobalAction("inicio"), CommandParser.parse("tela inicial"))
        val type = CommandParser.parse("digita oi, tudo bem?") as Command.TypeText
        assertEquals("oi, tudo bem", type.text)
    }

    @Test
    fun `url abre ou le pagina`() {
        assertEquals(Command.OpenUrl("youtube.com"), CommandParser.parse("abre youtube.com"))
        assertEquals(Command.ReadPage("g1.com.br"), CommandParser.parse("lê a página g1.com.br"))
        assertEquals(Command.ReadPage("https://exemplo.com/noticia"),
            CommandParser.parse("https://exemplo.com/noticia"))
    }

    @Test
    fun `conversa livre nao vira comando`() {
        val c = CommandParser.parse("me conta uma piada sobre programador")
        assertTrue(c is Command.Chat)
    }

    @Test
    fun `clique sensivel exige confirmacao`() {
        assertTrue(CommandParser.isSensitiveClick("Enviar"))
        assertTrue(CommandParser.isSensitiveClick("Pagar agora"))
        assertTrue(CommandParser.isSensitiveClick("Excluir conta"))
        assertFalse(CommandParser.isSensitiveClick("Pesquisar"))
        assertFalse(CommandParser.isSensitiveClick("Ver mais"))
    }

    @Test
    fun `match de app tolera acento e erro de voz`() {
        assertEquals(100, TextNorm.matchScore("whatsapp", "WhatsApp"))
        assertTrue(TextNorm.matchScore("mercado livre", "Mercado Livre") >= 90)
        assertTrue(TextNorm.matchScore("configuracoes", "Configurações") >= 90)
        assertEquals(0, TextNorm.matchScore("xyzabc", "WhatsApp"))
    }
}
