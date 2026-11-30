package com.tech.peba.ui.main

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tech.peba.R
import com.tech.peba.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

/**
 * Tela principal. Responsabilidade: desenhar o [MainUiState] e repassar cliques
 * ao [MainViewModel]. Nenhuma regra de negócio fica aqui.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding()

        binding.buttonDownload.setOnClickListener {
            viewModel.onDownloadClicked(binding.inputUrl.text.toString())
        }
        binding.buttonCancel.setOnClickListener {
            viewModel.onCancelClicked()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: MainUiState) {
        val busy = state is MainUiState.Preparing || state is MainUiState.Downloading
        binding.buttonDownload.isEnabled = !busy
        binding.inputUrl.isEnabled = !busy
        binding.buttonCancel.visibility = if (busy) View.VISIBLE else View.GONE
        binding.progress.visibility = if (busy) View.VISIBLE else View.INVISIBLE

        when (state) {
            MainUiState.Idle -> {
                binding.textStatus.text = getString(R.string.status_idle)
            }
            MainUiState.Preparing -> {
                binding.progress.isIndeterminate = true
                binding.textStatus.text = getString(R.string.status_preparing)
            }
            is MainUiState.Downloading -> {
                binding.progress.isIndeterminate = false
                binding.progress.setProgressCompat(state.percent, true)
                binding.textStatus.text =
                    getString(R.string.status_downloading, state.percent, formatEta(state.etaSeconds))
            }
            is MainUiState.Done -> {
                binding.textStatus.text = getString(R.string.status_done, state.folderPath)
            }
            is MainUiState.Error -> {
                binding.textStatus.text = getString(R.string.status_error, state.message)
            }
        }
    }

    private fun formatEta(seconds: Long): String =
        if (seconds < 0) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)

    private fun applySystemBarPadding() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }
}
