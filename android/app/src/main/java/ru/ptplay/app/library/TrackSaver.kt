package ru.ptplay.app.library

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.ptplay.app.settings.PlayerSettings
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

data class SavableTrack(
    val catalogId: String,
    val title: String,
    val artist: String,
    val album: String,
    val streamUrl: String,
    val fileName: String,
)

class TrackSaver(private val context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    fun save(settings: PlayerSettings, track: SavableTrack) {
        val folders = localFolderList(settings.localFolders)
        if (folders.isNotEmpty()) {
            saveToFolder(settings, track, Uri.parse(folders.first()))
        } else {
            saveToMediaStore(settings, track)
        }
    }

    private fun saveToFolder(settings: PlayerSettings, track: SavableTrack, tree: Uri) {
        try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val mime = mimeOf(track.fileName)
            val created = DocumentsContract.createDocument(context.contentResolver, parent, mime, track.fileName)
                ?: throw IOException("Не удалось создать файл в локальной папке. Заново укажите папку в настройках.")
            try {
                context.contentResolver.openOutputStream(created)?.use { out ->
                    download(settings, track.streamUrl, out)
                } ?: throw IOException("Не удалось записать файл в локальную папку")
            } catch (err: Exception) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                throw err
            }
        } catch (err: SecurityException) {
            throw IOException("Нет права записи в локальную папку. Заново укажите папку в настройках.", err)
        }
    }

    private fun saveToMediaStore(settings: PlayerSettings, track: SavableTrack) {
        if (Build.VERSION.SDK_INT <= 28 &&
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            throw IOException("Нужно разрешение на запись музыки")
        }
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, track.fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeOf(track.fileName))
            put(MediaStore.Audio.Media.TITLE, track.title)
            put(MediaStore.Audio.Media.ARTIST, track.artist)
            put(MediaStore.Audio.Media.ALBUM, track.album)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/ptplay")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "ptplay")
                if (!dir.exists() && !dir.mkdirs()) throw IOException("Не удалось создать папку Music/ptplay")
                put(MediaStore.Audio.Media.DATA, File(dir, track.fileName).absolutePath)
            }
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore не принял файл")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                download(settings, track.streamUrl, out)
            } ?: throw IOException("Не удалось записать файл")
            if (Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } catch (err: Exception) {
            resolver.delete(uri, null, null)
            throw err
        }
    }

    private fun download(settings: PlayerSettings, url: String, out: OutputStream) {
        val builder = Request.Builder().url(url).get()
        if (settings.streamUser.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(settings.streamUser, settings.streamPassword))
        }
        http.newCall(builder.build()).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw IOException("TorrServer отказал в доступе. Проверьте логин и пароль.")
            }
            if (!response.isSuccessful) throw IOException("TorrServer не отдал файл: ${response.code}")
            val body = response.body ?: throw IOException("Пустой файл TorrServer")
            body.byteStream().use { input -> input.copyTo(out) }
        }
    }
}

fun safeTrackFileName(artist: String, title: String, sourceName: String): String {
    val ext = sourceName.substringAfterLast('.', "bin").lowercase().ifBlank { "bin" }
    val base = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { sourceName }
    val clean = base.replace(Regex("[\\\\/:*?\"<>|]+"), " ").replace(Regex("\\s+"), " ").trim().take(80)
    return "$clean.$ext"
}

private fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "flac" -> "audio/flac"
    "mp3" -> "audio/mpeg"
    "m4a", "aac" -> "audio/mp4"
    "ape" -> "audio/x-ape"
    "wav" -> "audio/wav"
    "ogg" -> "audio/ogg"
    else -> "audio/*"
}
