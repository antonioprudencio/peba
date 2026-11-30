package com.tech.peba.ui.main

import com.tech.peba.download.CollectionDetails
import com.tech.peba.download.DownloadOption
import com.tech.peba.download.DownloadResult
import com.tech.peba.download.QueuedDownload
import com.tech.peba.download.VideoDetails

/** Tudo o que a tela principal precisa para se desenhar. */
data class MainUiState(
    /** Link da última busca que deu certo (para saber se o usuário mudou o link). */
    val fetchedUrl: String? = null,
    /** Vídeo encontrado pelo botão Buscar (null = ainda não buscou, ou foi uma lista). */
    val video: VideoDetails? = null,
    /** Playlist ou canal encontrado pelo botão Buscar. */
    val collection: CollectionDetails? = null,
    /** Qualidade escolhida no seletor. */
    val selectedOption: DownloadOption = DownloadOption.BestVideo,
    /** true enquanto busca as informações do vídeo. */
    val isLoadingInfo: Boolean = false,
    /** Erro da busca ou de validação do link (null = sem erro). */
    val infoError: String? = null,
    /** true logo depois de tocar em Baixar, para mostrar "Adicionado à fila". */
    val justQueued: Boolean = false,
    /** Downloads esperando ou rodando, vindos do serviço em segundo plano. */
    val queue: List<QueuedDownload> = emptyList(),
    /** Como terminou o último download (null = nenhum ainda, ou já foi visto). */
    val lastResult: DownloadResult? = null,
) {
    /** Pode tocar em Baixar? Vários downloads podem ir para a fila. */
    val canDownload: Boolean
        get() = video != null && !isLoadingInfo
}
