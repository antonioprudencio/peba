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

    /** Texto curto que representa a opção, para enviar dentro de um Intent. */
    val key: String
        get() = when (this) {
            BestVideo -> "best"
            is Video -> "video:$height"
            AudioMp3 -> "mp3"
            AudioM4a -> "m4a"
        }

    companion object {
        /** Faz o caminho inverso de [key]. Retorna null se o texto não for reconhecido. */
        fun fromKey(key: String?): DownloadOption? = when {
            key == "best" -> BestVideo
            key == "mp3" -> AudioMp3
            key == "m4a" -> AudioM4a
            key != null && key.startsWith("video:") -> key.removePrefix("video:").toIntOrNull()?.let(::Video)
            else -> null
        }
    }
}
