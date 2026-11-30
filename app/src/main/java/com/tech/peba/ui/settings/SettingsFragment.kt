package com.tech.peba.ui.settings

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.tech.peba.PebaApp
import com.tech.peba.R
import com.tech.peba.settings.AppSettings
import com.tech.peba.ui.about.AboutActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Itens da tela de Configurações (definidos em res/xml/preferences.xml).
 * A maioria é salva sozinha pelo Android; aqui só tratamos o botão "Atualizar yt-dlp agora".
 */
class SettingsFragment : PreferenceFragmentCompat() {

    private val app get() = requireActivity().application as PebaApp
    private var updating = false

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        versionPreference().setOnPreferenceClickListener {
            updateNow()
            true
        }
        findPreference<Preference>(AppSettings.KEY_ABOUT)?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
            true
        }
        showVersion()
    }

    private fun versionPreference(): Preference = findPreference(AppSettings.KEY_YTDLP_VERSION)!!

    private fun showVersion(extra: String? = null) {
        launchInScreen {
            val version = runCatching { app.youtubeDl.ytDlpVersion() }.getOrNull() ?: "?"
            val summary = getString(R.string.settings_version_summary, version)
            versionPreference().summary = if (extra == null) summary else "$extra\n$summary"
        }
    }

    private fun updateNow() {
        if (updating) return
        // Trocar o yt-dlp com downloads rodando pode quebrá-los
        if (app.downloadTracker.queue.value.isNotEmpty()) {
            versionPreference().summary = getString(R.string.settings_update_wait_downloads)
            return
        }
        updating = true
        versionPreference().summary = getString(R.string.settings_updating)
        launchInScreen {
            val message = try {
                if (app.youtubeDl.updateNow()) getString(R.string.settings_update_done)
                else getString(R.string.settings_update_already_latest)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                getString(R.string.settings_update_failed, e.message ?: "")
            } finally {
                updating = false
            }
            showVersion(message)
        }
    }

    /** Roda [block] numa coroutine que é cancelada se a tela for fechada. */
    private fun launchInScreen(block: suspend () -> Unit) {
        lifecycleScope.launch { block() }
    }
}
