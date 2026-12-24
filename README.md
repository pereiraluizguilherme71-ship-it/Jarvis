# Jarvis para Android

Assistente pessoal autônomo em português (Brasil), nativo em Kotlin + Jetpack Compose,
feito pra rodar leve num Galaxy A14, sem root e com orçamento R$ 0.

O app Android é o **controle remoto do Jarvis Cloud** (a sala de trabalho na nuvem,
repositório irmão `Jarvis-Cloud`) **+ o controle do celular** (apps, tela, voz, lembretes).

## O que funciona de verdade (v0.3.0)

### Conversa, voz e interface
- Interface escura própria, com estado real na tela: Aguardando, Ouvindo, Processando,
  Planejando, Pesquisando, Executando, Aguardando autorização, Finalizando, Erro.
- 3 modos: **Conversar**, **Pesquisar** e **Executar**.
- Histórico de conversa persistido no aparelho (sobrevive fechar o app), com botão limpar
  (pede confirmação).
- Voz pt-BR: tocar em **FALAR**, falar, ele responde falando (liga/desliga e velocidade
  nas Configurações). Resultados parciais aparecem enquanto você fala.
- Botão **PARAR**: cancela de verdade a tarefa, a fala e o reconhecimento.

### Central de Inteligência (multi-IA)
- Provedores: **Google Gemini** (grátis), **OpenAI**, **Anthropic Claude**, **OpenRouter**
  (tem modelos `:free`), **endpoint compatível com OpenAI** customizado e **Jarvis Cloud**
  (URL do servidor + token; `GET /health` pra testar, `POST /chat` pra conversar).
- Chaves/tokens **cifrados com Android Keystore (AES-GCM)** — nunca texto puro, nunca no GitHub.
- Escolher provedor principal, modelo editável por provedor e **Testar conexão** com
  chamada real e erro honesto.
- **Cooperação entre IAs**: com 2 chaves, o botão "Pedir revisão a outra IA" manda a última
  resposta pra outro provedor revisar.
- Sem chave: o Jarvis diz claramente que a IA não está conectada (não finge resposta) e os
  comandos locais continuam funcionando.

### Ferramentas locais (modo Executar e também no Conversar)
- Abrir **qualquer app instalado pelo nome falado** ("abre o WhatsApp", "abre o Mercado Livre")
  + lista de apps com busca na aba Ferramentas.
- Pesquisar na web, abrir site/URL, hora, data, bateria, abrir configurações
  (geral, acessibilidade, Wi-Fi, Bluetooth, apps).
- **Lembrete real**: "me lembra em 10 minutos de beber água", "amanhã às 9:30 de..."
  (WorkManager + notificação).
- **Memória persistente editável**: "lembra que eu moro na Ceilândia"; ver/editar/excluir
  na aba Memória (excluir pede confirmação). A memória entra no contexto da IA.

### Pesquisa web sem chave
- Busca real via DuckDuckGo HTML, com títulos, links clicáveis e trechos das fontes.
  Sem IA, o resumo é só o que as fontes dizem — nada inventado. Se bloquear, erro honesto.
- Ler página: cola um link ou "lê a página g1.com.br" e ele mostra o texto lido da página.

### Controle de tela (Accessibility Service)
- Com a permissão que **você ativa manualmente**: "lê a tela", "clica em Pesquisar",
  "rola pra baixo/cima", "volta", "tela inicial", "digita oi".
- **Trava de segurança**: clicar em enviar/pagar/comprar/excluir/publicar sempre pede
  confirmação dentro do Jarvis antes.
- No WhatsApp, ele só enxerga **o que está visível na tela** com o app aberto — não lê
  conversas fechadas nem contorna senha/biometria.

### Modo Executar com IA (agente)
- Com IA conectada, você pede o objetivo e ela planeja em passos usando as ferramentas
  acima (abrir app, ler tela, clicar, rolar, digitar, pesquisar), vendo o resultado real
  de cada passo. Máximo 5 passos por tarefa, tudo no painel de tarefa, PARAR cancela.

### Segundo plano
- Tarefa longa (IA/pesquisa) roda com **Foreground Service**: notificação visível com
  botão Parar, mesmo saindo do app. Estado da última tarefa fica salvo pra consultar.

### MCP (Model Context Protocol)
- Cadastrar servidor MCP remoto por URL (Streamable HTTP / JSON-RPC 2.0), descobrir
  ferramentas (`tools/list`) e executar manualmente com parâmetros JSON (`tools/call`),
  com resultado/erro real na tela.

## Limitações honestas (não é simulação, é o que ainda não existe)
- **Palavra de ativação contínua ("Jarvis" sem tocar) ainda NÃO existe.** Escuta permanente
  gasta muita bateria no A14 e precisa de fase própria. Hoje: tocar em FALAR e falar.
