package ru.ptplay.app.smb

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.smbj.share.File
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException

class SmbDataSource(
    private val sessions: SmbSessions,
    private val settingsProvider: () -> PlayerSettings,
) : BaseDataSource(true) {
    private var file: File? = null
    private var uri: Uri? = null
    private var position: Long = 0
    private var remaining: Long = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val target = parseSmb(dataSpec.uri.toString())
            ?: throw IOException("Некорректный SMB URI: ${dataSpec.uri}")
        val handle = sessions.openFile(target, SmbAccount.from(settingsProvider()))
        file = handle
        val size = handle.fileInformation.standardInformation.endOfFile
        position = dataSpec.position
        remaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            (size - position).coerceAtLeast(0)
        } else {
            dataSpec.length
        }
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val handle = file ?: throw IOException("SMB файл не открыт")
        val toRead = minOf(length.toLong(), remaining).toInt()
        val read = handle.read(buffer, position, offset, toRead)
        if (read <= 0) return C.RESULT_END_OF_INPUT
        position += read
        remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        runCatching { file?.close() }
        file = null
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val sessions: SmbSessions,
        private val settingsProvider: () -> PlayerSettings,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource(sessions, settingsProvider)
    }
}
