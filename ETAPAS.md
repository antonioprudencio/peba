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
| Junção áudio+vídeo | módulo `ffmpeg` da mesma biblioteca | Necessário para qualidades altas, que vêm em faixas separadas |

> O youtube-dl original está praticamente parado e quebra com frequência no YouTube.
> A biblioteca usa o **yt-dlp**, que aceita as mesmas opções (`-f`, `-o`, …).
> Ou seja: tudo que você conhece do youtube-dl funciona igual.

## Organização do código

```
com.tech.peba
├── PebaApp.kt                  Application (ponto de entrada do processo)
├── download/
│   ├── YoutubeDlManager.kt     Única classe que conversa com a biblioteca youtube-dl
│   └── VideoDetails.kt         Dados do vídeo e opções de download (modelos do app)
└── ui/
    └── main/
        ├── MainActivity.kt     Só desenha a tela e repassa cliques
        ├── MainViewModel.kt    Regras da tela (validar URL, iniciar download)
        └── MainUiState.kt      Estados possíveis da tela
```

Regra simples: **Activity não chama a biblioteca diretamente**. Activity → ViewModel → Manager.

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

## Etapa 3 — Download em segundo plano + compartilhar
- [ ] `DownloadService` (Foreground Service) com notificação de progresso
- [ ] Download continua com o app fechado
- [ ] Receber links pelo menu **Compartilhar** de outros apps (`ACTION_SEND` → `MainActivity`)
- [ ] Permissão de notificação (Android 13+)

## Etapa 4 — Salvar na Galeria/Downloads + histórico
- [ ] Copiar o arquivo final para `Downloads/Peba` público via `MediaStore`
- [ ] Banco **Room** com histórico (título, data, caminho, status)
- [ ] `HistoricoActivity` com `RecyclerView`: abrir, compartilhar, apagar

## Etapa 5 — Configurações e manutenção
- [ ] `ConfiguracoesActivity` (PreferenceFragment): qualidade padrão, formato padrão
- [ ] Botão **Atualizar yt-dlp** (`YoutubeDL.updateYoutubeDL`) — sites mudam e o motor precisa de atualização
- [ ] Fila com vários downloads simultâneos

## Etapa 6 — Acabamento e publicação
- [ ] Mensagens de erro amigáveis (sem internet, link inválido, vídeo privado)
- [ ] Testes unitários do ViewModel e testes de tela (Espresso)
- [ ] Build de release com R8 e APK dividido por arquitetura (`splits.abi`) para reduzir tamanho
- [ ] Ícone, nome e tela de "Sobre"
