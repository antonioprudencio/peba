package com.tech.peba.ui.main

import com.tech.peba.download.DownloadOption
import com.tech.peba.download.DownloadProgress
import com.tech.peba.download.VideoDetails

/** Tudo o que a tela principal precisa para se desenhar. */
data class MainUiState(
    /** Vídeo encontrado pelo botão Buscar (null = ainda não buscou). */
    val video: VideoDetails? = null,
    /** Qualidade escolhida no seletor. */
    val selectedOption: DownloadOption = DownloadOption.BestVideo,
    /** true enquanto busca as informações do vídeo. */
    val isLoadingInfo: Boolean = false,
    /** Erro da busca ou de validação do link (null = sem erro). */
    val infoError: String? = null,
    /** Situação do download, vinda do serviço em segundo plano. */
    val download: DownloadProgress = DownloadProgress.Idle,
) {
    /** Pode tocar em Baixar? Só um download por vez. */
    val canDownload: Boolean
        get() = video != null && !isLoadingInfo && !download.isActive
}
