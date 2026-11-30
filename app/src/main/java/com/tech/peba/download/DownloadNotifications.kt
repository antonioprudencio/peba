package com.tech.peba.download

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tech.peba.R
import com.tech.peba.storage.FileActions
import com.tech.peba.ui.main.MainActivity

/** Monta e mostra as notificações de download. */
class DownloadNotifications(context: Context) {

    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    /** O Android 8+ exige um canal antes de mostrar notificações. Pode ser chamado várias vezes. */
    fun createChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.notification_channel_downloads))
            .build()
        manager.createNotificationChannel(channel)
    }

    /**
     * Notificação fixa enquanto há downloads na fila.
     * [title] e [text] já vêm prontos do serviço (ex.: "Baixando 2 vídeos" / "1 na fila").
     * [percent] null = barra indeterminada. O botão Cancelar cancela todos.
     */
    fun progress(title: String, text: String, percent: Int?): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(0, context.getString(R.string.action_cancel_all), cancelIntent())
            .build()

    fun showProgress(title: String, text: String, percent: Int?) =
        notify(ID_PROGRESS, progress(title, text, percent))

    /** Avisa que terminou. Tocar na notificação abre o arquivo. Um aviso por download. */
    fun showDone(downloadId: String, title: String, fileUri: Uri, mimeType: String) = notify(
        resultId(downloadId),
        resultBuilder(title, context.getString(R.string.notification_done_tap_to_open))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(openFileIntent(fileUri, mimeType))
            .build(),
    )

    fun showFailed(downloadId: String, title: String, message: String) = notify(
        resultId(downloadId),
        resultBuilder(title, context.getString(R.string.status_error, message))
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .build(),
    )

    /** Cada download ganha seu próprio aviso de resultado (números a partir de 1000). */
    private fun resultId(downloadId: String) = 1000 + (downloadId.hashCode() and 0x7fff)

    private fun resultBuilder(title: String, text: String) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())

    /** No Android 13+ o usuário pode negar notificações; nesse caso apenas não mostramos. */
    private fun notify(id: Int, notification: Notification) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted || android.os.Build.VERSION.SDK_INT < 33) {
            manager.notify(id, notification)
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openFileIntent(fileUri: Uri, mimeType: String): PendingIntent = PendingIntent.getActivity(
        context,
        2,
        FileActions.viewIntent(fileUri, mimeType),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun cancelIntent(): PendingIntent = PendingIntent.getService(
        context,
        1,
        DownloadService.cancelAllIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL_ID = "downloads"
        const val ID_PROGRESS = 1
    }
}
