package com.tech.peba

import android.app.Application
import com.tech.peba.download.DownloadNotifications
import com.tech.peba.download.DownloadTracker
import com.tech.peba.download.YoutubeDlManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ponto de entrada do processo. Cria as dependências compartilhadas do app.
 * (Quando o app crescer, este é o lugar para trocar por injeção de dependência, ex.: Hilt.)
 */
class PebaApp : Application() {

    lateinit var youtubeDl: YoutubeDlManager
        private set

    /** Tarefas que vivem enquanto o processo do app existir. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Estado do download, compartilhado entre o serviço e as telas. */
    val downloadTracker = DownloadTracker()

    override fun onCreate() {
        super.onCreate()
        youtubeDl = YoutubeDlManager(this)
        DownloadNotifications(this).createChannel()

        // Já prepara (e atualiza) o yt-dlp ao abrir o app, para a primeira busca ser rápida
        appScope.launch {
            runCatching { youtubeDl.ensureInitialized() }
        }
    }
}
