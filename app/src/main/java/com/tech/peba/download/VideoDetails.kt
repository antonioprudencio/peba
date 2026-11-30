package com.tech.peba.download

/**
 * Resultado de "Buscar": o link é um vídeo só ou uma lista (playlist ou canal).
 * As telas usam estas classes em vez das classes da biblioteca youtube-dl.
 */
sealed interface FetchResult {
    data class Single(val video: VideoDetails) : FetchResult
    data class Collection(val collection: CollectionDetails) : FetchResult
}

/** Informações de um vídeo, já no formato do app. */
data class VideoDetails(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    /** Opções de download disponíveis para este vídeo, da melhor para a pior. */
    val options: List<DownloadOption>,
    /** Se o link era de um vídeo dentro de uma playlist, o endereço da playlist inteira. */
    val playlistUrl: String? = null,
)

/** Uma playlist ou os vídeos de um canal. */
data class CollectionDetails(
    /** Link usado na busca (já com "/videos" no caso de canal). */
    val url: String,
    val title: String,
    val uploader: String?,
    val isChannel: Boolean,
    val entries: List<CollectionEntry>,
) {
    val thumbnailUrl: String?
        get() = entries.firstNotNullOfOrNull { it.thumbnailUrl }
}

/** Um vídeo dentro de uma playlist/canal. Só o básico: os detalhes vêm na hora de baixar. */
data class CollectionEntry(
    val id: String,
    val url: String,
    val title: String,
    /** Segundos; negativo se desconhecido. */
    val durationSeconds: Int,
    val thumbnailUrl: String?,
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
        /**
         * Opções para baixar vários vídeos de uma vez. Como cada vídeo tem resoluções
         * diferentes, "720p" significa "até 720p": o yt-dlp pega a melhor disponível abaixo.
         */
        // "get()" (calculado na hora) e não "=": um valor guardado aqui seria criado antes
        // de BestVideo/AudioMp3 existirem e eles entrariam na lista como null.
        val forCollections: List<DownloadOption>
            get() = listOf(
                BestVideo, Video(1080), Video(720), Video(480), Video(360), Video(240), Video(144), AudioMp3, AudioM4a,
            )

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
