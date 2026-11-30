package com.tech.peba.download

import org.json.JSONArray
import org.json.JSONObject

/**
 * Lê o JSON que o yt-dlp imprime com "-J --flat-playlist" e transforma nos modelos do app.
 *
 * - Vídeo: o JSON tem "formats" (resoluções) → [FetchResult.Single].
 * - Playlist/canal: o JSON tem "_type": "playlist" e "entries" (só id, título, duração,
 *   miniatura; "flat" = sem abrir cada vídeo, por isso é rápido) → [FetchResult.Collection].
 */
object InfoParser {

    fun parse(json: String, requestedUrl: String, isChannel: Boolean): FetchResult {
        val root = JSONObject(json)
        return if (root.optString("_type") == "playlist") {
            FetchResult.Collection(parseCollection(root, requestedUrl, isChannel))
        } else {
            FetchResult.Single(parseVideo(root, requestedUrl))
        }
    }

    private fun parseVideo(root: JSONObject, url: String): VideoDetails {
        val heights = root.optJSONArray("formats").objects()
            .filter { it.optString("vcodec", "none") != "none" && it.optInt("height", 0) > 0 }
            .map { it.optInt("height") }
            .distinct()
            .sortedDescending()

        val options = buildList {
            add(DownloadOption.BestVideo)
            heights.forEach { add(DownloadOption.Video(it)) }
            add(DownloadOption.AudioMp3)
            add(DownloadOption.AudioM4a)
        }
        return VideoDetails(
            url = url,
            title = root.text("title") ?: root.text("fulltitle") ?: url,
            uploader = root.text("uploader") ?: root.text("channel"),
            durationSeconds = root.optDouble("duration", 0.0).toInt(),
            thumbnailUrl = root.text("thumbnail"),
            options = options,
            playlistUrl = playlistUrlOf(url),
        )
    }

    private fun parseCollection(root: JSONObject, url: String, isChannel: Boolean): CollectionDetails {
        val entries = root.optJSONArray("entries").objects().mapNotNull { entry ->
            val id = entry.text("id") ?: return@mapNotNull null
            // Ignora itens que são outras listas (ex.: aba "Playlists" de um canal):
            // baixá-los como se fossem vídeos baixaria playlists inteiras
            if (entry.optString("ie_key").equals("YoutubeTab", ignoreCase = true) ||
                entry.optString("url").contains("playlist?list=")
            ) return@mapNotNull null
            val isYoutube = entry.optString("ie_key").equals("Youtube", ignoreCase = true)
            CollectionEntry(
                id = id,
                url = entry.text("url")?.takeIf { it.startsWith("http") }
                    ?: entry.text("webpage_url")
                    ?: if (isYoutube) "https://www.youtube.com/watch?v=$id" else return@mapNotNull null,
                title = entry.text("title") ?: id,
                durationSeconds = entry.optDouble("duration", -1.0).toInt(),
                // YouTube: endereço fixo de miniatura média (320x180), sempre disponível e leve
                thumbnailUrl = if (isYoutube) "https://i.ytimg.com/vi/$id/mqdefault.jpg" else bestThumbnail(entry),
            )
        }
        val title = root.text("title") ?: url
        return CollectionDetails(
            url = url,
            // Canais vêm como "Nome - Videos"; tiramos o sufixo
            title = title.removeSuffix(" - Videos").removeSuffix(" - Vídeos"),
            uploader = root.text("uploader") ?: root.text("channel"),
            isChannel = isChannel,
            entries = entries,
        )
    }

    /** Miniatura de tamanho médio (a lista vem da menor para a maior). */
    private fun bestThumbnail(entry: JSONObject): String? {
        val thumbs = entry.optJSONArray("thumbnails").objects().mapNotNull { it.text("url") }
        return thumbs.getOrNull(thumbs.size / 2) ?: entry.text("thumbnail")
    }

    /** "watch?v=X&list=Y" → "https://www.youtube.com/playlist?list=Y" (null se não houver lista). */
    fun playlistUrlOf(url: String): String? {
        if (!url.contains("youtu")) return null
        val list = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)?.groupValues?.get(1) ?: return null
        return "https://www.youtube.com/playlist?list=$list"
    }

    /** Texto do campo, ou null se faltar ou estiver vazio. */
    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
