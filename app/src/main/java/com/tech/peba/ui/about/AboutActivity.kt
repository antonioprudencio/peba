package com.tech.peba.ui.about

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tech.peba.R
import com.tech.peba.databinding.ActivityAboutBinding
import kotlinx.coroutines.launch

/** Tela "Sobre": nome, versão, aviso de uso e softwares livres usados. */
class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding
    private val viewModel: AboutViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.textAppVersion.text = getString(R.string.about_app_version, viewModel.appVersion)
        binding.buttonLicense.setOnClickListener { openUrl(GPL_URL) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.ytDlpVersion.collect { version ->
                    binding.textEngineVersion.text = getString(R.string.about_engine_version, version ?: "…")
                }
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            // Sem navegador instalado: não há o que fazer
        }
    }

    private companion object {
        const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
    }
}
