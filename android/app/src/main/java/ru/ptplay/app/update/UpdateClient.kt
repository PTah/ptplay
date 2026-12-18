package ru.ptplay.app.update

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val url: String,
    val sha256: String?,
    val mandatory: Boolean,
    val note: String?,
)

class UpdateClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun latestGithub(): UpdateInfo {
        val request = Request.Builder()
            .url(GITHUB_LATEST)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ptplay")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 404) error("На GitHub ещё нет релиза")
            if (!response.isSuccessful) error("GitHub ответил ${response.code}")
            val json = JSONObject(body)
            val version = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            val assets = json.optJSONArray("assets") ?: error("В релизе нет файлов")
            var apk = ""
            var shaUrl = ""
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                val name = asset.optString("name")
                val download = asset.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && apk.isBlank()) apk = download
                if (name.endsWith(".sha256", ignoreCase = true) && shaUrl.isBlank()) shaUrl = download
            }
            if (version.isBlank() || apk.isBlank()) error("В релизе GitHub нет APK")
            val sha = if (shaUrl.isBlank()) null else readSha(shaUrl)
            return UpdateInfo(
                version = version,
                url = apk,
                sha256 = sha,
                mandatory = false,
                note = json.optString("body").trim().ifBlank { null },
            )
        }
    }

    fun download(info: UpdateInfo, dir: File, onProgress: (Long, Long) -> Unit): File {
        val part = File(dir, "ptplay-update.apk.part")
        val out = File(dir, "ptplay-update.apk")
        val expectedReady = info.sha256
        if (out.exists() && !expectedReady.isNullOrBlank() && sha256(out).equals(expectedReady, ignoreCase = true)) {
            onProgress(out.length(), out.length())
            return out
        }
        var lastError: Exception? = null
        repeat(8) { attempt ->
            try {
                fetch(info.url, part, onProgress)
                val expected = info.sha256
                if (!expected.isNullOrBlank()) {
                    val actual = sha256(part)
                    if (!actual.equals(expected, ignoreCase = true)) {
                        part.delete()
                        error("Хеш APK не совпал")
                    }
                }
                if (out.exists()) out.delete()
                if (!part.renameTo(out)) {
                    part.copyTo(out, overwrite = true)
                    part.delete()
                }
                onProgress(out.length(), out.length())
                return out
            } catch (err: Exception) {
                lastError = err
                if (attempt == 7) throw err
                Thread.sleep(1000L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Не удалось скачать обновление")
    }

    private fun fetch(url: String, part: File, onProgress: (Long, Long) -> Unit) {
        val existing = if (part.exists()) part.length() else 0L
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ptplay")
            .apply { if (existing > 0L) header("Range", "bytes=$existing-") }
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 416) {
                part.delete()
                error("Сервер не принял докачку")
            }
            if (!response.isSuccessful && response.code != 206) error("Не скачался APK: ${response.code}")
            val body = response.body ?: error("Пустой ответ обновления")
            val append = response.code == 206 && existing > 0L
            if (!append && existing > 0L) part.delete()
            val start = if (append) existing else 0L
            val total = when {
                body.contentLength() > 0 && append -> start + body.contentLength()
                body.contentLength() > 0 -> body.contentLength()
                else -> -1L
            }
            body.byteStream().use { input ->
                java.io.FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var readTotal = start
                    onProgress(readTotal, total)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        readTotal += read
                        onProgress(readTotal, total)
                    }
                    output.flush()
                }
            }
            if (total > 0 && part.length() < total) error("Загрузка оборвалась")
        }
    }

    private fun readSha(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ptplay")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string().orEmpty()
            return Regex("[0-9a-fA-F]{64}").find(text)?.value
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val GITHUB_LATEST = "https://api.github.com/repos/PTah/ptplay/releases/latest"
    }
}

fun versionNewer(remote: String, local: String): Boolean {
    val remoteParts = remote.trim().substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val localParts = local.trim().substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    for (index in 0 until 3) {
        val next = remoteParts.getOrElse(index) { 0 }
        val current = localParts.getOrElse(index) { 0 }
        if (next > current) return true
        if (next < current) return false
    }
    return false
}
