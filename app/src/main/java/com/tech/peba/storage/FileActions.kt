package com.tech.peba.storage

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.tech.peba.R

/** Abrir e compartilhar arquivos baixados com outros apps (player, WhatsApp, etc.). */
object FileActions {

    /** Intent para abrir o arquivo no app padrão do usuário. */
    fun viewIntent(uri: Uri, mimeType: String?): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(context: Context, uri: Uri, mimeType: String?) {
        try {
            context.startActivity(viewIntent(uri, mimeType))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.error_no_app_to_open, Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, uri: Uri, mimeType: String?) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType ?: "*/*")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData dá à tela de compartilhar permissão para ler o nome e a prévia do arquivo
        send.clipData = ClipData.newUri(context.contentResolver, null, uri)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share)))
    }
}
