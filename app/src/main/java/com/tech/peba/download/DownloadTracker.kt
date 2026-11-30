package com.tech.peba.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Situação do download em andamento. [title] é o nome do vídeo, para mostrar na tela e na notificação. */
sealed interface DownloadProgress {
    data object Idle : DownloadProgress
    data class Preparing(val title: String) : DownloadProgress
    data class Downloading(val title: String, val percent: Int, val etaSeconds: Long) : DownloadProgress
    /** Baixou; copiando para Downloads/Peba. */
    data class Saving(val title: String) : DownloadProgress
    /** [fileUri] é o arquivo em Downloads/Peba (content://...); [fileName] é o nome dele. */
    data class Done(val title: String, val fileUri: String, val fileName: String, val mimeType: String) : DownloadProgress
    data class Failed(val title: String, val message: String) : DownloadProgress

    /** true enquanto há um download rodando. */
    val isActive: Boolean
        get() = this is Preparing || this is Downloading || this is Saving
}

/**
 * Guarda o estado do download para todo o app.
 * O [DownloadService] escreve aqui; as telas só leem.
 * Assim a tela mostra o progresso certo mesmo se for fechada e aberta de novo.
 */
class DownloadTracker {

    private val _state = MutableStateFlow<DownloadProgress>(DownloadProgress.Idle)
    val state: StateFlow<DownloadProgress> = _state.asStateFlow()

    fun update(progress: DownloadProgress) {
        _state.value = progress
    }

    /** Esquece o resultado do último download (Concluído/Erro), se não houver outro rodando. */
    fun clearFinished() {
        if (!_state.value.isActive) _state.value = DownloadProgress.Idle
    }
}
