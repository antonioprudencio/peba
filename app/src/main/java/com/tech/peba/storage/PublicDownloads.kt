package com.tech.peba.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Arquivo já publicado na pasta Downloads do aparelho. */
data class SavedFile(
    /** Endereço do arquivo no MediaStore (content://...). Use para abrir, compartilhar e apagar. */
    val uri: Uri,
    /** Nome final. Pode ganhar " (1)" se já existir outro igual. */
    val displayName: String,
    /** Caminho dentro de Download/Peba, ex.: "Minha playlist/Vídeo (720p).mp4" ou só "Vídeo.mp4". */
    val pathInPeba: String,
    val mimeType: String,
    val sizeBytes: Long,
)

/**
 * Coloca arquivos na pasta pública **Download/Peba**, onde aparecem no app Arquivos,
 * na galeria e em outros apps. Usa o MediaStore, que não precisa de permissão de
 * armazenamento no Android 10+.
 */
class PublicDownloads(context: Context) {

    private val resolver = context.applicationContext.contentResolver

    /**
     * Copia [file] para Download/Peba (ou Download/Peba/[subfolder], ex.: nome da playlist)
     * e retorna onde ficou. O [file] original não é apagado.
     * O Android cria a subpasta sozinho se ela ainda não existir.
     */
    suspend fun publish(file: File, subfolder: String? = null): SavedFile = withContext(Dispatchers.IO) {
        val mimeType = mimeTypeOf(file)
        val folder = subfolder?.let(::safeFolderName)
        val relativePath = listOfNotNull(Environment.DIRECTORY_DOWNLOADS, FOLDER, folder).joinToString("/")
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            // "Pendente" esconde o arquivo dos outros apps enquanto ainda está sendo copiado
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("Não foi possível criar o arquivo em Downloads")

        try {
            resolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IOException("Não foi possível gravar em Downloads")

            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // não deixa arquivo pela metade
            throw e
        }

        val name = queryDisplayName(uri) ?: file.name
        SavedFile(
            uri = uri,
            displayName = name,
            pathInPeba = listOfNotNull(folder, name).joinToString("/"),
            mimeType = mimeType,
            sizeBytes = file.length(),
        )
    }

    /** Apaga o arquivo. Retorna false se ele já não existia ou se o app não tem mais acesso. */
    suspend fun delete(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(uri, null, null) > 0
        } catch (e: SecurityException) {
            // Acontece se o app foi reinstalado: o arquivo passa a "pertencer" a outro app
            false
        }
    }

    /** O arquivo ainda existe? (O usuário pode ter apagado pelo app Arquivos.) */
    suspend fun exists(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.query(uri, arrayOf(MediaStore.Downloads._ID), null, null, null)?.use { it.count > 0 } ?: false
        } catch (e: Exception) {
            false
        }
    }

    private fun queryDisplayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun mimeTypeOf(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"

    companion object {
        /** Subpasta dentro de Downloads. */
        const val FOLDER = "Peba"

        /**
         * Transforma um título (ex.: nome da playlist) num nome de pasta válido:
         * tira caracteres proibidos em nomes de arquivo (/ \ : * ? " < > |), espaços e pontos
         * nas pontas, e limita o tamanho. Título vazio vira "Playlist".
         */
        fun safeFolderName(title: String): String =
            title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '.')
                .take(80)
                .trim()
                .ifEmpty { "Playlist" }
    }
}
