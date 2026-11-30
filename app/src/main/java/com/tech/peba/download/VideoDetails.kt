package com.tech.peba.download

/**
 * Informações de um vídeo, já no formato do app.
 * As telas usam esta classe em vez das classes da biblioteca youtube-dl.
 */
data class VideoDetails(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    /** Opções de download disponíveis para este vídeo, da melhor para a pior. */
    val options: List<DownloadOption>,
)

/** O que o usuário pode escolher baixar. */
sealed interface DownloadOption {
    /** Melhor vídeo + melhor áudio disponíveis. */
    data object BestVideo : DownloadOption

    /** Vídeo com altura máxima de [height] pixels (ex.: 720 = 720p). */
    data class Video(val height: Int) : DownloadOption

    /** Só o áudio, convertido para MP3. */
    data object AudioMp3 : DownloadOption

    /** Só o áudio, em M4A (sem perda de qualidade na maioria dos sites). */
    data object AudioM4a : DownloadOption
}
