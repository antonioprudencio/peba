package com.tech.peba.settings

import android.content.Context
import androidx.preference.PreferenceManager
import com.tech.peba.download.DownloadOption

/**
 * Configurações escolhidas pelo usuário na tela de Configurações.
 *
 * As chaves (KEY_...) precisam ser as mesmas de res/xml/preferences.xml.
 * O resto do app lê as configurações só por esta classe.
 */
class AppSettings(context: Context) {

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    /** Qualidade que já vem selecionada depois de Buscar (ex.: "video:720", "mp3", "best"). */
    val defaultQualityKey: String
        get() = prefs.getString(KEY_DEFAULT_QUALITY, DEFAULT_QUALITY) ?: DEFAULT_QUALITY

    /** Quantos downloads podem rodar ao mesmo tempo. Os outros esperam na fila. */
    val maxParallelDownloads: Int
        get() = prefs.getString(KEY_MAX_PARALLEL, DEFAULT_MAX_PARALLEL)?.toIntOrNull()?.coerceIn(1, 3) ?: 2

    /**
     * Download automático: ao buscar um vídeo, já coloca na fila com a qualidade padrão,
     * sem precisar tocar em Baixar. Pode ser mudado aqui ou pela caixa da tela principal.
     */
    var autoDownload: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DOWNLOAD, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD, value).apply()

    /** Atualizar o yt-dlp sozinho (uma vez por dia)? */
    val autoUpdateYtDlp: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE, true)

    /** Opção da qualidade padrão, para mostrar ao usuário (ex.: na caixa "Baixar automaticamente"). */
    val defaultOption: DownloadOption
        get() = DownloadOption.fromKey(defaultQualityKey) ?: DownloadOption.BestVideo

    /**
     * Escolhe, entre as [options] de um vídeo, a que mais se aproxima da qualidade padrão.
     * Ex.: padrão 720p e o vídeo só tem 480p e 360p → escolhe 480p.
     */
    fun preferredOption(options: List<DownloadOption>): DownloadOption {
        val preferred = DownloadOption.fromKey(defaultQualityKey) ?: return options.first()
        if (preferred !is DownloadOption.Video) {
            return options.firstOrNull { it == preferred } ?: options.first()
        }
        val videos = options.filterIsInstance<DownloadOption.Video>()
        return videos.filter { it.height <= preferred.height }.maxByOrNull { it.height }
            ?: videos.minByOrNull { it.height } // todas são maiores: pega a menor
            ?: options.first()
    }

    companion object {
        const val KEY_DEFAULT_QUALITY = "default_quality"
        const val KEY_MAX_PARALLEL = "max_parallel_downloads"
        const val KEY_AUTO_UPDATE = "auto_update_ytdlp"
        const val KEY_AUTO_DOWNLOAD = "auto_download"
        const val KEY_YTDLP_VERSION = "ytdlp_version"
        const val KEY_DOWNLOAD_FOLDER = "download_folder"
        const val KEY_ABOUT = "about"

        private const val DEFAULT_QUALITY = "best"
        private const val DEFAULT_MAX_PARALLEL = "2"
    }
}
