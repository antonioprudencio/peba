<p align="center">
  <img src="docs/icon.png" width="112" alt="Ícone do Peba: um tatu-peba">
</p>

<h1 align="center">Peba</h1>
<p align="center"><b>Baixador de vídeos para Android</b><br>
Vídeos, áudios, playlists e canais inteiros — direto para a pasta <code>Download/Peba</code>.<br>
<sub>Desenvolvido com a ajuda do Claude Code (Claude Opus 5.5)</sub></p>

<p align="center">
  <a href="https://github.com/antonioprudencio/peba/releases/latest/download/peba-arm64-v8a.apk"><b>⬇️ Baixar o APK (v1.2, 70 MB)</b></a>
</p>

---

## Download

| Arquivo | Versão | Tamanho | Requisitos |
|---|---|---|---|
| [**peba-arm64-v8a.apk**](https://github.com/antonioprudencio/peba/releases/latest/download/peba-arm64-v8a.apk) | 1.2 | 70 MB | Android 10 ou mais novo, processador 64 bits (ARM64) |

O link baixa sempre a versão mais recente, publicada na página de [Releases](https://github.com/antonioprudencio/peba/releases) do GitHub.
Versões anteriores também ficam disponíveis lá.

SHA-256 (para conferir se o arquivo veio inteiro):
```
3cf307b9121cdd45dbe1d6390f88be36cf7a629efdb006cca3803b6694de45f2
```

### Como instalar

1. Baixe o APK no celular.
2. Abra o arquivo. Se o Android pedir, permita **"Instalar apps desconhecidos"** para o navegador ou o app de arquivos.
3. Toque em **Instalar**. Se o Play Protect avisar que o app não é conhecido, toque em **Instalar assim mesmo** —
   o aviso aparece porque o Peba não vem da Play Store.

> Serve para praticamente todos os celulares lançados de 2019 em diante (ARM64). Para celulares antigos de 32 bits,
> veja [Gerar o APK](#gerar-o-apk) (`armeabi-v7a`).

---

## O que o Peba faz

- **Vídeo ou só áudio** — escolha a resolução (do 144p ao 4K, conforme o vídeo) ou só o áudio em **MP3** ou **M4A**.
- **Playlists e canais** — cole o link de uma playlist ou de um canal do YouTube (`youtube.com/@nome`)
  e **escolha quais vídeos baixar**: filtro por nome, "selecionar todos" e uma qualidade para todos.
  Os vídeos vão para uma **pasta com o nome da playlist** (ou do canal): `Download/Peba/<nome>/`.
- **Compartilhar → Baixar com Peba** — no YouTube (ou em qualquer app), toque em Compartilhar e escolha o Peba.
- **Download automático** — marque "Baixar automaticamente" e, ao buscar um vídeo, ele já entra na fila
  com a qualidade padrão (definida em Configurações › Padrões de download).
- **Cancelar busca** — playlist ou canal grande demorando? Durante a busca, o botão Buscar vira **Cancelar busca**.
- **Fila de downloads** — vários vídeos na fila; até 3 ao mesmo tempo; cada item tem o seu ✕ para cancelar.
- **Em segundo plano** — pode fechar o app: o download continua, com progresso na notificação.
- **Arquivos em `Download/Peba`** — aparecem no app Arquivos, na galeria e no player.
- **Histórico** — abra, compartilhe, baixe de novo ou apague o que já baixou; **Limpar histórico** (menu ⋮)
  esvazia a lista de uma vez, com a opção de apagar também os arquivos.
- **Sempre atualizado** — o motor de download (yt-dlp) se atualiza sozinho uma vez por dia,
  porque os sites mudam com frequência.
- **Mensagens claras** — sem internet, vídeo privado, vídeo removido, bloqueado no país… o app diz o que aconteceu.

Funciona com YouTube e com os [mais de mil sites suportados pelo yt-dlp](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).

## Telas

| Canal do YouTube | Escolher vídeos | Fila de downloads |
|:---:|:---:|:---:|
| <img src="docs/screenshots/1-canal.png" width="240"> | <img src="docs/screenshots/2-escolher-videos.png" width="240"> | <img src="docs/screenshots/3-fila.png" width="240"> |
| **Histórico** | **Configurações** | **Sobre** |
| <img src="docs/screenshots/4-historico.png" width="240"> | <img src="docs/screenshots/5-configuracoes.png" width="240"> | <img src="docs/screenshots/6-sobre.png" width="240"> |

## Como usar

1. Cole o link de um **vídeo**, **playlist** ou **canal** e toque em **Buscar**.
2. **Vídeo:** escolha a qualidade e toque em **Baixar**.
   **Playlist/canal:** toque em **Escolher vídeos**, marque os que quiser e toque em **Baixar N vídeos**.
3. Acompanhe na fila (ou na notificação). Pronto: os arquivos ficam em `Download/Peba`
   (vídeos de playlist/canal ficam numa subpasta com o nome dela).

Em **Configurações** (⚙️) › **Padrões de download** dá para definir a qualidade padrão e ligar o download
automático (também dá para ligar pela caixa "Baixar automaticamente" da tela principal). Ali também ficam
quantos downloads rodam ao mesmo tempo e o botão para atualizar o yt-dlp na hora.

## Use com responsabilidade

Baixe apenas conteúdos que você tem direito de baixar: vídeos próprios, de domínio público ou com licença que
permita. Respeite os direitos autorais e os termos de uso de cada site.

---

## Para desenvolvedores

App nativo em **Kotlin**, com **Activities e layouts XML** (ViewBinding) — escolhido para facilitar a manutenção.

| Parte | Tecnologia |
|---|---|
| Motor de download | [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (yt-dlp + Python + FFmpeg embutidos) |
| Telas | Activities + XML + ViewBinding, `ViewModel` + `StateFlow` |
| Download em segundo plano | Foreground Service com fila |
| Arquivos | MediaStore (`Download/Peba`, sem permissão de armazenamento) |
| Histórico | Room |
| Configurações | AndroidX Preference |
| Miniaturas | Coil |

O código fica em `app/src/main/java/com/tech/peba/`, dividido em `download/` (motor, fila e serviço),
`storage/`, `history/`, `settings/` e `ui/` (uma pasta por tela). Regra principal do código: **a Activity não chama a biblioteca diretamente** —
Activity → ViewModel → `DownloadService`/`YoutubeDlManager`.

### Compilar e rodar

Requisitos: Android Studio (com o JDK que vem junto) e Android SDK 37.

```bash
./gradlew :app:assembleDebug
```

Se rodar pelo terminal no macOS sem Java instalado, use o JDK do Android Studio:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### Gerar o APK

```bash
./gradlew :app:assembleRelease
```

Gera um APK por arquitetura em `app/build/outputs/apk/release/` (um APK com todas passaria de 200 MB):

| APK | Para |
|---|---|
| `app-arm64-v8a-release.apk` | celulares atuais (é o que vai para a Release) |
| `app-armeabi-v7a-release.apk` | celulares antigos de 32 bits |
| `app-x86_64-release.apk` | emuladores x86_64 |

Para publicar uma versão nova:

1. Aumente `versionCode`/`versionName` em `app/build.gradle.kts` e gere o APK.
2. No GitHub, crie uma Release (Releases › **Draft a new release**) com a tag `v<versão>` (ex.: `v1.2`).
3. Anexe o `app-arm64-v8a-release.apk` **renomeado para `peba-arm64-v8a.apk`** — sempre esse nome,
   para o link de download deste README continuar funcionando.
4. Atualize a versão e o SHA-256 neste README.

A pasta `apk/` é ignorada pelo git: use-a só para guardar o APK localmente antes de anexar na Release.

> O APK de release é assinado com a **chave de debug** (bom para instalar direto). Para publicar numa loja,
> crie uma chave própria e **não** a coloque no repositório. Atualizações só instalam por cima se forem
> assinadas com a mesma chave.

## Créditos

Este app foi desenvolvido com a ajuda do **[Claude Code](https://claude.com/claude-code)**, usando o modelo
**Claude Opus 5.5**, da Anthropic.

## Licença

O Peba usa a biblioteca **youtubedl-android, licenciada sob GPL-3.0**. Por isso, quem distribuir o app precisa
disponibilizar o código-fonte sob uma licença compatível com a GPL-3.0.
Outros componentes: yt-dlp (Unlicense), FFmpeg (LGPL/GPL), Python (PSF), AndroidX, Material, Room, Coil e
Kotlin (Apache 2.0). A lista também aparece no app, em Configurações › Sobre o Peba.
