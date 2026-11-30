package com.tech.peba.ui

import android.content.Context
import com.tech.peba.R
import com.tech.peba.download.DownloadOption

/** Textos usados em mais de uma tela. */

/** Nome da opção para o usuário, ex.: "720p (vídeo)", "Só áudio (MP3)". */
fun DownloadOption.label(context: Context): String = when (this) {
    DownloadOption.BestVideo -> context.getString(R.string.option_best)
    is DownloadOption.Video -> context.getString(R.string.option_video, height)
    DownloadOption.AudioMp3 -> context.getString(R.string.option_mp3)
    DownloadOption.AudioM4a -> context.getString(R.string.option_m4a)
}

/** Segundos → "mm:ss" ou "h:mm:ss"; negativo vira "--:--". */
fun formatTime(seconds: Long): String {
    if (seconds < 0) return "--:--"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
