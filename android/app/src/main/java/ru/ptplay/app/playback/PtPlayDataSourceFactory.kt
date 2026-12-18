package ru.ptplay.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import ru.ptplay.app.nfs.NfsDataSource
import ru.ptplay.app.nfs.NfsSessions
import ru.ptplay.app.smb.RemoteConfig
import ru.ptplay.app.smb.SmbDataSource
import ru.ptplay.app.smb.SmbSessions
import ru.ptplay.app.torrent.isTorrServerUri
import ru.ptplay.app.webdav.WebDavClient
import ru.ptplay.app.webdav.WebDavDataSource
import ru.ptplay.app.webdav.isConfiguredWebDav

class PtPlayDataSourceFactory(
    context: Context,
    sessions: SmbSessions,
    webdav: WebDavClient,
    nfs: NfsSessions,
) : DataSource.Factory {
    private val local = DefaultDataSource.Factory(context)
    private val smb = SmbDataSource.Factory(sessions) { RemoteConfig.settings }
    private val dav = WebDavDataSource.Factory(webdav) { RemoteConfig.settings }
    private val nfsSource = NfsDataSource.Factory(nfs) { RemoteConfig.settings }
    private val torr = TorrServerDataSource.Factory { RemoteConfig.settings }

    override fun createDataSource(): DataSource = object : DataSource {
        private val localSource = local.createDataSource()
        private val smbSource = smb.createDataSource()
        private val davSource = dav.createDataSource()
        private val nfsDataSource = nfsSource.createDataSource()
        private val torrSource = torr.createDataSource()
        private var active: DataSource = localSource

        override fun addTransferListener(transferListener: TransferListener) {
            localSource.addTransferListener(transferListener)
            smbSource.addTransferListener(transferListener)
            davSource.addTransferListener(transferListener)
            nfsDataSource.addTransferListener(transferListener)
            torrSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            active = when {
                dataSpec.uri.scheme.equals("smb", ignoreCase = true) -> smbSource
                dataSpec.uri.scheme.equals("nfs", ignoreCase = true) -> nfsDataSource
                isTorrServerUri(dataSpec.uri, RemoteConfig.settings) -> torrSource
                isConfiguredWebDav(dataSpec.uri, RemoteConfig.settings) -> davSource
                else -> localSource
            }
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active.read(buffer, offset, length)

        override fun getUri(): Uri? = active.uri

        override fun close() {
            active.close()
        }
    }
}
