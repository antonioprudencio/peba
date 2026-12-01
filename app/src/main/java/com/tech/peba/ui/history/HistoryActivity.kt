package com.tech.peba.ui.history

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tech.peba.R
import com.tech.peba.databinding.ActivityHistoryBinding
import com.tech.peba.history.DownloadRecord
import com.tech.peba.history.DownloadStatus
import com.tech.peba.storage.FileActions
import com.tech.peba.ui.main.MainActivity
import kotlinx.coroutines.launch

/**
 * Tela de histórico: lista os downloads e permite abrir, compartilhar,
 * baixar de novo e apagar.
 */
class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private val viewModel: HistoryViewModel by viewModels()
    private val adapter = HistoryAdapter(::onAction)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding()

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_clear_history) confirmClearHistory()
            item.itemId == R.id.action_clear_history
        }
        binding.list.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.records.collect { records ->
                    if (records == null) return@collect // ainda carregando
                    adapter.submitList(records)
                    binding.textEmpty.visibility = if (records.isEmpty()) View.VISIBLE else View.GONE
                    // Lista vazia: não há o que limpar
                    binding.toolbar.menu.findItem(R.id.action_clear_history)?.isEnabled = records.isNotEmpty()
                }
            }
        }
    }

    private fun onAction(record: DownloadRecord, action: HistoryAction) {
        when (action) {
            HistoryAction.OPEN -> withExistingFile(record) { uri ->
                FileActions.open(this, uri, record.mimeType)
            }
            HistoryAction.SHARE -> withExistingFile(record) { uri ->
                FileActions.share(this, uri, record.mimeType)
            }
            HistoryAction.DOWNLOAD_AGAIN -> downloadAgain(record)
            HistoryAction.DELETE -> confirmDelete(record)
        }
    }

    /** Só executa [block] se o arquivo ainda existir; senão avisa e oferece tirar do histórico. */
    private fun withExistingFile(record: DownloadRecord, block: (android.net.Uri) -> Unit) {
        val uri = record.fileUri?.toUri() ?: return
        lifecycleScope.launch {
            if (viewModel.fileExists(record)) {
                block(uri)
            } else {
                MaterialAlertDialogBuilder(this@HistoryActivity)
                    .setTitle(R.string.file_missing_title)
                    .setMessage(R.string.file_missing_message)
                    .setPositiveButton(R.string.action_remove_from_history) { _, _ ->
                        viewModel.remove(record, deleteFile = false)
                    }
                    .setNegativeButton(R.string.action_cancel, null)
                    .show()
            }
        }
    }

    /** Volta para a tela principal com o link já preenchido e buscado. */
    private fun downloadAgain(record: DownloadRecord) {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, record.sourceUrl)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    /** "Limpar histórico": tira tudo da lista e, se o usuário quiser, apaga os arquivos também. */
    private fun confirmClearHistory() {
        val count = viewModel.records.value?.size ?: 0
        if (count == 0) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.clear_history_title)
            .setMessage(resources.getQuantityString(R.plurals.clear_history_message, count, count))
            .setPositiveButton(R.string.clear_history_list_only) { _, _ ->
                viewModel.clearAll(deleteFiles = false)
            }
            .setNeutralButton(R.string.clear_history_with_files) { _, _ ->
                viewModel.clearAll(deleteFiles = true) { failed ->
                    if (failed > 0) {
                        Toast.makeText(
                            this,
                            resources.getQuantityString(R.plurals.clear_history_files_failed, failed, failed),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmDelete(record: DownloadRecord) {
        // Download com erro não tem arquivo: só sai da lista
        if (record.status == DownloadStatus.FAILED) {
            viewModel.remove(record, deleteFile = false)
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setMessage(getString(R.string.delete_message, record.fileName ?: record.title))
            .setPositiveButton(R.string.action_delete_file) { _, _ ->
                viewModel.remove(record, deleteFile = true) { fileDeleted ->
                    if (!fileDeleted) {
                        Toast.makeText(this, R.string.delete_file_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNeutralButton(R.string.action_remove_from_history) { _, _ ->
                viewModel.remove(record, deleteFile = false)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun applySystemBarPadding() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, 0)
            binding.list.setPadding(0, 0, 0, bars.bottom)
            insets
        }
    }
}
