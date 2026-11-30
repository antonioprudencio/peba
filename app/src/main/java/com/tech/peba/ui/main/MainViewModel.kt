package com.tech.peba.ui.main

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import com.tech.peba.download.DownloadOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Regras da tela principal. Sobrevive à rotação da tela, então a busca e o
 * download não são perdidos quando a Activity é recriada.
 *
 * Fluxo: colar link → [onFetchClicked] → escolher qualidade → [onDownloadClicked].
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val youtubeDl = (application as PebaApp).youtubeDl

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var currentProcessId: String? = null

    /** Busca título, miniatura e qualidades do link digitado. */
    fun onFetchClicked(rawUrl: String) {
        val url = rawUrl.trim()
        if (!isValidUrl(url)) {
            setStatus(Status.Error("Link inválido"))
            return
        }
        if (job?.isActive == true) return

        _state.value = MainUiState(status = Status.LoadingInfo)
        job = viewModelScope.launch {
            try {
                val video = youtubeDl.fetchDetails(url)
                _state.update {
                    it.copy(video = video, selectedOption = video.options.first(), status = Status.Idle)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setStatus(Status.Error(e.message ?: "Não foi possível ler o vídeo"))
            }
        }
    }

    /** O usuário editou o link: as informações antigas não valem mais. */
    fun onUrlChanged(rawUrl: String) {
        val video = _state.value.video ?: return
        if (rawUrl.trim() != video.url && !_state.value.isBusy) {
            _state.value = MainUiState()
        }
    }

    fun onOptionSelected(option: DownloadOption) {
        _state.update { it.copy(selectedOption = option) }
    }

    fun onDownloadClicked() {
        val current = _state.value
        val video = current.video ?: return
        if (job?.isActive == true) return

        val processId = UUID.randomUUID().toString()
        currentProcessId = processId
        setStatus(Status.Preparing)

        job = viewModelScope.launch {
            try {
                val folder = youtubeDl.download(video.url, current.selectedOption, processId) { percent, eta ->
                    if (isStillActive(processId)) {
                        setStatus(Status.Downloading(percent.toInt().coerceIn(0, 100), eta))
                    }
                }
                if (isStillActive(processId)) setStatus(Status.Done(folder.absolutePath))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se o usuário cancelou, o erro do processo encerrado é ignorado
                if (isStillActive(processId)) {
                    setStatus(Status.Error(e.message ?: "Erro desconhecido"))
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
        setStatus(Status.Idle)
    }

    private fun setStatus(status: Status) = _state.update { it.copy(status = status) }

    private fun isStillActive(processId: String) = currentProcessId == processId

    private fun isValidUrl(url: String) = Patterns.WEB_URL.matcher(url).matches()
}
