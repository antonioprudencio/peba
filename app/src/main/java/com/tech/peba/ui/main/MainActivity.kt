package com.tech.peba.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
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
import com.tech.peba.download.DownloadProgress
import com.tech.peba.download.VideoDetails
import com.tech.peba.storage.FileActions
import com.tech.peba.ui.history.HistoryActivity
import kotlinx.coroutines.launch

/**
 * Tela principal. Responsabilidade: desenhar o [MainUiState] e repassar cliques
 * ao [MainViewModel]. Nenhuma regra de negócio fica aqui.
 *
 * Também recebe links enviados pelo menu "Compartilhar" de outros apps.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    /** Vídeo desenhado por último, para não recarregar miniatura e lista à toa. */
    private var shownVideo: VideoDetails? = null

    /** Pede permissão de notificação (Android 13+). O download começa com ou sem permissão. */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.onDownloadClicked()
        }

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

        // Só na primeira criação: ao girar a tela o link já foi tratado
        if (savedInstanceState == null) handleSharedLink(intent)
    }

    /** Chamado quando a tela já está aberta e chega um novo link (launchMode="singleTop"). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedLink(intent)
    }

    private fun handleSharedLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val url = viewModel.onTextShared(text) ?: return
        binding.inputUrl.setText(url)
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
            if (needsNotificationPermission()) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onDownloadClicked()
            }
        }
        binding.buttonCancel.setOnClickListener {
            viewModel.onCancelClicked()
        }
        binding.buttonHistory.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        binding.buttonOpen.setOnClickListener {
            val done = viewModel.state.value.download as? DownloadProgress.Done ?: return@setOnClickListener
            FileActions.open(this, done.fileUri.toUri(), done.mimeType)
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun render(state: MainUiState) {
        // Durante um download dá para buscar o próximo vídeo; só a busca trava os campos
        binding.inputUrl.isEnabled = !state.isLoadingInfo
        binding.buttonFetch.isEnabled = !state.isLoadingInfo
        binding.layoutQuality.isEnabled = !state.isLoadingInfo
        binding.buttonDownload.isEnabled = state.canDownload
        binding.buttonCancel.visibility = if (state.download.isActive) View.VISIBLE else View.GONE
        val showOpen = state.download is DownloadProgress.Done && !state.isLoadingInfo
        if (showOpen && binding.buttonOpen.visibility != View.VISIBLE) {
            // Acabou de terminar: rola até o fim para o botão "Abrir arquivo" aparecer
            binding.root.post { binding.root.fullScroll(View.FOCUS_DOWN) }
        }
        binding.buttonOpen.visibility = if (showOpen) View.VISIBLE else View.GONE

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
        binding.inputQuality.setSimpleItems(video.options.map { it.label() }.toTypedArray())
    }

    private fun renderStatus(state: MainUiState) {
        val download = state.download
        val showProgress = state.isLoadingInfo || download.isActive
        binding.progress.visibility = if (showProgress) View.VISIBLE else View.INVISIBLE

        // A busca (ou o erro dela) aparece primeiro; senão, mostra o download
        binding.textStatus.text = when {
            state.isLoadingInfo -> {
                binding.progress.isIndeterminate = true
                getString(R.string.status_loading_info)
            }
            state.infoError != null -> getString(R.string.status_error, state.infoError)
            else -> downloadText(download, hasVideo = state.video != null)
        }
    }

    private fun downloadText(download: DownloadProgress, hasVideo: Boolean): String = when (download) {
        DownloadProgress.Idle ->
            getString(if (hasVideo) R.string.status_ready else R.string.status_idle)
        is DownloadProgress.Preparing -> {
            binding.progress.isIndeterminate = true
            getString(R.string.status_preparing) + "\n" + getString(R.string.status_background_hint)
        }
        is DownloadProgress.Downloading -> {
            binding.progress.isIndeterminate = false
            binding.progress.setProgressCompat(download.percent, true)
            getString(R.string.status_downloading, download.title, download.percent, formatTime(download.etaSeconds)) +
                "\n" + getString(R.string.status_background_hint)
        }
        is DownloadProgress.Saving -> {
            binding.progress.isIndeterminate = true
            getString(R.string.status_saving)
        }
        is DownloadProgress.Done -> getString(R.string.status_done, download.title, download.fileName)
        is DownloadProgress.Failed -> getString(R.string.status_error, download.message)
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
