package ru.ptplay.app.smb

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.smbj.share.File
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException
import java.util.ArrayDeque

class SmbDataSource(
    private val sessions: SmbSessions,
    private val settingsProvider: () -> PlayerSettings,
) : BaseDataSource(true) {
    private var file: File? = null
    private var uri: Uri? = null
    private var position: Long = 0
    private var remaining: Long = 0
    private var opened = false
    private val lock = Object()
    private val chunks = ArrayDeque<ByteArray>()
    private var chunkOffset = 0
    private var buffered = 0
    private var eof = false
    private var failure: IOException? = null
    private var worker: Thread? = null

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
        startPrefetch()
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val copied = synchronized(lock) {
            while (chunks.isEmpty() && !eof && failure == null && opened) {
                try {
                    lock.wait(250)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Чтение SMB прервано")
                }
            }
            failure?.let { throw it }
            val chunk = chunks.firstOrNull() ?: return@synchronized -1
            val available = chunk.size - chunkOffset
            val toCopy = minOf(length, available, remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            if (toCopy <= 0) return@synchronized -1
            System.arraycopy(chunk, chunkOffset, buffer, offset, toCopy)
            chunkOffset += toCopy
            buffered -= toCopy
            if (chunkOffset >= chunk.size) {
                chunks.removeFirst()
                chunkOffset = 0
            }
            lock.notifyAll()
            toCopy
        }
        if (copied <= 0) return C.RESULT_END_OF_INPUT
        position += copied
        remaining -= copied
        bytesTransferred(copied)
        return copied
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val wasOpen = opened
        val running = worker
        synchronized(lock) {
            opened = false
            lock.notifyAll()
        }
        running?.interrupt()
        runCatching { running?.join(1500) }
        worker = null
        runCatching { file?.close() }
        file = null
        uri = null
        synchronized(lock) {
            chunks.clear()
            chunkOffset = 0
            buffered = 0
        }
        if (wasOpen) transferEnded()
    }

    private fun startPrefetch() {
        eof = false
        failure = null
        buffered = 0
        chunkOffset = 0
        chunks.clear()
        val handle = file ?: return
        var filePos = position
        var left = remaining
        worker = Thread({
            val scratch = ByteArray(256 * 1024)
            try {
                while (!Thread.currentThread().isInterrupted && left > 0) {
                    synchronized(lock) {
                        while (opened && buffered >= MAX_BUFFER) {
                            try {
                                lock.wait(250)
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                                return@Thread
                            }
                        }
                        if (!opened) return@Thread
                    }
                    val want = minOf(scratch.size.toLong(), left).toInt()
                    val read = sessions.readAt(handle, scratch, filePos, want)
                    if (read <= 0) break
                    val copy = scratch.copyOf(read)
                    synchronized(lock) {
                        if (!opened) return@Thread
                        chunks.addLast(copy)
                        buffered += read
                        lock.notifyAll()
                    }
                    filePos += read
                    left -= read
                }
            } catch (err: Exception) {
                synchronized(lock) {
                    if (opened) {
                        failure = err as? IOException ?: IOException(err.message ?: "Ошибка чтения SMB")
                    }
                    lock.notifyAll()
                }
            } finally {
                synchronized(lock) {
                    eof = true
                    lock.notifyAll()
                }
            }
        }, "ptplay-smb-buffer").also {
            it.isDaemon = true
            it.start()
        }
    }

    class Factory(
        private val sessions: SmbSessions,
        private val settingsProvider: () -> PlayerSettings,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource(sessions, settingsProvider)
    }

    private companion object {
        const val MAX_BUFFER = 3 * 1024 * 1024
    }
}
