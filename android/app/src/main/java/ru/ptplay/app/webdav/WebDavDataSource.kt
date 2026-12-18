package ru.ptplay.app.webdav

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import okhttp3.Response
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException
import java.io.InputStream

class WebDavDataSource(
    private val client: WebDavClient,
    private val settingsProvider: () -> PlayerSettings,
) : BaseDataSource(true) {
    private var response: Response? = null
    private var stream: InputStream? = null
    private var uri: Uri? = null
    private var remaining: Long = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val settings = settingsProvider()
        val account = WebDavAccount(
            baseUrl = normalizeWebDav(settings.webdavUrl),
            user = settings.webdavUser,
            password = settings.webdavPassword,
        )
        val openedResponse = client.request(account, dataSpec.uri.toString(), dataSpec.position)
        response = openedResponse
        val body = openedResponse.body ?: throw IOException("Пустой ответ WebDAV")
        stream = body.byteStream()
        val length = body.contentLength()
        remaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            length >= 0 -> length
            else -> C.LENGTH_UNSET.toLong()
        }
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val input = stream ?: throw IOException("WebDAV поток не открыт")
        val toRead = if (remaining == C.LENGTH_UNSET.toLong()) length else minOf(length.toLong(), remaining).toInt()
        val read = input.read(buffer, offset, toRead)
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (remaining != C.LENGTH_UNSET.toLong()) remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        stream = null
        response?.close()
        response = null
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val client: WebDavClient,
        private val settingsProvider: () -> PlayerSettings,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = WebDavDataSource(client, settingsProvider)
    }
}

fun isConfiguredWebDav(uri: Uri, settings: PlayerSettings): Boolean {
    val scheme = uri.scheme ?: return false
    if (scheme != "http" && scheme != "https") return false
    val base = normalizeWebDav(settings.webdavUrl)
    if (base.isBlank()) return false
    val host = Uri.parse(base).host ?: return false
    return uri.host.equals(host, ignoreCase = true)
}
