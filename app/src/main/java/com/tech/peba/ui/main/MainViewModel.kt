package com.tech.peba.ui.main

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import com.tech.peba.util.isOnline
import com.tech.peba.download.DownloadError
import com.tech.peba.download.DownloadOption
import com.tech.peba.download.DownloadService
import com.tech.peba.download.FetchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Regras da tela principal.
 *
 * Fluxo: colar link → [onFetchClicked] → escolher qualidade → [onDownloadClicked].
 * O download em si roda no [DownloadService]; aqui só colocamos pedidos na fila,
 * cancelamos e acompanhamos o progresso pelo DownloadTracker.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PebaApp
    private val youtubeDl = app.youtubeDl
    private val tracker = app.downloadTracker
    private val settings = app.settings

    /** Parte do estado que pertence só à tela (busca e escolha de qualidade). */
    private val screen = MutableStateFlow(freshState())

    /** Estado da tela + fila + último resultado, juntos. */
    val state: StateFlow<MainUiState> =
        combine(screen, tracker.queue, tracker.lastResult) { screen, queue, result ->
            screen.copy(queue = queue, lastResult = result)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            MainUiState(queue = tracker.queue.value, lastResult = tracker.lastResult.value),
        )

    private var fetchJob: Job? = null

    /** Id do processo do yt-dlp da busca em andamento (para cancelar). */
    private var fetchProcessId: String? = null

    /** Busca título, miniatura e qualidades do link digitado. */
    fun onFetchClicked(rawUrl: String) {
        val url = rawUrl.trim()
        if (!isValidUrl(url)) {
            screen.update { it.copy(infoError = app.getString(DownloadError.INVALID_LINK.messageRes)) }
            return
        }
        // Avisa na hora, em vez de esperar o yt-dlp desistir
        if (!app.isOnline()) {
            screen.update { it.copy(infoError = app.getString(DownloadError.NO_INTERNET.messageRes)) }
            return
        }
        if (fetchJob?.isActive == true) return

        tracker.clearResult()
        screen.value = freshState().copy(isLoadingInfo = true)
        val processId = "fetch-${UUID.randomUUID()}"
        fetchProcessId = processId
        fetchJob = viewModelScope.launch {
            try {
                when (val result = youtubeDl.fetch(url, processId)) {
                    is FetchResult.Single -> {
                        // Já vem marcada a qualidade padrão das Configurações
                        val option = settings.preferredOption(result.video.options)
                        val auto = settings.autoDownload
                        screen.update {
                            it.copy(
                                fetchedUrl = url,
                                video = result.video,
                                selectedOption = option,
                                isLoadingInfo = false,
                                justQueued = auto,
                                autoQueued = auto,
                            )
                        }
                        // Download automático: vai direto para a fila, sem tocar em Baixar
                        if (auto) DownloadService.enqueue(app, result.video.url, result.video.title, option)
                    }
                    is FetchResult.Collection -> {
                        // A tela de seleção pega a lista daqui, sem buscar de novo
                        app.collectionCache.put(result.collection)
                        screen.update {
                            it.copy(fetchedUrl = url, collection = result.collection, isLoadingInfo = false)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (fetchProcessId != processId) return@launch // cancelada pelo usuário
                screen.update {
                    it.copy(isLoadingInfo = false, infoError = DownloadError.friendlyMessage(app, e))
                }
            } finally {
                if (fetchProcessId == processId) fetchProcessId = null
            }
        }
    }

    /** "Cancelar busca": interrompe o yt-dlp e volta a tela ao estado inicial. */
    fun onCancelFetchClicked() {
        val processId = fetchProcessId ?: return
        fetchProcessId = null
        fetchJob?.cancel()
        youtubeDl.cancel(processId)
        screen.value = freshState().copy(fetchCancelled = true)
    }

    /** Recebeu um texto pelo menu Compartilhar. Retorna o link encontrado (ou null). */
    fun onTextShared(text: String): String? {
        val url = extractFirstUrl(text) ?: return null
        onFetchClicked(url)
        return url
    }

    /** O usuário editou o link: as informações antigas não valem mais. */
    fun onUrlChanged(rawUrl: String) {
        val current = screen.value
        val fetched = current.fetchedUrl ?: return
        if (rawUrl.trim() != fetched && !current.isLoadingInfo) {
            screen.value = freshState()
        }
    }

    fun onOptionSelected(option: DownloadOption) {
        screen.update { it.copy(selectedOption = option, justQueued = false, autoQueued = false) }
    }

    /** Coloca o vídeo na fila. Dá para buscar outro e colocar na fila também. */
    fun onDownloadClicked() {
        val current = state.value
        val video = current.video ?: return
        if (!current.canDownload) return

        tracker.clearResult()
        screen.update { it.copy(infoError = null, justQueued = true, autoQueued = false) }
        DownloadService.enqueue(app, video.url, video.title, current.selectedOption)
    }

    /** Caixa "Baixar automaticamente" marcada/desmarcada na tela principal. */
    fun onAutoDownloadChanged(enabled: Boolean) {
        settings.autoDownload = enabled
        screen.update { it.copy(autoDownload = enabled) }
    }

    /** Relê as Configurações (o usuário pode ter mudado a qualidade padrão lá). */
    fun refreshSettings() {
        screen.update { it.copy(autoDownload = settings.autoDownload, defaultOption = settings.defaultOption) }
    }

    /** Estado vazio, mas com as configurações atuais (caixa de download automático). */
    private fun freshState() = MainUiState(autoDownload = settings.autoDownload, defaultOption = settings.defaultOption)

    fun onCancelClicked(downloadId: String) {
        // Some a mensagem "Adicionado à fila" do vídeo que acabou de ser cancelado
        screen.update { it.copy(justQueued = false, autoQueued = false) }
        DownloadService.cancel(app, downloadId)
    }

    private fun isValidUrl(url: String) = Patterns.WEB_URL.matcher(url).matches()

    /** Outros apps costumam compartilhar "Olha esse vídeo: https://...". Pega só o link. */
    private fun extractFirstUrl(text: String): String? {
        // Prefere links com http(s)://; se não houver, aceita algo como "youtu.be/abc"
        HTTP_LINK.find(text)?.let { return it.value }
        val matcher = Patterns.WEB_URL.matcher(text)
        return if (matcher.find()) matcher.group() else null
    }

    private companion object {
        val HTTP_LINK = Regex("""https?://\S+""")
    }
}
