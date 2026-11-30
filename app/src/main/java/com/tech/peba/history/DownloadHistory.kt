package com.tech.peba.history

import androidx.core.net.toUri
import com.tech.peba.storage.PublicDownloads
import com.tech.peba.storage.SavedFile
import kotlinx.coroutines.flow.Flow

/**
 * Ponto único para ler e alterar o histórico.
 * Junta o banco ([DownloadRecordDao]) com os arquivos em Downloads ([PublicDownloads]).
 */
class DownloadHistory(
    private val dao: DownloadRecordDao,
    private val publicDownloads: PublicDownloads,
) {

    val records: Flow<List<DownloadRecord>> = dao.observeAll()

    suspend fun addDone(title: String, sourceUrl: String, file: SavedFile) {
        dao.insert(
            DownloadRecord(
                title = title,
                sourceUrl = sourceUrl,
                finishedAt = System.currentTimeMillis(),
                status = DownloadStatus.DONE,
                fileUri = file.uri.toString(),
                fileName = file.pathInPeba, // com a pasta da playlist, se houver
                mimeType = file.mimeType,
                sizeBytes = file.sizeBytes,
            )
        )
    }

    suspend fun addFailed(title: String, sourceUrl: String, message: String) {
        dao.insert(
            DownloadRecord(
                title = title,
                sourceUrl = sourceUrl,
                finishedAt = System.currentTimeMillis(),
                status = DownloadStatus.FAILED,
                errorMessage = message,
            )
        )
    }

    /** O arquivo deste registro ainda está em Downloads? */
    suspend fun fileExists(record: DownloadRecord): Boolean =
        record.fileUri?.let { publicDownloads.exists(it.toUri()) } ?: false

    /**
     * Remove o registro do histórico e, se [deleteFile] for true, apaga o arquivo também.
     * @return false se o arquivo não pôde ser apagado (o registro sai do histórico mesmo assim).
     */
    suspend fun remove(record: DownloadRecord, deleteFile: Boolean): Boolean {
        val fileDeleted = if (deleteFile && record.fileUri != null) {
            publicDownloads.delete(record.fileUri.toUri()) || !publicDownloads.exists(record.fileUri.toUri())
        } else {
            true
        }
        dao.delete(record)
        return fileDeleted
    }
}
