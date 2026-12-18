package ru.ptplay.app.catalog

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class CatalogTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val localTrackId: Long? = null,
)

class YandexCatalog {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun chart(token: String): List<CatalogTrack> {
        val request = Request.Builder()
            .url("https://api.music.yandex.net/landing3/chart/russia")
            .header("Authorization", "OAuth $token")
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 401 || response.code == 403) {
                throw IOException("Яндекс не принял токен")
            }
            if (!response.isSuccessful) {
                throw IOException("Яндекс ответил ${response.code}")
            }
            return parseChart(body)
        }
    }

    private fun parseChart(body: String): List<CatalogTrack> {
        val root = JSONObject(body)
        val result = root.optJSONObject("result") ?: throw IOException("Пустой ответ каталога")
        val chart = result.optJSONObject("chart") ?: result
        val tracks = chart.optJSONArray("tracks") ?: JSONArray()
        val out = mutableListOf<CatalogTrack>()
        for (i in 0 until tracks.length()) {
            val item = tracks.optJSONObject(i) ?: continue
            val track = item.optJSONObject("track") ?: item
            val title = track.optString("title")
            if (title.isBlank()) continue
            val artists = track.optJSONArray("artists") ?: JSONArray()
            val artist = buildString {
                for (a in 0 until artists.length()) {
                    val name = artists.optJSONObject(a)?.optString("name").orEmpty()
                    if (name.isBlank()) continue
                    if (isNotEmpty()) append(", ")
                    append(name)
                }
            }
            val albums = track.optJSONArray("albums") ?: JSONArray()
            val album = albums.optJSONObject(0)?.optString("title").orEmpty()
            out += CatalogTrack(
                id = track.opt("id")?.toString().orEmpty(),
                title = title,
                artist = artist,
                album = album,
            )
        }
        return out
    }
}

fun matchLocal(title: String, artist: String, library: List<ru.ptplay.app.library.Track>): Long? {
    val wantTitle = normalize(title)
    val wantArtist = normalize(artist)
    if (wantTitle.isBlank()) return null
    return library.firstOrNull { track ->
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val titleHit = title == wantTitle ||
            (wantArtist.isNotBlank() && title.contains(wantTitle) && title.contains(wantArtist))
        titleHit && (wantArtist.isBlank() || artist.contains(wantArtist) || wantArtist.contains(artist) || title.contains(wantArtist))
    }?.id
}

private fun normalize(value: String): String =
    value.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
