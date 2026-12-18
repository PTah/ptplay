package ru.ptplay.app.torrent

import android.net.Uri
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TorrServerFile(
    val id: Int,
    val path: String,
    val length: Long,
)

data class TorrServerStream(
    val url: String,
    val hash: String,
    val file: TorrServerFile,
)

class TorrServerClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun openTrack(settings: PlayerSettings, link: String, title: String): TorrServerStream {
        val base = normalizeTorrServer(settings.streamUrl)
        if (base.isBlank()) throw IOException("Не задан адрес TorrServer")
        val added = post(base, settings, JSONObject().put("action", "add").put("link", link).put("title", title).put("save_to_db", false))
        val hash = added.optString("hash").ifBlank { added.optString("Hash") }
        if (hash.isBlank()) throw IOException("TorrServer не принял раздачу")
        val ready = waitFiles(base, settings, hash)
        val file = pickAudioFile(ready, title, settings)
            ?: throw IOException("В раздаче нет подходящего аудиофайла")
        val name = file.path.substringAfterLast('/').substringAfterLast('\\')
        val encoded = URLEncoder.encode(name, Charsets.UTF_8.name()).replace("+", "%20")
        val url = "$base/stream/$encoded?link=${Uri.encode(hash)}&index=${file.id}&play"
        return TorrServerStream(url, hash, file)
    }

    private fun waitFiles(base: String, settings: PlayerSettings, hash: String): List<TorrServerFile> {
        repeat(80) {
            val got = post(base, settings, JSONObject().put("action", "get").put("hash", hash))
            val files = parseFiles(got)
            if (files.isNotEmpty()) return files
            Thread.sleep(500)
        }
        throw IOException("TorrServer не получил список файлов раздачи")
    }

    private fun post(base: String, settings: PlayerSettings, body: JSONObject): JSONObject {
        val request = Request.Builder()
            .url("$base/torrents")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .applyAuth(settings)
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw IOException("TorrServer отказал в доступе. Проверьте логин и пароль.")
            }
            if (!response.isSuccessful) {
                throw IOException("TorrServer ответил ${response.code}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) return JSONObject()
            return JSONObject(text)
        }
    }

    private fun parseFiles(obj: JSONObject): List<TorrServerFile> {
        val arr = obj.optJSONArray("file_stats") ?: obj.optJSONArray("FileStats") ?: JSONArray()
        val out = ArrayList<TorrServerFile>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val path = item.optString("path").ifBlank { item.optString("Path") }
            if (path.isBlank()) continue
            val id = when {
                item.has("id") -> item.optInt("id")
                item.has("Id") -> item.optInt("Id")
                else -> i + 1
            }
            val length = when {
                item.has("length") -> item.optLong("length")
                else -> item.optLong("Length")
            }
            out += TorrServerFile(id, path, length)
        }
        return out
    }
}

fun normalizeTorrServer(url: String): String = url.trim().trimEnd('/')

fun isTorrServerUri(uri: Uri, settings: PlayerSettings): Boolean {
    val base = normalizeTorrServer(settings.streamUrl)
    if (base.isBlank()) return false
    val host = Uri.parse(base).host ?: return false
    return uri.host.equals(host, ignoreCase = true) && uri.path.orEmpty().contains("/stream")
}

private fun Request.Builder.applyAuth(settings: PlayerSettings): Request.Builder {
    if (settings.streamUser.isNotBlank()) {
        header("Authorization", Credentials.basic(settings.streamUser, settings.streamPassword))
    }
    return this
}
