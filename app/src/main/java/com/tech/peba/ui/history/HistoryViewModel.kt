package com.tech.peba.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import com.tech.peba.history.DownloadRecord
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Regras da tela de histórico. A lista se atualiza sozinha quando um download termina. */
class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val history = (application as PebaApp).history

    /** null = ainda carregando; lista vazia = sem downloads. */
    val records: StateFlow<List<DownloadRecord>?> =
        history.records.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Confere se o arquivo ainda existe antes de abrir/compartilhar. */
    suspend fun fileExists(record: DownloadRecord): Boolean = history.fileExists(record)

    /**
     * Limpa o histórico inteiro; com [deleteFiles] apaga também os arquivos.
     * [onDone] recebe quantos arquivos não puderam ser apagados.
     */
    fun clearAll(deleteFiles: Boolean, onDone: (failedFiles: Int) -> Unit = {}) {
        viewModelScope.launch {
            onDone(history.clear(deleteFiles))
        }
    }

    /**
     * Remove do histórico; com [deleteFile] apaga também o arquivo em Downloads.
     * [onDone] recebe false se o arquivo não pôde ser apagado.
     */
    fun remove(record: DownloadRecord, deleteFile: Boolean, onDone: (fileDeleted: Boolean) -> Unit = {}) {
        viewModelScope.launch {
            onDone(history.remove(record, deleteFile))
        }
    }
}
