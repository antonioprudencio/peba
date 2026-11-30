package com.tech.peba.ui.history

import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tech.peba.R
import com.tech.peba.databinding.ItemDownloadBinding
import com.tech.peba.history.DownloadRecord
import com.tech.peba.history.DownloadStatus
import java.util.Date

/** O que o usuário pode fazer com um item do histórico. */
enum class HistoryAction { OPEN, SHARE, DOWNLOAD_AGAIN, DELETE }

/**
 * Desenha a lista do histórico. Não decide nada: quando o usuário toca em algo,
 * avisa a Activity por [onAction].
 */
class HistoryAdapter(
    private val onAction: (DownloadRecord, HistoryAction) -> Unit,
) : ListAdapter<DownloadRecord, HistoryAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDownloadBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ItemDownloadBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: DownloadRecord) {
            val context = binding.root.context
            val done = record.status == DownloadStatus.DONE
            val date = DateFormat.getDateFormat(context).format(Date(record.finishedAt)) + " " +
                DateFormat.getTimeFormat(context).format(Date(record.finishedAt))

            binding.textTitle.text = record.title
            binding.textDetails.text = if (done) {
                listOfNotNull(date, Formatter.formatShortFileSize(context, record.sizeBytes), record.fileName)
                    .joinToString(" · ")
            } else {
                "$date · " + context.getString(R.string.status_error, record.errorMessage.orEmpty())
            }
            binding.imageType.setImageResource(
                when {
                    !done -> R.drawable.ic_error
                    record.isAudio -> R.drawable.ic_music
                    else -> R.drawable.ic_movie
                }
            )

            // Tocar na linha abre o arquivo (se o download deu certo)
            binding.root.setOnClickListener {
                onAction(record, if (done) HistoryAction.OPEN else HistoryAction.DOWNLOAD_AGAIN)
            }
            binding.buttonMore.setOnClickListener { showMenu(it, record, done) }
        }

        private fun showMenu(anchor: View, record: DownloadRecord, done: Boolean) {
            PopupMenu(anchor.context, anchor).apply {
                inflate(R.menu.menu_history_item)
                // Sem arquivo não há o que abrir nem compartilhar
                menu.findItem(R.id.action_open).isVisible = done
                menu.findItem(R.id.action_share).isVisible = done
                setOnMenuItemClickListener { item ->
                    val action = when (item.itemId) {
                        R.id.action_open -> HistoryAction.OPEN
                        R.id.action_share -> HistoryAction.SHARE
                        R.id.action_download_again -> HistoryAction.DOWNLOAD_AGAIN
                        R.id.action_delete -> HistoryAction.DELETE
                        else -> return@setOnMenuItemClickListener false
                    }
                    onAction(record, action)
                    true
                }
                show()
            }
        }
    }

    private companion object {
        /** Ensina a lista a reconhecer itens iguais, para animar só o que mudou. */
        val DIFF = object : DiffUtil.ItemCallback<DownloadRecord>() {
            override fun areItemsTheSame(old: DownloadRecord, new: DownloadRecord) = old.id == new.id
            override fun areContentsTheSame(old: DownloadRecord, new: DownloadRecord) = old == new
        }
    }
}
