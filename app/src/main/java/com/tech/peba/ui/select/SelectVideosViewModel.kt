package com.tech.peba.ui.select

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import com.tech.peba.download.CollectionDetails
import com.tech.peba.download.CollectionEntry
import com.tech.peba.download.DownloadError
import com.tech.peba.download.DownloadOption
import com.tech.peba.download.DownloadService
import com.tech.peba.download.FetchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Tudo o que a tela de seleção precisa para se desenhar. */
data class SelectUiState(
    val collection: CollectionDetails? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    /** Texto do filtro por título. */
    val filter: String = "",
    /** Ids dos vídeos marcados. */
    val selectedIds: Set<String> = emptySet(),
    val option: DownloadOption = DownloadOption.BestVideo,
) {
    /** Vídeos que aparecem na lista (respeitando o filtro). */
    val visibleEntries: List<CollectionEntry>
        get() {
            val all = collection?.entries.orEmpty()
            if (filter.isBlank()) return all
            return all.filter { it.title.contains(filter.trim(), ignoreCase = true) }
        }

    val total: Int get() = collection?.entries?.size ?: 0
}

/**
 * Regras da tela de seleção: carregar a lista, marcar/desmarcar, filtrar e
 * mandar os escolhidos para a fila do [DownloadService].
 */
class SelectVideosViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PebaApp

    private val _state = MutableStateFlow(SelectUiState())
    val state: StateFlow<SelectUiState> = _state.asStateFlow()

    /** Chamado pela Activity ao abrir. Usa a lista já buscada ou busca de novo. */
    fun load(url: String) {
        if (_state.value.collection != null || _state.value.isLoading) return // já carregou (ex.: girou a tela)
        app.collectionCache.get(url)?.let { show(it); return }

        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                when (val result = app.youtubeDl.fetch(url)) {
                    is FetchResult.Collection -> show(result.collection)
                    is FetchResult.Single -> _state.update { it.copy(isLoading = false, error = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = DownloadError.friendlyMessage(app, e)) }
            }
        }
    }

    /** Playlists começam com tudo marcado; canais (podem ter milhares de vídeos) começam vazios. */
    private fun show(collection: CollectionDetails) {
        val selected = if (collection.isChannel) emptySet() else collection.entries.map { it.id }.toSet()
        _state.update {
            it.copy(
                collection = collection,
                isLoading = false,
                selectedIds = selected,
                option = app.settings.preferredOption(DownloadOption.forCollections),
            )
        }
    }

    fun onToggle(entry: CollectionEntry) = _state.update {
        val ids = if (entry.id in it.selectedIds) it.selectedIds - entry.id else it.selectedIds + entry.id
        it.copy(selectedIds = ids)
    }

    /** Marca todos os que aparecem agora (com o filtro, só os filtrados). */
    fun onSelectAllVisible() = _state.update { it.copy(selectedIds = it.selectedIds + it.visibleEntries.map { e -> e.id }) }

    /** Desmarca todos os que aparecem agora. */
    fun onClearVisible() = _state.update { it.copy(selectedIds = it.selectedIds - it.visibleEntries.map { e -> e.id }.toSet()) }

    fun onFilterChanged(text: String) = _state.update { it.copy(filter = text) }

    fun onOptionSelected(option: DownloadOption) = _state.update { it.copy(option = option) }

    /**
     * Coloca os marcados na fila, na ordem da playlist. Os arquivos vão para uma pasta
     * com o nome da playlist/canal: Download/Peba/<nome>.
     * @return quantos foram para a fila.
     */
    fun onDownloadClicked(): Int {
        val current = _state.value
        val collection = current.collection ?: return 0
        val chosen = collection.entries.filter { it.id in current.selectedIds }
        DownloadService.enqueueAll(app, chosen.map { it.url to it.title }, current.option, subfolder = collection.title)
        return chosen.size
    }
}
