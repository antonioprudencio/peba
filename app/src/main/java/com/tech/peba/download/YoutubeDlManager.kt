package com.tech.peba.download

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Única classe do app que conversa com a biblioteca youtube-dl (yt-dlp).
 * Se a biblioteca mudar, só este arquivo precisa ser alterado.
 */
class YoutubeDlManager(context: Context) {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private var initialized = false

    /** Pasta onde os vídeos são salvos (não precisa de permissão). */
    val downloadDir: File =
        File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "peba")

    /**
     * Prepara o Python/yt-dlp e o ffmpeg. Na primeira execução extrai arquivos
     * e pode levar alguns segundos, por isso roda fora da thread principal.
     */
    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (initialized) return@withLock
            YoutubeDL.getInstance().init(appContext)
            FFmpeg.getInstance().init(appContext)
            initialized = true
        }
    }

    /**
     * Baixa o vídeo da [url] na melhor qualidade disponível.
     *
     * @param processId identificador usado para cancelar com [cancel].
     * @param onProgress chamado com o percentual (0–100) e o tempo restante em segundos.
     * @return a pasta onde o arquivo foi salvo.
     */
    suspend fun download(
        url: String,
        processId: String,
        onProgress: (percent: Float, etaSeconds: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        ensureInitialized()
        downloadDir.mkdirs()

        val request = YoutubeDLRequest(url).apply {
            // Mesmas opções da linha de comando do youtube-dl
            addOption("-o", "${downloadDir.absolutePath}/%(title)s.%(ext)s")
            addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
            addOption("--no-playlist")
        }

        YoutubeDL.getInstance().execute(request, processId) { progress, eta, _ ->
            onProgress(progress, eta)
        }
        downloadDir
    }

    /** Interrompe o download em andamento com este [processId]. */
    fun cancel(processId: String) {
        YoutubeDL.getInstance().destroyProcessById(processId)
    }
}
