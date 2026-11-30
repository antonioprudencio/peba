package com.tech.peba.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tech.peba.PebaApp
import com.tech.peba.history.DownloadHistory
import com.tech.peba.storage.PublicDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Serviço em primeiro plano que faz o download. Ele continua rodando mesmo
 * com o app fechado e mostra uma notificação com o progresso.
 *
 * Para usar, chame [start] ou [cancel]; não crie Intents na mão.
 * Por enquanto baixa um vídeo por vez (a fila fica para a Etapa 5).
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var youtubeDl: YoutubeDlManager
    private lateinit var tracker: DownloadTracker
    private lateinit var notifications: DownloadNotifications
    private lateinit var publicDownloads: PublicDownloads
    private lateinit var history: DownloadHistory

    private var job: Job? = null

    /** Identifica o download atual. Fica null quando o usuário cancela. */
    @Volatile
    private var currentProcessId: String? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as PebaApp
        youtubeDl = app.youtubeDl
        tracker = app.downloadTracker
        notifications = DownloadNotifications(this)
        publicDownloads = app.publicDownloads
        history = app.history
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startDownload(intent)
            ACTION_CANCEL -> cancelDownload()
        }
        // Se o sistema matar o serviço, não recomeça sozinho
        return START_NOT_STICKY
    }

    private fun startDownload(intent: Intent) {
        val url = intent.getStringExtra(EXTRA_URL)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: url.orEmpty()
        val option = DownloadOption.fromKey(intent.getStringExtra(EXTRA_OPTION))

        // Depois de startForegroundService, o Android exige startForeground em poucos segundos
        ServiceCompat.startForeground(this, DownloadNotifications.ID_PROGRESS, notifications.progress(title, null), foregroundType())

        if (job?.isActive == true) return // já existe um download rodando
        if (url == null || option == null) {
            stopService()
            return
        }

        val processId = UUID.randomUUID().toString()
        currentProcessId = processId
        notifications.clearResult()
        tracker.update(DownloadProgress.Preparing(title))

        job = scope.launch {
            try {
                var lastPercent = -1
                val file = youtubeDl.download(url, option, processId) { progress, eta ->
                    if (currentProcessId != processId) return@download
                    val percent = progress.toInt().coerceIn(0, 100)
                    tracker.update(DownloadProgress.Downloading(title, percent, eta))
                    // Atualizar a notificação só quando o número muda, para não sobrecarregar o sistema
                    if (percent != lastPercent) {
                        lastPercent = percent
                        notifications.showProgress(title, percent)
                    }
                }
                if (currentProcessId == processId) {
                    // Copia da pasta de trabalho para Download/Peba e anota no histórico
                    tracker.update(DownloadProgress.Saving(title))
                    val saved = publicDownloads.publish(file)
                    history.addDone(title, url, saved)
                    tracker.update(DownloadProgress.Done(title, saved.uri.toString(), saved.displayName, saved.mimeType))
                    notifications.showDone(title, saved.uri, saved.mimeType)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se o usuário cancelou, o erro do processo encerrado é ignorado
                if (currentProcessId == processId) {
                    val message = e.message ?: "Erro desconhecido"
                    tracker.update(DownloadProgress.Failed(title, message))
                    notifications.showFailed(title, message)
                    history.addFailed(title, url, message)
                }
            } finally {
                if (currentProcessId == processId) currentProcessId = null
                youtubeDl.deleteWorkDir(processId) // a cópia em Downloads já foi feita (ou houve erro)
                stopService()
            }
        }
    }

    private fun cancelDownload() {
        val processId = currentProcessId
        currentProcessId = null
        if (processId != null) youtubeDl.cancel(processId) // encerra o processo do yt-dlp
        job?.cancel() // se ainda estava preparando, nem chega a começar
        if (tracker.state.value.isActive) tracker.update(DownloadProgress.Idle)
        if (job?.isActive != true) stopService()
    }

    /** Android 15+: o sistema avisa quando o tempo máximo do serviço acaba. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelDownload()
    }

    private fun stopService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0

    companion object {
        private const val ACTION_START = "com.tech.peba.action.START_DOWNLOAD"
        private const val ACTION_CANCEL = "com.tech.peba.action.CANCEL_DOWNLOAD"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_OPTION = "option"

        /** Começa a baixar [url] com a [option] escolhida. */
        fun start(context: Context, url: String, title: String, option: DownloadOption) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_OPTION, option.key)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Cancela o download em andamento. */
        fun cancel(context: Context) {
            context.startService(cancelIntent(context))
        }

        internal fun cancelIntent(context: Context): Intent =
            Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL)
    }
}
