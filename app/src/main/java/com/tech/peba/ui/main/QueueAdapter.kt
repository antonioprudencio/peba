package com.tech.peba.ui.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tech.peba.R
import com.tech.peba.databinding.ItemQueueBinding
import com.tech.peba.download.QueueState
import com.tech.peba.download.QueuedDownload

/**
 * Desenha a fila de downloads na tela principal.
 * [label] transforma a opção (720p, MP3…) em texto; [formatTime] formata o tempo restante.
 */
class QueueAdapter(
    private val label: (QueuedDownload) -> String,
    private val formatTime: (Long) -> String,
    private val onCancel: (QueuedDownload) -> Unit,
) : ListAdapter<QueuedDownload, QueueAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemQueueBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ItemQueueBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: QueuedDownload) {
            val context = binding.root.context
            binding.textTitle.text = item.title
            binding.buttonCancel.setOnClickListener { onCancel(item) }

            val state = item.state
            val stateText = when (state) {
                QueueState.Waiting -> context.getString(R.string.queue_waiting)
                QueueState.Preparing -> context.getString(R.string.status_preparing)
                is QueueState.Downloading ->
                    context.getString(R.string.queue_downloading, state.percent, formatTime(state.etaSeconds))
                QueueState.Saving -> context.getString(R.string.status_saving)
            }
            binding.textState.text = "${label(item)} · $stateText"

            if (state is QueueState.Downloading) {
                binding.progress.isIndeterminate = false
                binding.progress.setProgressCompat(state.percent, true)
            } else if (state == QueueState.Waiting) {
                binding.progress.isIndeterminate = false
                binding.progress.setProgressCompat(0, false)
            } else {
                binding.progress.isIndeterminate = true
            }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<QueuedDownload>() {
            override fun areItemsTheSame(old: QueuedDownload, new: QueuedDownload) = old.id == new.id
            override fun areContentsTheSame(old: QueuedDownload, new: QueuedDownload) = old == new
        }
    }
}
