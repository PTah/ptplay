package ru.ptplay.app.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class TorrServerDataSource(
    private val settingsProvider: () -> PlayerSettings,
) : BaseDataSource(true) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private var response: Response? = null
    private var stream: InputStream? = null
    private var uri: Uri? = null
    private var remaining: Long = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val settings = settingsProvider()
        val builder = Request.Builder().url(dataSpec.uri.toString()).get()
        if (settings.streamUser.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(settings.streamUser, settings.streamPassword))
        }
        if (dataSpec.position > 0) {
            builder.header("Range", "bytes=${dataSpec.position}-")
        }
        val openedResponse = http.newCall(builder.build()).execute()
        if (openedResponse.code == 401 || openedResponse.code == 403) {
            openedResponse.close()
            throw IOException("TorrServer отказал в доступе. Проверьте логин и пароль.")
        }
        if (!openedResponse.isSuccessful) {
            val code = openedResponse.code
            openedResponse.close()
            throw IOException("TorrServer не отдал поток: $code")
        }
        response = openedResponse
        val body = openedResponse.body ?: throw IOException("Пустой поток TorrServer")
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
        val input = stream ?: throw IOException("Поток TorrServer не открыт")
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
        private val settingsProvider: () -> PlayerSettings,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = TorrServerDataSource(settingsProvider)
    }
}
