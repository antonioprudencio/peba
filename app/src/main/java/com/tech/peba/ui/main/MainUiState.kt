package com.tech.peba.ui.main

/** Todos os estados possíveis da tela principal. A Activity só desenha o estado atual. */
sealed interface MainUiState {
    /** Esperando o usuário colar um link. */
    data object Idle : MainUiState

    /** Preparando o youtube-dl (primeira execução) ou iniciando o download. */
    data object Preparing : MainUiState

    /** Baixando. [percent] vai de 0 a 100; [etaSeconds] pode ser negativo se desconhecido. */
    data class Downloading(val percent: Int, val etaSeconds: Long) : MainUiState

    /** Download concluído; [folderPath] é onde o arquivo foi salvo. */
    data class Done(val folderPath: String) : MainUiState

    /** Algo deu errado. */
    data class Error(val message: String) : MainUiState
}
