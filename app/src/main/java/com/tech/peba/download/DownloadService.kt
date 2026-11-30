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
import com.tech.peba.R
import com.tech.peba.history.DownloadHistory
import com.tech.peba.settings.AppSettings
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
 * Serviço em primeiro plano que cuida da **fila de downloads**. Continua rodando com o
 * app fechado e mostra uma notificação com o resumo da fila.
 *
 * Funcionamento:
 * 1. [enqueue] coloca um pedido na fila (estado "esperando").
 * 2. [startNextDownloads] inicia quantos couberem no limite das Configurações.
 * 3. Cada download baixa → copia para Downloads/Peba → grava no histórico → sai da fila.
 * 4. Quando a fila esvazia, o serviço se encerra.
 *
 * Para usar, chame [enqueue], [enqueueAll] ou [cancel]; não crie Intents na mão.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var youtubeDl: YoutubeDlManager
    private lateinit var tracker: DownloadTracker
    private lateinit var notifications: DownloadNotifications
    private lateinit var publicDownloads: PublicDownloads
    private lateinit var history: DownloadHistory
    private lateinit var settings: AppSettings

    /** Downloads rodando agora, pelo id. Só é usado na thread principal. */
    private val jobs = mutableMapOf<String, Job>()

    /** Último conteúdo da notificação, para não reenviar a mesma coisa várias vezes por segundo. */
    @Volatile
    private var lastSummary: Summary? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as PebaApp
        youtubeDl = app.youtubeDl
        tracker = app.downloadTracker
        notifications = DownloadNotifications(this)
        publicDownloads = app.publicDownloads
        history = app.history
        settings = app.settings
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ENQUEUE, ACTION_ENQUEUE_MANY -> {
                addToQueue(intent)
                // Depois de startForegroundService, o Android exige startForeground em poucos segundos
                val summary = summary(tracker.queue.value)
                ServiceCompat.startForeground(
                    this, DownloadNotifications.ID_PROGRESS,
                    notifications.progress(summary.title, summary.text, summary.percent), foregroundType(),
                )
                startNextDownloads()
            }
            ACTION_CANCEL -> intent.getStringExtra(EXTRA_ID)?.let(::cancelOne)
            ACTION_CANCEL_ALL -> cancelAll()
        }
        stopIfIdle()
        // Se o sistema matar o serviço, não recomeça sozinho
        return START_NOT_STICKY
    }

    /** Lê o pedido (um vídeo ou vários) e coloca cada um na fila. */
    private fun addToQueue(intent: Intent) {
        val option = DownloadOption.fromKey(intent.getStringExtra(EXTRA_OPTION)) ?: return
        val urls = intent.getStringArrayListExtra(EXTRA_URLS) ?: listOfNotNull(intent.getStringExtra(EXTRA_URL))
        val titles = intent.getStringArrayListExtra(EXTRA_TITLES) ?: listOfNotNull(intent.getStringExtra(EXTRA_TITLE))
        val subfolder = intent.getStringExtra(EXTRA_SUBFOLDER)
        urls.forEachIndexed { i, url -> addOne(url, titles.getOrNull(i) ?: url, option, subfolder) }
    }

    private fun addOne(url: String, title: String, option: DownloadOption, subfolder: String?) {
        // Toque duplo em "Baixar": não enfileira o mesmo pedido duas vezes
        if (tracker.queue.value.any { it.url == url && it.option == option }) return
        tracker.add(
            QueuedDownload(
                id = UUID.randomUUID().toString(), url = url, title = title, option = option, subfolder = subfolder,
            )
        )
    }

    /** Inicia os próximos da fila até atingir o limite de downloads simultâneos. */
    private fun startNextDownloads() {
        while (tracker.runningCount() < settings.maxParallelDownloads) {
            val next = tracker.nextWaiting() ?: break
            tracker.setState(next.id, QueueState.Preparing)
            jobs[next.id] = scope.launch { runDownload(next) }
        }
        updateSummaryNotification()
    }

    private suspend fun runDownload(item: QueuedDownload) {
        val id = item.id
        try {
            val file = youtubeDl.download(item.url, item.option, id) { progress, eta ->
                // Chamado numa thread de fundo, várias vezes por segundo
                if (!tracker.contains(id)) return@download // cancelado
                tracker.setState(id, QueueState.Downloading(progress.toInt().coerceIn(0, 100), eta))
                updateSummaryNotification()
            }
            if (!tracker.contains(id)) return // cancelado durante o download

            // Copia da pasta de trabalho para Download/Peba e anota no histórico
            tracker.setState(id, QueueState.Saving)
            updateSummaryNotification()
            val saved = publicDownloads.publish(file, item.subfolder)
            history.addDone(item.title, item.url, saved)
            tracker.setResult(DownloadResult.Done(item.title, saved.uri.toString(), saved.pathInPeba, saved.mimeType))
            notifications.showDone(id, item.title, saved.uri, saved.mimeType)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Se o usuário cancelou, o erro do processo encerrado é ignorado
            if (tracker.contains(id)) {
                val message = DownloadError.friendlyMessage(this, e)
                tracker.setResult(DownloadResult.Failed(item.title, message))
                notifications.showFailed(id, item.title, message)
                history.addFailed(item.title, item.url, message)
            }
        } finally {
            youtubeDl.deleteWorkDir(id) // a cópia em Downloads já foi feita (ou houve erro/cancelamento)
            tracker.remove(id)
            jobs.remove(id)
            // Abriu uma vaga: começa o próximo da fila ou encerra o serviço.
            // (Em outra coroutine porque aqui ainda estamos "dentro" do download que terminou.)
            scope.launch {
                startNextDownloads()
                stopIfIdle()
            }
        }
    }

    /** Cancela um item: se está esperando, só sai da fila; se está rodando, encerra o yt-dlp. */
    private fun cancelOne(id: String) {
        tracker.remove(id) // primeiro sai da fila, para o erro do processo encerrado ser ignorado
        jobs[id]?.let { job ->
            youtubeDl.cancel(id) // encerra o processo do yt-dlp
            job.cancel() // se ainda estava preparando, nem chega a começar
        }
        updateSummaryNotification()
    }

    private fun cancelAll() {
        tracker.queue.value.map { it.id }.forEach(::cancelOne)
    }

    private fun stopIfIdle() {
        if (tracker.queue.value.isEmpty() && jobs.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Android 15+: o sistema avisa quando o tempo máximo do serviço acaba. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelAll()
        stopIfIdle()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // --- Notificação com o resumo da fila ---

    private data class Summary(val title: String, val text: String, val percent: Int?)

    private fun updateSummaryNotification() {
        val queue = tracker.queue.value
        if (queue.isEmpty()) return
        val summary = summary(queue)
        if (summary == lastSummary) return // nada mudou de verdade
        lastSummary = summary
        notifications.showProgress(summary.title, summary.text, summary.percent)
    }

    /** Título, texto e porcentagem da notificação. Com vários downloads, mostra a média. */
    private fun summary(queue: List<QueuedDownload>): Summary {
        val running = queue.filter { it.state != QueueState.Waiting }
        val waiting = queue.size - running.size
        val percents = running.mapNotNull { (it.state as? QueueState.Downloading)?.percent }
        val percent = if (percents.isEmpty()) null else percents.average().toInt()

        val title = when (running.size) {
            0 -> getString(R.string.status_preparing)
            1 -> running.first().title
            else -> resources.getQuantityString(R.plurals.notification_running, running.size, running.size)
        }
        val progressText = if (percent == null) getString(R.string.status_preparing)
        else getString(R.string.notification_progress, percent)
        val text = if (waiting > 0) {
            progressText + " · " + resources.getQuantityString(R.plurals.notification_waiting, waiting, waiting)
        } else {
            progressText
        }
        return Summary(title, text, percent)
    }

    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0

    companion object {
        private const val ACTION_ENQUEUE = "com.tech.peba.action.ENQUEUE_DOWNLOAD"
        private const val ACTION_ENQUEUE_MANY = "com.tech.peba.action.ENQUEUE_MANY_DOWNLOADS"
        private const val ACTION_CANCEL = "com.tech.peba.action.CANCEL_DOWNLOAD"
        private const val ACTION_CANCEL_ALL = "com.tech.peba.action.CANCEL_ALL_DOWNLOADS"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_OPTION = "option"
        private const val EXTRA_ID = "id"
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_SUBFOLDER = "subfolder"

        /** Coloca [url] na fila com a [option] escolhida. */
        fun enqueue(context: Context, url: String, title: String, option: DownloadOption) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_ENQUEUE)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_OPTION, option.key)
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Coloca vários vídeos na fila de uma vez (playlist/canal), todos com a mesma [option].
         * [items] são pares (link, título). Com [subfolder] (ex.: nome da playlist), os arquivos
         * vão para Download/Peba/[subfolder].
         */
        fun enqueueAll(
            context: Context,
            items: List<Pair<String, String>>,
            option: DownloadOption,
            subfolder: String? = null,
        ) {
            if (items.isEmpty()) return
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_ENQUEUE_MANY)
                .putStringArrayListExtra(EXTRA_URLS, ArrayList(items.map { it.first }))
                .putStringArrayListExtra(EXTRA_TITLES, ArrayList(items.map { it.second }))
                .putExtra(EXTRA_OPTION, option.key)
                .putExtra(EXTRA_SUBFOLDER, subfolder)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Cancela um download da fila (esperando ou rodando). */
        fun cancel(context: Context, id: String) {
            context.startService(
                Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id)
            )
        }

        /** Intent do botão "Cancelar tudo" da notificação. */
        internal fun cancelAllIntent(context: Context): Intent =
            Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL_ALL)
    }
}
