package com.tech.peba.download

import android.content.Context
import androidx.annotation.StringRes
import com.tech.peba.R
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Tipos de erro que o usuário entende. Cada um tem uma mensagem em strings.xml.
 *
 * Para reconhecer um erro novo do yt-dlp: crie um item aqui, a mensagem em
 * strings.xml e o trecho de texto em [DownloadError.classify].
 */
enum class DownloadError(@StringRes val messageRes: Int) {
    NO_INTERNET(R.string.error_no_internet),
    INVALID_LINK(R.string.error_invalid_link),
    UNSUPPORTED_SITE(R.string.error_unsupported_site),
    PRIVATE_VIDEO(R.string.error_private_video),
    UNAVAILABLE(R.string.error_unavailable),
    LOGIN_REQUIRED(R.string.error_login_required),
    GEO_BLOCKED(R.string.error_geo_blocked),
    LIVE_NOT_STARTED(R.string.error_live_not_started),
    FORMAT_NOT_AVAILABLE(R.string.error_format_not_available),
    BLOCKED_BY_SITE(R.string.error_blocked_by_site),
    TOO_MANY_REQUESTS(R.string.error_too_many_requests),
    NO_SPACE(R.string.error_no_space),
    UNKNOWN(R.string.error_unknown_with_detail);

    companion object {

        /**
         * Descobre o tipo de erro a partir da exceção. Olha o tipo da exceção e o texto
         * que o yt-dlp escreveu (em inglês). A ordem importa: o primeiro que bater vence.
         */
        fun classify(error: Throwable): DownloadError {
            when (error) {
                is UnknownHostException, is SocketTimeoutException -> return NO_INTERNET
            }
            val text = error.message.orEmpty().lowercase()
            return when {
                text.containsAny("no space left", "enospc") -> NO_SPACE
                // Falhas de rede inconfundíveis (o endereço nem foi encontrado)
                text.containsAny(
                    "failed to resolve", "getaddrinfo failed", "name or service not known",
                    "temporary failure in name resolution", "network is unreachable",
                    "no address associated with hostname", "connection refused", "connection reset",
                    "timed out",
                ) -> NO_INTERNET
                text.containsAny("unsupported url", "is not a valid url") -> UNSUPPORTED_SITE
                text.containsAny("private video", "video is private") -> PRIVATE_VIDEO
                text.containsAny("sign in to confirm", "confirm you're not a bot", "confirm you’re not a bot",
                    "login required", "requires authentication", "members-only", "join this channel") -> LOGIN_REQUIRED
                text.containsAny("not available in your country", "geo restricted", "geo-restricted") -> GEO_BLOCKED
                text.containsAny("live event will begin", "premieres in", "this live event") -> LIVE_NOT_STARTED
                text.containsAny("requested format is not available", "no video formats found") -> FORMAT_NOT_AVAILABLE
                text.containsAny("video unavailable", "video is unavailable", "has been removed",
                    "no longer available", "account associated with this video has been terminated",
                    "http error 404", "http error 410") -> UNAVAILABLE
                text.contains("http error 429") || text.contains("too many requests") -> TOO_MANY_REQUESTS
                text.contains("http error 403") -> BLOCKED_BY_SITE
                // "Unable to download webpage" sem código HTTP = a página nem respondeu
                text.contains("unable to download webpage") && !text.contains("http error") -> NO_INTERNET
                error is IOException && text.isEmpty() -> NO_INTERNET
                else -> UNKNOWN
            }
        }

        /**
         * Mensagem pronta para mostrar. Para erros desconhecidos, inclui a linha
         * "ERROR:" do yt-dlp, que ajuda quem for investigar.
         */
        fun friendlyMessage(context: Context, error: Throwable): String {
            val kind = classify(error)
            return if (kind == UNKNOWN) {
                context.getString(kind.messageRes, shortTechnicalMessage(error.message))
            } else {
                context.getString(kind.messageRes)
            }
        }

        /** O yt-dlp mistura avisos (WARNING) com o erro; pega só a linha "ERROR: ...". */
        fun shortTechnicalMessage(raw: String?): String {
            val lines = raw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
            val error = lines.lastOrNull { it.startsWith("ERROR:") }?.removePrefix("ERROR:")?.trim()
            return error ?: lines.lastOrNull() ?: "?"
        }

        private fun String.containsAny(vararg parts: String) = parts.any { contains(it) }
    }
}
