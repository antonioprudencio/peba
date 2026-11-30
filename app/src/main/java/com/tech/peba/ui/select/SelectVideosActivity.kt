package com.tech.peba.ui.select

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tech.peba.R
import com.tech.peba.databinding.ActivitySelectVideosBinding
import com.tech.peba.download.DownloadOption
import com.tech.peba.ui.formatTime
import com.tech.peba.ui.label
import kotlinx.coroutines.launch

/**
 * Tela para escolher quais vídeos de uma playlist ou canal baixar.
 * Abra com [SelectVideosActivity.start]. Responsabilidade: desenhar o estado e repassar cliques.
 */
class SelectVideosActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySelectVideosBinding
    private val viewModel: SelectVideosViewModel by viewModels()
    private val adapter = SelectVideosAdapter(formatTime = { formatTime(it) }, onToggle = { viewModel.onToggle(it) })
    private val options = DownloadOption.forCollections

    /** Pede permissão de notificação (Android 13+). Baixa com ou sem permissão. */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { download() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySelectVideosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding()

        binding.list.adapter = adapter
        binding.inputQuality.setSimpleItems(options.map { it.label(this) }.toTypedArray())
        setupListeners()

        viewModel.load(intent.getStringExtra(EXTRA_URL).orEmpty())

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun setupListeners() {
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_select_all -> viewModel.onSelectAllVisible()
                R.id.action_clear_selection -> viewModel.onClearVisible()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
        binding.inputFilter.doAfterTextChanged { viewModel.onFilterChanged(it.toString()) }
        binding.inputQuality.setOnItemClickListener { _, _, position, _ ->
            options.getOrNull(position)?.let(viewModel::onOptionSelected)
        }
        binding.buttonDownload.setOnClickListener {
            if (needsNotificationPermission()) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                download()
            }
        }
    }

    private fun download() {
        val count = viewModel.onDownloadClicked()
        if (count == 0) return
        Toast.makeText(this, resources.getQuantityString(R.plurals.select_queued, count, count), Toast.LENGTH_SHORT).show()
        finish() // volta para a tela principal, que mostra a fila
    }

    private fun render(state: SelectUiState) {
        val collection = state.collection
        binding.toolbar.title = collection?.title ?: getString(R.string.select_title)
        binding.toolbar.subtitle =
            if (collection == null) null
            else getString(R.string.select_counter, state.selectedIds.size, state.total)

        binding.sectionLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE
        binding.sectionControls.visibility = if (collection != null) View.VISIBLE else View.GONE

        val visible = state.visibleEntries
        adapter.submitList(visible.map { SelectRow(it, it.id in state.selectedIds) })

        // Mensagem no meio da tela: erro, lista vazia ou filtro sem resultado
        val message = when {
            state.error != null -> state.error
            state.isLoading -> null
            collection == null -> getString(R.string.select_not_a_list)
            collection.entries.isEmpty() -> getString(R.string.select_empty)
            visible.isEmpty() -> getString(R.string.select_no_match)
            else -> null
        }
        binding.textMessage.text = message
        binding.textMessage.visibility = if (message != null) View.VISIBLE else View.GONE

        binding.inputQuality.setText(state.option.label(this), false)
        val count = state.selectedIds.size
        binding.buttonDownload.isEnabled = count > 0
        binding.buttonDownload.text = resources.getQuantityString(R.plurals.select_download_button, count, count)
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun applySystemBarPadding() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_URL = "url"

        /** Abre a seleção para a playlist/canal deste [url]. */
        fun start(context: Context, url: String) {
            context.startActivity(Intent(context, SelectVideosActivity::class.java).putExtra(EXTRA_URL, url))
        }
    }
}
