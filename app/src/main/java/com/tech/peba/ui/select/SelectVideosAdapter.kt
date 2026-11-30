package com.tech.peba.ui.select

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import com.tech.peba.databinding.ItemSelectVideoBinding
import com.tech.peba.download.CollectionEntry

/** Uma linha da lista: o vídeo e se está marcado. */
data class SelectRow(val entry: CollectionEntry, val selected: Boolean)

/** Desenha a lista de vídeos com caixa de seleção. Tocar na linha marca/desmarca. */
class SelectVideosAdapter(
    private val formatTime: (Long) -> String,
    private val onToggle: (CollectionEntry) -> Unit,
) : ListAdapter<SelectRow, SelectVideosAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemSelectVideoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ItemSelectVideoBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: SelectRow) {
            val entry = row.entry
            binding.textTitle.text = entry.title
            binding.textDuration.text = formatTime(entry.durationSeconds.toLong())
            binding.checkSelected.isChecked = row.selected
            binding.imageThumbnail.load(entry.thumbnailUrl)
            binding.root.setOnClickListener { onToggle(entry) }
            binding.checkSelected.setOnClickListener { onToggle(entry) }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<SelectRow>() {
            override fun areItemsTheSame(old: SelectRow, new: SelectRow) = old.entry.id == new.entry.id
            override fun areContentsTheSame(old: SelectRow, new: SelectRow) = old == new
        }
    }
}
