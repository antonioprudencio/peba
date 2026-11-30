package com.tech.peba

import android.app.Application
import com.tech.peba.download.YoutubeDlManager

/**
 * Ponto de entrada do processo. Cria as dependências compartilhadas do app.
 * (Quando o app crescer, este é o lugar para trocar por injeção de dependência, ex.: Hilt.)
 */
class PebaApp : Application() {

    lateinit var youtubeDl: YoutubeDlManager
        private set

    override fun onCreate() {
        super.onCreate()
        youtubeDl = YoutubeDlManager(this)
    }
}
