package com.tech.peba.ui.about

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tech.peba.PebaApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Dados da tela Sobre: versão do app e do yt-dlp. */
class AboutViewModel(application: Application) : AndroidViewModel(application) {

    /** Versão do app, ex.: "1.0" (vem de versionName em app/build.gradle.kts). */
    val appVersion: String = application.packageManager
        .getPackageInfo(application.packageName, 0).versionName.orEmpty()

    private val _ytDlpVersion = MutableStateFlow<String?>(null)

    /** Versão do yt-dlp em uso; null enquanto carrega. */
    val ytDlpVersion: StateFlow<String?> = _ytDlpVersion.asStateFlow()

    init {
        viewModelScope.launch {
            _ytDlpVersion.value = runCatching { (application as PebaApp).youtubeDl.ytDlpVersion() }
                .getOrNull() ?: "?"
        }
    }
}
