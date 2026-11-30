package com.tech.peba.ui.main

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Regras da tela principal. Sobrevive à rotação da tela, então o download
 * não é perdido quando a Activity é recriada.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val youtubeDl = (application as PebaApp).youtubeDl

    private val _state = MutableStateFlow<MainUiState>(MainUiState.Idle)
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    private var currentProcessId: String? = null

    fun onDownloadClicked(rawUrl: String) {
        val url = rawUrl.trim()
        if (!Patterns.WEB_URL.matcher(url).matches()) {
            _state.value = MainUiState.Error("Link inválido")
            return
        }
        if (downloadJob?.isActive == true) return

        val processId = UUID.randomUUID().toString()
        currentProcessId = processId
        _state.value = MainUiState.Preparing

        downloadJob = viewModelScope.launch {
            try {
                val folder = youtubeDl.download(url, processId) { percent, eta ->
                    _state.value = MainUiState.Downloading(percent.toInt().coerceIn(0, 100), eta)
                }
                if (isStillActive(processId)) {
                    _state.value = MainUiState.Done(folder.absolutePath)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se o usuário cancelou, o erro do processo encerrado é ignorado
                if (isStillActive(processId)) {
                    _state.value = MainUiState.Error(e.message ?: "Erro desconhecido")
                }
            } finally {
                if (isStillActive(processId)) currentProcessId = null
            }
        }
    }

    fun onCancelClicked() {
        val processId = currentProcessId ?: return
        currentProcessId = null
        youtubeDl.cancel(processId)
        _state.value = MainUiState.Idle
    }

    private fun isStillActive(processId: String) = currentProcessId == processId
}
