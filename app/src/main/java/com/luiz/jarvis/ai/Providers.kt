package com.luiz.jarvis.ai

/**
 * Provedores de IA da Central de Inteligência.
 * O campo de modelo é editável na tela, então se um nome mudar no provedor
 * o Luiz corrige sem precisar de nova versão do app.
 */
enum class Provider(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val keyHint: String,
    val editableBaseUrl: Boolean = false,
    val isCloud: Boolean = false
) {
    GEMINI(
        "gemini", "Google Gemini", "gemini-2.5-flash",
        "https://generativelanguage.googleapis.com",
        "Chave grátis em aistudio.google.com (Get API key)"
    ),
    OPENAI(
        "openai", "OpenAI (ChatGPT)", "gpt-4o-mini",
        "https://api.openai.com/v1",
        "Chave em platform.openai.com (paga por uso)"
    ),
    CLAUDE(
        "claude", "Anthropic Claude", "claude-sonnet-4-5",
        "https://api.anthropic.com",
        "Chave em console.anthropic.com (paga por uso)"
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", "meta-llama/llama-3.3-70b-instruct:free",
        "https://openrouter.ai/api/v1",
        "Chave em openrouter.ai — tem modelos grátis (:free)"
    ),
    CUSTOM(
        "custom", "Compatível OpenAI (customizado)", "",
        "",
        "URL base + modelo + chave de qualquer API no formato OpenAI",
        editableBaseUrl = true
    ),
    JARVIS_CLOUD(
        "jarvis_cloud", "Jarvis Cloud (sala na nuvem)", "",
        "",
        "URL do servidor Jarvis Cloud + token de acesso",
        editableBaseUrl = true,
        isCloud = true
    );

    companion object {
        fun byId(id: String): Provider = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}
