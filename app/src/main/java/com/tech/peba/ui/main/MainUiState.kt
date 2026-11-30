package com.tech.peba.ui.main

import com.tech.peba.download.DownloadOption
import com.tech.peba.download.VideoDetails

/** Tudo o que a tela principal precisa para se desenhar. */
data class MainUiState(
    /** Vídeo encontrado pelo botão Buscar (null = ainda não buscou). */
    val video: VideoDetails? = null,
    /** Qualidade escolhida no seletor. */
    val selectedOption: DownloadOption = DownloadOption.BestVideo,
    val status: Status = Status.Idle,
) {
    /** true enquanto o app está ocupado e os campos devem ficar travados. */
    val isBusy: Boolean
        get() = status is Status.LoadingInfo || status is Status.Preparing || status is Status.Downloading
}

/** O que está acontecendo agora. */
sealed interface Status {
    /** Esperando o usuário. */
    data object Idle : Status

    /** Buscando informações do vídeo. */
    data object LoadingInfo : Status

    /** Preparando o youtube-dl ou iniciando o download. */
    data object Preparing : Status

    /** Baixando. [percent] vai de 0 a 100; [etaSeconds] é negativo se desconhecido. */
    data class Downloading(val percent: Int, val etaSeconds: Long) : Status

    /** Download concluído; [folderPath] é onde o arquivo foi salvo. */
    data class Done(val folderPath: String) : Status

    /** Algo deu errado. */
    data class Error(val message: String) : Status
}
