package com.tech.peba.download

import android.content.Context
import android.util.Log
import com.tech.peba.settings.AppSettings
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Única classe do app que conversa com a biblioteca youtube-dl (yt-dlp).
 * Se a biblioteca mudar, só este arquivo precisa ser alterado.
 */
class YoutubeDlManager(context: Context, private val settings: AppSettings) {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private var initialized = false

    /**
     * Pasta de trabalho do app. Cada download usa uma subpasta própria enquanto baixa;
     * depois o arquivo pronto vai para Downloads/Peba e a subpasta é apagada.
     */
    private val workRoot: File = File(appContext.getExternalFilesDir(null), "work")

    private val prefs = appContext.getSharedPreferences("youtube_dl", Context.MODE_PRIVATE)

    /**
     * Prepara o Python/yt-dlp e o ffmpeg e, no máximo uma vez por dia, atualiza o yt-dlp.
     * Na primeira execução extrai arquivos e pode levar alguns segundos,
     * por isso roda fora da thread principal.
     */
    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (initialized) return@withLock
            // Primeira vez neste processo: nenhum download está rodando ainda
            deleteAllWorkDirs()
            YoutubeDL.getInstance().init(appContext)
            FFmpeg.getInstance().init(appContext)
            updateIfDue()
            initialized = true
        }
    }

    /**
     * Os sites (principalmente o YouTube) mudam com frequência, e um yt-dlp antigo
     * passa a receber "HTTP Error 403". Por isso baixamos a versão estável mais nova.
     * Sem internet a atualização falha em silêncio e o app usa a versão que já tem.
     */
    private fun updateIfDue() {
        if (!settings.autoUpdateYtDlp) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_UPDATE, 0) < UPDATE_INTERVAL_MS) return
        try {
            update()
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível atualizar o yt-dlp", e)
        }
    }

    /** Baixa o yt-dlp estável mais novo. Retorna true se mudou de versão. */
    private fun update(): Boolean {
        val status = YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel._STABLE)
        prefs.edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
        return status == YoutubeDL.UpdateStatus.DONE
    }

    /**
     * Atualiza o yt-dlp agora (botão da tela de Configurações).
     * Não chame com downloads rodando: o programa é trocado enquanto está em uso.
     * @return true se atualizou; false se já estava na versão mais nova.
     * @throws Exception se não conseguiu (ex.: sem internet).
     */
    suspend fun updateNow(): Boolean = withContext(Dispatchers.IO) {
        ensureInitialized()
        initMutex.withLock { update() }
    }

    /** Versão do yt-dlp em uso (ex.: "2026.11.20"). */
    suspend fun ytDlpVersion(): String? = withContext(Dispatchers.IO) {
        ensureInitialized()
        YoutubeDL.getInstance().versionName(appContext) ?: YoutubeDL.getInstance().version(appContext)
    }

    /** Busca título, duração, miniatura e qualidades disponíveis, sem baixar o vídeo. */
    suspend fun fetchDetails(url: String): VideoDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
        }
        val info = try {
            YoutubeDL.getInstance().getInfo(request)
        } catch (e: YoutubeDLException) {
            throw YoutubeDLException(shortErrorMessage(e.message))
        }
        VideoDetails(
            url = url,
            title = info.title ?: info.fulltitle ?: url,
            uploader = info.uploader,
            durationSeconds = info.duration,
            thumbnailUrl = info.thumbnail,
            options = buildOptions(info),
        )
    }

    /**
     * Baixa a [url] conforme a [option] escolhida, numa pasta de trabalho temporária.
     *
     * @param processId identificador usado para cancelar com [cancel].
     * @param onProgress chamado com o percentual (0–100) e o tempo restante em segundos.
     * @return o arquivo final (vídeo ou áudio). Chame [deleteWorkDir] depois de copiá-lo.
     */
    suspend fun download(
        url: String,
        option: DownloadOption,
        processId: String,
        onProgress: (percent: Float, etaSeconds: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        ensureInitialized()
        val workDir = workDir(processId).apply { mkdirs() }
        val pathFile = File(workDir, FINAL_PATH_FILE)

        val request = YoutubeDLRequest(url).apply {
            // Mesmas opções da linha de comando do youtube-dl
            addOption("-o", "${workDir.absolutePath}/${fileNameTemplate(option)}")
            addOption("--trim-filenames", "150")
            addOption("--no-playlist")
            // Ao terminar (depois de juntar/converter), escreve o caminho do arquivo final
            // (opção com dois argumentos: addOption só aceita um, então usamos addCommands)
            addCommands(listOf("--print-to-file", "after_move:filepath", pathFile.absolutePath))
            applyOption(option)
        }

        try {
            YoutubeDL.getInstance().execute(request, processId) { progress, eta, _ ->
                onProgress(progress, eta)
            }
        } catch (e: YoutubeDLException) {
            throw YoutubeDLException(shortErrorMessage(e.message))
        }
        findFinalFile(workDir, pathFile)
    }

    /** Apaga a pasta de trabalho de um download (terminado, cancelado ou com erro). */
    fun deleteWorkDir(processId: String) {
        workDir(processId).deleteRecursively()
    }

    /** Apaga sobras de downloads interrompidos (ex.: o app foi fechado à força). */
    private fun deleteAllWorkDirs() {
        workRoot.deleteRecursively()
    }

    private fun workDir(processId: String) = File(workRoot, processId)

    /** Lê o caminho anotado pelo yt-dlp; se não houver, pega o maior arquivo da pasta. */
    private fun findFinalFile(workDir: File, pathFile: File): File {
        val printed = pathFile.takeIf { it.exists() }?.readLines()?.lastOrNull { it.isNotBlank() }?.trim()
        printed?.let(::File)?.takeIf { it.exists() }?.let { return it }

        return workDir.listFiles().orEmpty()
            .filter { it.isFile && it.name != FINAL_PATH_FILE && !it.name.endsWith(".part") }
            .maxByOrNull { it.length() }
            ?: throw YoutubeDLException("O download terminou, mas o arquivo não foi encontrado")
    }

    /**
     * O yt-dlp devolve avisos (WARNING) misturados com o erro. Para o usuário,
     * só interessa a linha "ERROR: ...", sem o prefixo.
     */
    private fun shortErrorMessage(raw: String?): String {
        val lines = raw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val error = lines.lastOrNull { it.startsWith("ERROR:") }?.removePrefix("ERROR:")?.trim()
        return error ?: lines.lastOrNull() ?: "Erro desconhecido"
    }

    /** Interrompe o download em andamento com este [processId]. */
    fun cancel(processId: String) {
        YoutubeDL.getInstance().destroyProcessById(processId)
    }

    /**
     * Nome do arquivo. Vídeos levam a resolução no nome ("Título (720p).mp4") para o
     * usuário saber qual qualidade baixou.
     */
    private fun fileNameTemplate(option: DownloadOption): String = when (option) {
        DownloadOption.BestVideo, is DownloadOption.Video -> "%(title)s (%(height)sp).%(ext)s"
        DownloadOption.AudioMp3, DownloadOption.AudioM4a -> "%(title)s.%(ext)s"
    }

    /** Traduz a escolha do usuário para as opções de linha de comando do yt-dlp. */
    private fun YoutubeDLRequest.applyOption(option: DownloadOption) {
        when (option) {
            DownloadOption.BestVideo -> {
                addOption("-f", "bestvideo+bestaudio/best")
                addOption("--merge-output-format", "mp4")
            }
            is DownloadOption.Video -> {
                val h = option.height
                addOption("-f", "bestvideo[height<=$h]+bestaudio/best[height<=$h]")
                addOption("--merge-output-format", "mp4")
            }
            DownloadOption.AudioMp3 -> {
                addOption("-f", "bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "mp3")
            }
            DownloadOption.AudioM4a -> {
                addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "m4a")
            }
        }
    }

    /** Lista "Melhor", cada resolução de vídeo encontrada (sem repetir) e as opções de áudio. */
    private fun buildOptions(info: VideoInfo): List<DownloadOption> {
        val heights = info.formats.orEmpty()
            .filter { it.vcodec != null && it.vcodec != "none" && it.height > 0 }
            .map { it.height }
            .distinct()
            .sortedDescending()

        return buildList {
            add(DownloadOption.BestVideo)
            heights.forEach { add(DownloadOption.Video(it)) }
            add(DownloadOption.AudioMp3)
            add(DownloadOption.AudioM4a)
        }
    }

    private companion object {
        const val TAG = "YoutubeDlManager"
        const val KEY_LAST_UPDATE = "last_update"
        const val UPDATE_INTERVAL_MS = 24 * 60 * 60 * 1000L
        const val FINAL_PATH_FILE = "final-path.txt"
    }
}