- **Segundo plano tem limites do Android/Samsung**: o sistema pode matar o processo por
  bateria; tarefa que mexe na tela precisa da tela ligada e desbloqueada. Não é ilimitado.
- **WhatsApp**: só o que estiver visível na tela, com acessibilidade ativa. Sem leitura de
  conversas fechadas, sem envio automático sem confirmação.
- **Jarvis Cloud**: se o servidor ainda não estiver no ar, o teste de conexão mostra o erro
  real de conexão. O app já fala o protocolo (`/health`, `/chat` com Bearer).
- **MCP**: cliente básico. Servidor que exigir login OAuth/sessão complexa vai retornar
  erro honesto em vez de funcionar.
- Persistência atual é SharedPreferences + JSON (leve); Room fica pra fase futura.
- Sem IA conectada, conversa livre não funciona — só comandos locais e pesquisa web.

## Como instalar o APK (pelo celular)
1. No GitHub, abre o repositório **Jarvis** > aba **Actions**.
2. Entra na execução mais recente com ✓ verde ("Build Jarvis APK").
3. Baixa o artefato **Jarvis-debug-apk** e descompacta (vem um `app-debug.apk`).
4. Toca no APK pra instalar. Se o Android bloquear, libera "instalar apps desconhecidos"
   pro navegador/arquivos que você usou — é o APK de debug do teu próprio projeto.
5. Abre o Jarvis e aceita a permissão de **notificações** quando pedir.

## Permissões passo a passo
- **Microfone**: toca em FALAR e aceita. Sem isso, só texto.
- **Notificações**: aceita na primeira abertura (lembretes + tarefa em segundo plano).
- **Acessibilidade** (controle de tela): aba Ferramentas > "Abrir acessibilidade" >
  Apps instalados > **Jarvis — controle de tela** > ativar. O Android vai avisar que o
  serviço pode ver a tela — é exatamente pra isso, e só age quando você pede.
- **Bateria Samsung** (recomendado): Configurações > Apps > Jarvis > Bateria >
  **Sem restrições**, pra lembrete/tarefa não serem mortos.

## Conectar a IA grátis (Gemini, R$ 0)
1. No navegador, entra em **aistudio.google.com** com tua conta Google.
2. Toca em **Get API key** > criar chave (grátis).
3. No Jarvis: aba **Central** > **Google Gemini** > cola a chave > **Salvar** >
   **Testar conexão**. Deu "OK", já pode conversar e usar o modo Executar.

## Jarvis Cloud
Na aba Central, provedor **Jarvis Cloud**: cola a URL do servidor (ex.:
`https://jarvis-cloud.onrender.com`) e o token de acesso, salva e testa.
Protocolo: `GET /health` e `POST /chat` com `{message, mode, history}` →
`{reply}`, header `Authorization: Bearer <token>`. O servidor é o repositório
irmão **Jarvis-Cloud** (sala de trabalho na nuvem: agente, workspace, pesquisa,
arquivos, código, multi-IA, MCP, tarefas em segundo plano).

## Exemplos de comandos
- "Jarvis, abre o WhatsApp"
- "pesquisa casas pra alugar em Jequié"
- "procura emprego em Ceilândia" (modo Pesquisar)
- "me lembra em 10 minutos de beber água"
- "lembra que eu moro na Ceilândia, DF"
- "lê a tela" / "clica em Pesquisar" / "rola pra baixo" / "volta" / "digita oi"
- "como tá a bateria" / "que horas são" / "ajuda"

## Desenvolvimento
- Kotlin 2.0.21, AGP 8.7.3, Compose BOM 2024.12.01, minSdk 26, targetSdk 35.
- Módulo único `:app`, pacotes: `ui` (telas), `core` (estado, parser, orquestrador),
  `ai` (provedores + MCP), `voice`, `tools`, `data` (persistência + chaves cifradas),
  `accessibility`, `service` (segundo plano).
- Sem Retrofit/OkHttp/Room/nav-compose de propósito: app leve pro A14.
- Testes unitários do parser em `app/src/test`; o GitHub Actions roda
  `testDebugUnitTest` + `assembleDebug` a cada push na `main` e publica o APK.
- Nenhuma chave/segredo no código — `.gitignore` bloqueia keystore e `.env`.

## Roadmap
- Fase 2 completa: seleção automática de modelo por tarefa, limites/custos na Central.
- Fase 3 completa: sequências de ações mais longas, leitura de tela mais inteligente.
- Fase 4 completa: agente com mais passos, verificação e recuperação de erro.
- Fase 5 completa: retomada de tarefa interrompida, compatibilidade Samsung fina.
- Fase 6: palavra de ativação, arquivos do celular, pesquisa avançada com relatório,
  mais servidores MCP, Room.
