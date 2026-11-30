# Peba — Plano de desenvolvimento em etapas

**Peba — Baixador de vídeos.** App Android nativo (Kotlin + Views/Activities com XML) para baixar vídeos usando
o motor do **youtube-dl**.

## Decisões técnicas

| Tema | Escolha | Por quê |
|---|---|---|
| Linguagem | Kotlin | Nativo Android |
| UI | Activities + layouts XML + ViewBinding | Fácil de ler e manter por humanos; sem Compose |
| Estado da tela | `ViewModel` + `StateFlow` | A tela sobrevive à rotação sem perder o progresso |
| Motor de download | [`youtubedl-android`](https://github.com/JunkFood02/youtubedl-android) | Empacota Python + **yt-dlp** (fork mantido do youtube-dl, mesma linha de comando) para rodar dentro do app |
| Miniaturas | Coil 3.4 | Carrega imagens da internet em `ImageView` com uma linha (`load(url)`). A 3.5+ exige Kotlin 2.4 |
| Histórico | Room 2.8 + KSP | Banco SQLite com consultas verificadas na compilação; a lista se atualiza sozinha |
| Salvar arquivos | MediaStore (`Download/Peba`) | Aparece no app Arquivos e na galeria sem pedir permissão de armazenamento |
| Android mínimo | 10 (API 29) | É a partir do 10 que o MediaStore salva em Downloads sem permissão |
| Configurações | AndroidX Preference | Tela pronta a partir de um XML; o Android salva os valores sozinho |
| Junção áudio+vídeo | módulo `ffmpeg` da mesma biblioteca | Necessário para qualidades altas, que vêm em faixas separadas |

> O youtube-dl original está praticamente parado e quebra com frequência no YouTube.
> A biblioteca usa o **yt-dlp**, que aceita as mesmas opções (`-f`, `-o`, …).
> Ou seja: tudo que você conhece do youtube-dl funciona igual.

## Organização do código

```
com.tech.peba
├── PebaApp.kt                    Application: cria as dependências e prepara o yt-dlp ao abrir
├── download/
│   ├── YoutubeDlManager.kt       Única classe que conversa com a biblioteca youtube-dl
│   ├── VideoDetails.kt           Modelos: vídeo, playlist/canal (CollectionDetails) e opções de download
│   ├── InfoParser.kt             Lê o JSON do yt-dlp (-J --flat-playlist): vídeo ou lista
│   ├── CollectionCache.kt        Última playlist/canal buscada (entregue à tela de seleção)
│   ├── DownloadService.kt        Serviço em primeiro plano: fila, downloads simultâneos, salvar, histórico
│   ├── DownloadNotifications.kt  Notificação com resumo da fila + aviso de concluído/erro por download
│   └── DownloadTracker.kt        Fila e último resultado, compartilhados entre serviço e telas
├── util/
│   └── Network.kt                isOnline(): há internet?
├── settings/
│   └── AppSettings.kt            Lê as configurações (qualidade padrão, simultâneos, atualização)
├── storage/
│   ├── PublicDownloads.kt        Copia para Download/Peba (MediaStore), apaga, confere se existe
│   └── FileActions.kt            Abrir e compartilhar arquivos com outros apps
├── history/
│   ├── DownloadRecord.kt         Tabela "downloads" (uma linha por download)
│   ├── DownloadRecordDao.kt      Consultas SQL (Room)
│   ├── AppDatabase.kt            Banco de dados (aumente a versão ao mudar tabelas!)
│   └── DownloadHistory.kt        Ponto único para ler/alterar o histórico
└── ui/
    ├── main/
    │   ├── MainActivity.kt       Só desenha a tela, repassa cliques e recebe links compartilhados
    │   ├── MainViewModel.kt      Regras da tela (validar URL, buscar, colocar na fila, cancelar)
    │   ├── MainUiState.kt        Estado da tela
    │   └── QueueAdapter.kt       Desenha a fila de downloads (RecyclerView)
    ├── UiText.kt                 Textos usados em várias telas (nome da qualidade, tempo)
    ├── select/
    │   ├── SelectVideosActivity.kt  Escolher quais vídeos de uma playlist/canal baixar
    │   ├── SelectVideosViewModel.kt Seleção, filtro, qualidade e envio para a fila
    │   └── SelectVideosAdapter.kt   Linha com caixa de seleção, miniatura, título e duração
    ├── settings/
    │   ├── SettingsActivity.kt   Tela de Configurações (barra + fragment)
    │   └── SettingsFragment.kt   Itens de res/xml/preferences.xml, "Atualizar yt-dlp agora" e "Sobre"
    └── about/
        ├── AboutActivity.kt      Tela Sobre: versões, aviso de uso, softwares livres
        └── AboutViewModel.kt     Lê a versão do app e do yt-dlp
    └── history/
        ├── HistoryActivity.kt    Lista do histórico: abrir, compartilhar, baixar de novo, apagar
        ├── HistoryViewModel.kt   Lê o histórico e apaga registros
        └── HistoryAdapter.kt     Desenha cada linha da lista (RecyclerView)
```

Regra simples: **Activity não chama a biblioteca diretamente**.

- Buscar informações: Activity → ViewModel → Manager
- Baixar: Activity → ViewModel → **DownloadService** (fila) → Manager (baixa numa pasta temporária)
  → PublicDownloads (copia para Download/Peba) → DownloadHistory (grava) → DownloadTracker → ViewModel → Activity

---

## Etapa 1 — Base funcionando ✅
- [x] Dependências (`youtubedl-android`, `ffmpeg`, coroutines, lifecycle, ViewBinding)
- [x] Inicialização do youtube-dl/ffmpeg (em segundo plano, uma vez só)
- [x] `MainActivity`: campo de URL, botão **Baixar**, barra de progresso, status
- [x] Download salvo na pasta do app (`Android/data/com.tech.peba/files/Download/peba`)
- [x] Cancelar download

**Como testar:** colar um link, tocar em Baixar, ver o progresso e a mensagem final com o caminho do arquivo.

## Etapa 2 — Informações e escolha de qualidade ✅
- [x] Botão **Buscar** → `YoutubeDL.getInfo(url)` mostra miniatura, título, canal e duração
- [x] Seletor de qualidade com as resoluções que o vídeo realmente tem + "Melhor qualidade"
- [x] Só áudio em MP3 ou M4A usando ffmpeg (`-x --audio-format ...`)
- [x] Resolução no nome do arquivo (`Título (720p).mp4`) para não confundir qualidades diferentes
- [x] Editar o link depois de buscar limpa as informações antigas

**Como testar:** colar um link → Buscar → escolher "Só áudio (MP3)" → Baixar → deve aparecer um `.mp3`.

## Etapa 3 — Download em segundo plano + compartilhar ✅
- [x] `DownloadService` (serviço em primeiro plano, tipo `dataSync`) com notificação de progresso e botão **Cancelar**
- [x] Download continua com o app fechado; ao reabrir, a tela mostra o progresso atual
- [x] Receber links pelo menu **Compartilhar** de outros apps (`ACTION_SEND` → `MainActivity`), mesmo com texto junto
- [x] Permissão de notificação (Android 13+) pedida no primeiro "Baixar"; sem ela o download funciona igual
- [x] Atualização automática do yt-dlp (no máximo 1 vez por dia, ao abrir o app) — adiantada da Etapa 5,
      porque o yt-dlp que vem na biblioteca já estava velho e o YouTube recusava com `HTTP Error 403`
- [x] Mensagem de erro curta (só a linha `ERROR:` do yt-dlp)

**Como testar:** no YouTube, Compartilhar → **Baixar com Peba** → escolher qualidade → Baixar → sair do app
e acompanhar pela notificação; tocar em Cancelar na notificação.

## Etapa 4 — Salvar em Downloads + histórico ✅
- [x] Cada download usa uma pasta temporária própria; o arquivo pronto é copiado para **Download/Peba**
      pelo `MediaStore` e a pasta temporária é apagada (sobras de downloads interrompidos são limpas ao abrir o app)
- [x] Banco **Room** com histórico (título, link, data, arquivo, tamanho, tipo, erro)
- [x] `HistoryActivity` com `RecyclerView`: tocar abre; menu ⋮ com Abrir, Compartilhar, Baixar de novo, Apagar
- [x] Apagar pergunta: "Apagar arquivo" ou "Só tirar da lista"
- [x] Arquivo apagado pelo app Arquivos → aviso "Arquivo não encontrado" com opção de tirar da lista
- [x] Notificação de concluído abre o arquivo; tela principal ganhou botão **Abrir arquivo** e atalho para o histórico
- [x] Downloads com erro também ficam no histórico (com "Baixar de novo")

**Como testar:** baixar um vídeo → conferir em Arquivos › Downloads › Peba → abrir o histórico (ícone de relógio)
→ compartilhar e apagar pelo menu ⋮.

## Etapa 5 — Configurações, atualização e fila ✅
- [x] `SettingsActivity` (Preference): qualidade padrão, downloads simultâneos (1–3), atualização automática
- [x] Qualidade padrão já vem marcada ao Buscar; se o vídeo não tiver a resolução, pega a mais próxima abaixo
- [x] **Atualizar yt-dlp agora** mostra a versão em uso (bloqueado enquanto há downloads, para não quebrá-los)
- [x] Fila no `DownloadService`: vários pedidos, N ao mesmo tempo, o resto espera; pedido repetido é ignorado
- [x] Tela principal mostra a fila (título, qualidade, %, tempo restante) com ✕ para cancelar cada item
- [x] Notificação resume a fila ("Baixando 2 vídeos · 76% · 1 na fila") com **Cancelar tudo**;
      cada download concluído ganha seu próprio aviso

**Como testar:** Configurações → qualidade padrão 360p → Buscar um vídeo (já vem 360p) → colocar 3 qualidades
na fila → ver 2 baixando e 1 "Na fila" → cancelar um no ✕ → o da fila começa.

## Etapa 6 — Acabamento e publicação
- [x] **1. Mensagens de erro amigáveis** — `DownloadError` reconhece o texto do yt-dlp e mostra uma frase
      que diz o que fazer: sem internet, link inválido, site não suportado, vídeo privado, indisponível/removido,
      exige login, bloqueado no país, live não começou, qualidade indisponível, site recusou (403),
      muitas tentativas (429), sem espaço. Erro desconhecido mostra a linha técnica do yt-dlp.
      A internet é verificada antes de buscar (aviso na hora).
- [ ] 2. Testes unitários do ViewModel e testes de tela (Espresso)
- [ ] 3. Build de release com R8 e APK dividido por arquitetura (`splits.abi`) para reduzir tamanho
- [x] **4. Ícone, nome e tela "Sobre"** — ícone adaptativo em vetor com o desenho de um **tatu-peba**
      (casco com faixas, focinho, orelha e patas; versão monocromática para ícones temáticos); nome "Peba"; tela Sobre (Configurações › Sobre o Peba)
      com versões, aviso de uso responsável e lista de softwares livres e licenças.

**Como testar:** colar `https://example.com` → "Este site não é suportado"; desligar Wi-Fi e dados → Buscar
→ "Sem conexão com a internet"; Configurações › Sobre o Peba.

## Etapa 7 — Playlists, canais e seleção de vídeos ✅
- [x] Buscar aceita link de **playlist** (`youtube.com/playlist?list=...`) e de **canal**
      (`youtube.com/@nome`, `/channel/ID`, `/c/nome`, `/user/nome` → baixa a aba `/videos`)
- [x] Uma única chamada `yt-dlp -J --flat-playlist` diz se é vídeo ou lista; listas são rápidas
      (não abre cada vídeo). Ex.: canal com 137 vídeos em ~16 s
- [x] Link de vídeo dentro de playlist (`watch?v=...&list=...`) baixa só o vídeo, com botão
      "ver a playlist inteira"
- [x] Tela **Escolher vídeos**: caixas de seleção, miniatura, duração, filtro por nome,
      "Selecionar todos"/"Limpar seleção" (valem para os vídeos filtrados), qualidade para todos
- [x] Playlists começam com tudo marcado; canais começam vazios (podem ter milhares de vídeos)
- [x] "Baixar N vídeos" coloca todos na fila de uma vez (`DownloadService.enqueueAll`)

**Como testar:** colar `https://www.youtube.com/@BlenderStudio` → Buscar → Escolher vídeos → filtrar "Log"
→ marcar 3 → qualidade 144p → Baixar 3 vídeos → acompanhar na fila.

> ⚠️ **Licença:** a biblioteca `youtubedl-android` é **GPL-3.0**. Para distribuir o app (Play Store, site, etc.),
> o código do Peba também precisa ser publicado sob uma licença compatível com a GPL-3.0.
