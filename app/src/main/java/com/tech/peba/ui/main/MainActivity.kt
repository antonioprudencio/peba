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
import com.tech.peba.download.CollectionDetails
import com.tech.peba.download.DownloadOption
import com.tech.peba.download.DownloadResult
import com.tech.peba.download.VideoDetails
import com.tech.peba.storage.FileActions
import com.tech.peba.ui.formatTime
import com.tech.peba.ui.label
import com.tech.peba.ui.history.HistoryActivity
import com.tech.peba.ui.select.SelectVideosActivity
import com.tech.peba.ui.settings.SettingsActivity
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

    private val queueAdapter = QueueAdapter(
        label = { it.option.label() },
        formatTime = { formatTime(it) },
        onCancel = { viewModel.onCancelClicked(it.id) },
    )

    /** Vídeo desenhado por último, para não recarregar miniatura e lista à toa. */
    private var shownVideo: VideoDetails? = null

    /** Playlist/canal desenhado por último. */
    private var shownCollection: CollectionDetails? = null

    /** Tamanho da fila no último desenho, para rolar até ela quando um item entra. */
    private var shownQueueSize = 0

    /** Ao marcar "Baixar automaticamente": já pede a permissão de notificação (Android 13+). */
    private val notificationPermissionOnly =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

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
        binding.listQueue.adapter = queueAdapter
        binding.listQueue.itemAnimator = null // a lista muda várias vezes por segundo; sem piscar
        setupListeners()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }

        // Só na primeira criação: ao girar a tela o link já foi tratado
        if (savedInstanceState == null) handleSharedLink(intent)
    }

    /** Ao voltar das Configurações: a qualidade padrão ou o download automático podem ter mudado. */
    override fun onResume() {
        super.onResume()
        viewModel.refreshSettings()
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
        binding.checkAutoDownload.setOnClickListener {
            val enabled = binding.checkAutoDownload.isChecked
            viewModel.onAutoDownloadChanged(enabled)
            if (enabled && needsNotificationPermission()) {
                notificationPermissionOnly.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        binding.buttonDefaultQuality.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.buttonCancelFetch.setOnClickListener {
            viewModel.onCancelFetchClicked()
        }
        binding.buttonOpenPlaylist.setOnClickListener {
            val playlistUrl = viewModel.state.value.video?.playlistUrl ?: return@setOnClickListener
            binding.inputUrl.setText(playlistUrl)
            viewModel.onFetchClicked(playlistUrl)
        }
        binding.buttonChooseVideos.setOnClickListener {
            val collection = viewModel.state.value.collection ?: return@setOnClickListener
            SelectVideosActivity.start(this, collection.url)
        }
        binding.buttonHistory.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        binding.buttonSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.buttonOpen.setOnClickListener {
            val done = viewModel.state.value.lastResult as? DownloadResult.Done ?: return@setOnClickListener
            FileActions.open(this, done.fileUri.toUri(), done.mimeType)
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun render(state: MainUiState) {
        // Só a busca trava os campos; dá para buscar o próximo vídeo durante os downloads
        binding.inputUrl.isEnabled = !state.isLoadingInfo
        binding.buttonFetch.isEnabled = !state.isLoadingInfo
        binding.layoutQuality.isEnabled = !state.isLoadingInfo
        binding.buttonDownload.isEnabled = state.canDownload
        if (binding.checkAutoDownload.isChecked != state.autoDownload) {
            binding.checkAutoDownload.isChecked = state.autoDownload
        }
        binding.buttonDefaultQuality.text = getString(R.string.auto_download_default, state.defaultOption.label())
        // Durante a busca, "Buscar" vira "Cancelar busca"
        binding.buttonFetch.visibility = if (state.isLoadingInfo) View.GONE else View.VISIBLE
        binding.buttonCancelFetch.visibility = if (state.isLoadingInfo) View.VISIBLE else View.GONE
        binding.progress.visibility = if (state.isLoadingInfo) View.VISIBLE else View.INVISIBLE
        binding.buttonOpen.visibility =
            if (state.lastResult is DownloadResult.Done && !state.isLoadingInfo) View.VISIBLE else View.GONE

        renderVideo(state.video)
        renderCollection(state.collection)
        binding.inputQuality.setText(state.selectedOption.label(), false)
        binding.textStatus.text = statusText(state)
        renderQueue(state)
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
        binding.buttonOpenPlaylist.visibility = if (video.playlistUrl != null) View.VISIBLE else View.GONE
    }

    private fun renderCollection(collection: CollectionDetails?) {
        binding.cardCollection.visibility = if (collection != null) View.VISIBLE else View.GONE
        if (collection == null || collection == shownCollection) {
            shownCollection = collection
            return
        }
        shownCollection = collection

        binding.textCollectionTitle.text = collection.title
        val count = getString(
            if (collection.isChannel) R.string.collection_count_channel else R.string.collection_count_playlist,
            collection.entries.size,
        )
        binding.textCollectionMeta.text = listOfNotNull(count, collection.uploader).joinToString(" · ")
        binding.imageCollection.load(collection.thumbnailUrl)
    }

    private fun renderQueue(state: MainUiState) {
        val queue = state.queue
        binding.sectionQueue.visibility = if (queue.isEmpty()) View.GONE else View.VISIBLE
        binding.textQueueTitle.text = getString(R.string.queue_title, queue.size)
        queueAdapter.submitList(queue)

        // Entrou um item novo na fila: rola até o fim para o usuário ver
        if (queue.size > shownQueueSize) {
            binding.root.post { binding.root.fullScroll(View.FOCUS_DOWN) }
        }
        shownQueueSize = queue.size
    }

    /** Mensagem abaixo do cartão. A busca (ou o erro dela) tem prioridade. */
    private fun statusText(state: MainUiState): String {
        val result = state.lastResult
        return when {
            state.isLoadingInfo -> getString(R.string.status_loading_collection)
            state.infoError != null -> state.infoError
            state.fetchCancelled -> getString(R.string.status_fetch_cancelled)
            result is DownloadResult.Done -> getString(R.string.status_done, result.title, result.pathInPeba)
            result is DownloadResult.Failed -> getString(R.string.status_failed, result.title, result.message)
            state.justQueued && state.autoQueued ->
                getString(R.string.status_auto_queued, state.selectedOption.label()) + "\n" + getString(R.string.status_background_hint)
            state.justQueued -> getString(R.string.status_queued) + "\n" + getString(R.string.status_background_hint)
            state.video != null -> getString(R.string.status_ready)
            state.collection != null -> getString(R.string.status_collection_ready)
            else -> getString(R.string.status_idle)
        }
    }

    private fun DownloadOption.label(): String = label(this@MainActivity)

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
