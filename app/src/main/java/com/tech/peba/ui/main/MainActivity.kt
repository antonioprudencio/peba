package com.tech.peba.ui.main

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.load
import com.tech.peba.R
import com.tech.peba.databinding.ActivityMainBinding
import com.tech.peba.download.DownloadOption
import com.tech.peba.download.VideoDetails
import kotlinx.coroutines.launch

/**
 * Tela principal. Responsabilidade: desenhar o [MainUiState] e repassar cliques
 * ao [MainViewModel]. Nenhuma regra de negócio fica aqui.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    /** Vídeo desenhado por último, para não recarregar miniatura e lista à toa. */
    private var shownVideo: VideoDetails? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding()
        setupListeners()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun setupListeners() {
        binding.buttonFetch.setOnClickListener {
            viewModel.onFetchClicked(binding.inputUrl.text.toString())
        }
        binding.inputUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                viewModel.onFetchClicked(binding.inputUrl.text.toString())
                true
            } else {
                false
            }
        }
        binding.inputUrl.doAfterTextChanged { text ->
            viewModel.onUrlChanged(text.toString())
        }
        binding.inputQuality.setOnItemClickListener { _, _, position, _ ->
            shownVideo?.options?.getOrNull(position)?.let(viewModel::onOptionSelected)
        }
        binding.buttonDownload.setOnClickListener {
            viewModel.onDownloadClicked()
        }
        binding.buttonCancel.setOnClickListener {
            viewModel.onCancelClicked()
        }
    }

    private fun render(state: MainUiState) {
        val busy = state.isBusy
        binding.inputUrl.isEnabled = !busy
        binding.buttonFetch.isEnabled = !busy
        binding.layoutQuality.isEnabled = !busy
        binding.buttonDownload.isEnabled = !busy
        binding.buttonCancel.visibility =
            if (state.status is Status.Preparing || state.status is Status.Downloading) View.VISIBLE else View.GONE

        renderVideo(state.video)
        binding.inputQuality.setText(state.selectedOption.label(), false)
        renderStatus(state)
    }

    private fun renderVideo(video: VideoDetails?) {
        binding.cardVideo.visibility = if (video != null) View.VISIBLE else View.GONE
        if (video == null || video == shownVideo) {
            shownVideo = video
            return
        }
        shownVideo = video

        binding.textVideoTitle.text = video.title
        binding.textVideoMeta.text = listOfNotNull(video.uploader, formatTime(video.durationSeconds.toLong()))
            .joinToString(" · ")
        binding.imageThumbnail.load(video.thumbnailUrl)

        val labels = video.options.map { it.label() }
        binding.inputQuality.setSimpleItems(labels.toTypedArray())
    }

    private fun renderStatus(state: MainUiState) {
        val status = state.status
        binding.progress.visibility = if (state.isBusy) View.VISIBLE else View.INVISIBLE

        binding.textStatus.text = when (status) {
            Status.Idle ->
                getString(if (state.video == null) R.string.status_idle else R.string.status_ready)
            Status.LoadingInfo -> {
                binding.progress.isIndeterminate = true
                getString(R.string.status_loading_info)
            }
            Status.Preparing -> {
                binding.progress.isIndeterminate = true
                getString(R.string.status_preparing)
            }
            is Status.Downloading -> {
                binding.progress.isIndeterminate = false
                binding.progress.setProgressCompat(status.percent, true)
                getString(R.string.status_downloading, status.percent, formatTime(status.etaSeconds))
            }
            is Status.Done -> getString(R.string.status_done, status.folderPath)
            is Status.Error -> getString(R.string.status_error, status.message)
        }
    }

    /** Texto mostrado no seletor para cada opção. */
    private fun DownloadOption.label(): String = when (this) {
        DownloadOption.BestVideo -> getString(R.string.option_best)
        is DownloadOption.Video -> getString(R.string.option_video, height)
        DownloadOption.AudioMp3 -> getString(R.string.option_mp3)
        DownloadOption.AudioM4a -> getString(R.string.option_m4a)
    }

    /** Segundos → "mm:ss" ou "h:mm:ss". */
    private fun formatTime(seconds: Long): String {
        if (seconds < 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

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
