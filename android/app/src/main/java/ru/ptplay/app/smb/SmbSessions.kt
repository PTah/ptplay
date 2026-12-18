package ru.ptplay.app.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import ru.ptplay.app.settings.PlayerSettings
import java.util.EnumSet

data class SmbEntry(
    val name: String,
    val directory: Boolean,
    val size: Long,
)

data class SmbAccount(
    val user: String,
    val password: String,
    val domain: String,
) {
    companion object {
        fun from(settings: PlayerSettings) = SmbAccount(
            user = settings.smbUser,
            password = settings.smbPassword,
            domain = settings.smbDomain,
        )
    }
}

object RemoteConfig {
    @Volatile
    var settings: PlayerSettings = PlayerSettings()
}

class SmbSessions {
    private val client = SMBClient()
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null
    private var key: String = ""

    @Synchronized
    fun list(target: SmbTarget, account: SmbAccount): List<SmbEntry> {
        val disk = openShare(target, account)
        val path = target.path.replace('/', '\\')
        return disk.list(path)
            .filter { it.fileName != "." && it.fileName != ".." }
            .map {
                SmbEntry(
                    name = it.fileName,
                    directory = it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L,
                    size = it.endOfFile,
                )
            }
            .sortedWith(compareByDescending<SmbEntry> { it.directory }.thenBy { it.name.lowercase() })
    }

    @Synchronized
    fun openFile(target: SmbTarget, account: SmbAccount): File {
        val disk = openShare(target, account)
        val path = target.path.replace('/', '\\')
        return disk.openFile(
            path,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        )
    }

    @Synchronized
    fun close() {
        runCatching { share?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        share = null
        session = null
        connection = null
        key = ""
    }

    private fun openShare(target: SmbTarget, account: SmbAccount): DiskShare {
        val nextKey = "${target.host}|${target.share}|${account.user}|${account.domain}"
        share?.let { if (key == nextKey && it.isConnected) return it }
        close()
        val conn = client.connect(target.host)
        val auth = if (account.user.isBlank()) {
            AuthenticationContext.anonymous()
        } else {
            AuthenticationContext(account.user, account.password.toCharArray(), account.domain)
        }
        val sess = conn.authenticate(auth)
        val disk = sess.connectShare(target.share) as DiskShare
        connection = conn
        session = sess
        share = disk
        key = nextKey
        return disk
    }
}
