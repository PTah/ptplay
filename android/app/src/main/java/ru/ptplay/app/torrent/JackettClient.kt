package ru.ptplay.app.torrent

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException
import java.util.concurrent.TimeUnit

data class JackettHit(
    val title: String,
    val tracker: String,
    val magnet: String,
    val link: String,
    val seeders: Int,
    val size: Long,
    val category: String,
    val categories: List<Int>,
)

class JackettClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun search(settings: PlayerSettings, query: String): List<JackettHit> {
        val key = settings.indexerKey.trim()
        if (settings.indexerUrl.isBlank() || key.isBlank()) {
            throw IOException("Не задан адрес или ключ индексатора")
        }
        val first = request(settings.indexerUrl, key, query)
        if (first != null) return first
        val withPath = settings.indexerUrl.trim().trimEnd('/') + "/jackett"
        return request(withPath, key, query) ?: throw IOException("Индексатор не ответил")
    }

    private fun request(base: String, key: String, query: String): List<JackettHit>? {
        val root = base.trim().trimEnd('/')
        val url = root.toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegments("api/v2.0/indexers/all/results")
            ?.addQueryParameter("apikey", key)
            ?.addQueryParameter("Query", query)
            ?.build()
            ?: throw IOException("Некорректный адрес индексатора")
        val request = Request.Builder().url(url).get().header("Accept", "application/json").build()
        http.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (response.code == 401 || response.code == 403) {
                throw IOException("Индексатор отказал в доступе. Проверьте ключ.")
            }
            if (!response.isSuccessful) {
                throw IOException("Индексатор ответил ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            return parse(body)
        }
    }

    private fun parse(body: String): List<JackettHit> {
        val root = JSONObject(body)
        val results = root.optJSONArray("Results") ?: return emptyList()
        val out = ArrayList<JackettHit>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val title = item.optString("Title")
            if (title.isBlank()) continue
            val cats = item.optJSONArray("Category")
            val categories = buildList {
                if (cats != null) {
                    for (c in 0 until cats.length()) add(cats.optInt(c))
                }
            }
            out += JackettHit(
                title = title,
                tracker = item.optString("Tracker"),
                magnet = item.optString("MagnetUri"),
                link = item.optString("Link").ifBlank { item.optString("Guid") },
                seeders = item.optInt("Seeders"),
                size = item.optLong("Size"),
                category = item.optString("CategoryDesc"),
                categories = categories,
            )
        }
        return out
    }
}
