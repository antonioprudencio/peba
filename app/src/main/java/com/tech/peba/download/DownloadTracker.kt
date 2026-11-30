package com.tech.peba.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Um download na fila (esperando ou rodando). [id] também identifica o processo do yt-dlp. */
data class QueuedDownload(
    val id: String,
    val url: String,
    val title: String,
    val option: DownloadOption,
    /** Pasta dentro de Download/Peba (ex.: nome da playlist); null = direto em Download/Peba. */
    val subfolder: String? = null,
    val state: QueueState = QueueState.Waiting,
)

/** Em que pé está um item da fila. */
sealed interface QueueState {
    /** Esperando vaga (limite de downloads simultâneos). */
    data object Waiting : QueueState

    /** Preparando o yt-dlp ou conectando. */
    data object Preparing : QueueState

    /** Baixando. [etaSeconds] é negativo se desconhecido. */
    data class Downloading(val percent: Int, val etaSeconds: Long) : QueueState

    /** Baixou; copiando para Downloads/Peba. */
    data object Saving : QueueState
}

/** Como terminou o último download (para a mensagem e o botão "Abrir" da tela principal). */
sealed interface DownloadResult {
    val title: String

    /** [fileUri] é o arquivo (content://...); [pathInPeba] é o caminho dentro de Download/Peba. */
    data class Done(
        override val title: String,
        val fileUri: String,
        val pathInPeba: String,
        val mimeType: String,
    ) : DownloadResult

    data class Failed(override val title: String, val message: String) : DownloadResult
}

/**
 * Guarda a fila de downloads e o último resultado para todo o app.
 * O [DownloadService] escreve aqui; as telas só leem.
 * Itens concluídos saem da fila (e vão para o histórico).
 */
class DownloadTracker {

    private val _queue = MutableStateFlow<List<QueuedDownload>>(emptyList())
    val queue: StateFlow<List<QueuedDownload>> = _queue.asStateFlow()

    private val _lastResult = MutableStateFlow<DownloadResult?>(null)
    val lastResult: StateFlow<DownloadResult?> = _lastResult.asStateFlow()

    fun add(item: QueuedDownload) = _queue.update { it + item }

    fun remove(id: String) = _queue.update { list -> list.filterNot { it.id == id } }

    fun contains(id: String): Boolean = _queue.value.any { it.id == id }

    /** Muda o estado de um item (se ele ainda estiver na fila). */
    fun setState(id: String, state: QueueState) = _queue.update { list ->
        list.map { if (it.id == id) it.copy(state = state) else it }
    }

    /** Próximo item esperando vaga, na ordem em que foi pedido. */
    fun nextWaiting(): QueuedDownload? = _queue.value.firstOrNull { it.state == QueueState.Waiting }

    fun runningCount(): Int = _queue.value.count { it.state != QueueState.Waiting }

    fun setResult(result: DownloadResult) {
        _lastResult.value = result
    }

    /** Esquece o último resultado (a tela principal deixa de mostrar "Concluído"). */
    fun clearResult() {
        _lastResult.value = null
    }
}
