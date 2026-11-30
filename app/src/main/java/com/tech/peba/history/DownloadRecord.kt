package com.tech.peba.history

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Uma linha do histórico de downloads (tabela "downloads" do banco). */
@Entity(tableName = "downloads")
data class DownloadRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** Título do vídeo. */
    val title: String,
    /** Link original (YouTube etc.). */
    val sourceUrl: String,
    /** Quando terminou, em milissegundos desde 1970 (System.currentTimeMillis). */
    val finishedAt: Long,
    val status: DownloadStatus,

    // Preenchidos só quando status = DONE
    /** Endereço do arquivo em Downloads/Peba (content://...). */
    val fileUri: String? = null,
    /** Nome do arquivo; vídeos de playlist vêm com a pasta: "Minha playlist/Vídeo.mp4". */
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long = 0,

    /** Preenchido só quando status = FAILED. */
    val errorMessage: String? = null,
) {
    val isAudio: Boolean
        get() = mimeType?.startsWith("audio/") == true
}

/** Como o download terminou. Gravado no banco pelo nome (ex.: "DONE"). */
enum class DownloadStatus { DONE, FAILED }
