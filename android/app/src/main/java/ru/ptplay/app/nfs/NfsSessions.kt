package ru.ptplay.app.nfs

import com.emc.ecs.nfsclient.nfs.io.Nfs3File
import com.emc.ecs.nfsclient.nfs.nfs3.Nfs3
import com.emc.ecs.nfsclient.rpc.CredentialUnix
import ru.ptplay.app.smb.isAudioName
import java.io.IOException

class NfsSessions {
    private var client: Nfs3? = null
    private var key: String = ""

    @Synchronized
    fun list(target: NfsTarget, account: NfsAccount): List<NfsEntry> {
        val dir = openFile(target, account, directory = true)
        return dir.listFiles()
            .mapNotNull { child ->
                val name = child.name
                if (name.isBlank() || name == "." || name == "..") return@mapNotNull null
                val directory = runCatching { child.isDirectory }.getOrDefault(false)
                NfsEntry(
                    name = name,
                    directory = directory,
                    size = if (directory) 0L else runCatching { child.lengthEx() }.getOrDefault(0L),
                )
            }
            .sortedWith(compareByDescending<NfsEntry> { it.directory }.thenBy { it.name.lowercase() })
    }

    fun collectAudio(target: NfsTarget, account: NfsAccount, recursive: Boolean): List<NfsTrack> {
        val out = ArrayList<NfsTrack>()
        fun walk(dir: NfsTarget) {
            val entries = list(dir, account)
            for (entry in entries) {
                if (!entry.directory && isAudioName(entry.name)) {
                    out += NfsTrack(name = entry.name, uri = dir.uriFor(entry.name))
                }
            }
            if (!recursive) return
            for (entry in entries) {
                if (!entry.directory) continue
                if (entry.name.startsWith(".") || entry.name.startsWith("#") || entry.name.startsWith("$")) continue
                walk(dir.child(entry.name))
            }
        }
        walk(target)
        return out
    }

    @Synchronized
    fun openAudio(target: NfsTarget, account: NfsAccount): Nfs3File =
        openFile(target, account, directory = false)

    @Synchronized
    fun readAt(file: Nfs3File, buffer: ByteArray, fileOffset: Long, length: Int): Int {
        val response = file.read(fileOffset, length, buffer, 0)
        val read = response.bytesRead
        return if (read <= 0) -1 else read
    }

    @Synchronized
    fun close() {
        client = null
        key = ""
    }

    private fun openFile(target: NfsTarget, account: NfsAccount, directory: Boolean): Nfs3File {
        val nfs = clientFor(target, account)
        val file = nfs.newFile(target.remotePath())
        val exists = runCatching { file.exists() }.getOrDefault(false)
        if (!exists) throw IOException("NFS: путь не найден ${target.uriFor()}")
        if (directory && !file.isDirectory) throw IOException("NFS: это не папка ${target.uriFor()}")
        if (!directory && !file.isFile) throw IOException("NFS: это не файл ${target.uriFor()}")
        return file
    }

    private fun clientFor(target: NfsTarget, account: NfsAccount): Nfs3 {
        val nextKey = "${target.host}|${target.export}|${account.uid}"
        client?.let { if (key == nextKey) return it }
        close()
        try {
            val credential = CredentialUnix(account.uid, account.gid, emptySet())
            val nfs = Nfs3(target.host, target.export, credential, 3)
            client = nfs
            key = nextKey
            return nfs
        } catch (err: Exception) {
            throw IOException(nfsError(err), err)
        }
    }
}

private fun nfsError(err: Exception): String {
    val text = (err.message ?: err.javaClass.simpleName).lowercase()
    return when {
        "state: 13" in text || "access" in text || "permission" in text ->
            "NFS отказал в доступе. Разрешите клиенту порты выше 1024 (insecure) и проверьте экспорт."
        "timed out" in text || "timeout" in text ->
            "NFS не ответил. Проверьте адрес и что NFSv3 включён."
        else -> err.message ?: "Ошибка NFS"
    }
}
