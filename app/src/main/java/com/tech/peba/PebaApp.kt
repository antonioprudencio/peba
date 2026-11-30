package com.tech.peba

import android.app.Application
import com.tech.peba.download.CollectionCache
import com.tech.peba.download.DownloadNotifications
import com.tech.peba.download.DownloadTracker
import com.tech.peba.download.YoutubeDlManager
import com.tech.peba.history.AppDatabase
import com.tech.peba.history.DownloadHistory
import com.tech.peba.settings.AppSettings
import com.tech.peba.storage.PublicDownloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ponto de entrada do processo. Cria as dependências compartilhadas do app.
 * (Quando o app crescer, este é o lugar para trocar por injeção de dependência, ex.: Hilt.)
 */
class PebaApp : Application() {

    /** Configurações escolhidas pelo usuário. */
    lateinit var settings: AppSettings
        private set

    lateinit var youtubeDl: YoutubeDlManager
        private set

    /** Arquivos em Download/Peba. */
    lateinit var publicDownloads: PublicDownloads
        private set

    /** Histórico de downloads (banco Room). */
    lateinit var history: DownloadHistory
        private set

    /** Tarefas que vivem enquanto o processo do app existir. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Última playlist/canal buscada (para a tela de seleção). */
    val collectionCache = CollectionCache()

    /** Estado do download, compartilhado entre o serviço e as telas. */
    val downloadTracker = DownloadTracker()

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        youtubeDl = YoutubeDlManager(this, settings)
        publicDownloads = PublicDownloads(this)
        history = DownloadHistory(AppDatabase.create(this).downloadRecordDao(), publicDownloads)
        DownloadNotifications(this).createChannel()

        // Já prepara (e atualiza) o yt-dlp ao abrir o app, para a primeira busca ser rápida
        appScope.launch {
            runCatching { youtubeDl.ensureInitialized() }
        }
    }
}
