package ru.ptplay.app.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("ptplay")

data class PlayerSettings(
    val indexerUrl: String = "",
    val indexerKey: String = "",
    val streamUrl: String = "",
    val streamUser: String = "",
    val streamPassword: String = "",
    val allowRemoteResolve: Boolean = false,
    val preferLossless: Boolean = true,
    val wantFlac: Boolean = true,
    val wantMp3: Boolean = true,
    val wantApe: Boolean = true,
    val wantM4a: Boolean = true,
    val smbUrl: String = "",
    val smbUser: String = "",
    val smbPassword: String = "",
    val smbDomain: String = "",
    val webdavUrl: String = "",
    val webdavUser: String = "",
    val webdavPassword: String = "",
    val nfsUrl: String = "",
    val nfsUser: String = "",
    val nfsPassword: String = "",
    val yandexToken: String = "",
    val eqEnabled: Boolean = false,
    val eqBands: Int = 10,
    val eqGains: String = "",
    val eqPreampDb: Float = 0f,
    val updateUrl: String = "",
    val playOrder: String = "order",
    val playScope: String = "tree",
    val playRepeat: String = "all",
    val localFolders: String = "",
)

class SettingsStore(private val context: Context) {
    val flow: Flow<PlayerSettings> = context.dataStore.data.map { prefs ->
        PlayerSettings(
            indexerUrl = prefs[INDEXER_URL].orEmpty(),
            indexerKey = prefs[INDEXER_KEY].orEmpty(),
            streamUrl = prefs[STREAM_URL].orEmpty(),
            streamUser = prefs[STREAM_USER].orEmpty(),
            streamPassword = prefs[STREAM_PASSWORD].orEmpty(),
            allowRemoteResolve = prefs[ALLOW_REMOTE] ?: false,
            preferLossless = prefs[PREFER_LOSSLESS] ?: true,
            wantFlac = prefs[WANT_FLAC] ?: true,
            wantMp3 = prefs[WANT_MP3] ?: true,
            wantApe = prefs[WANT_APE] ?: true,
            wantM4a = prefs[WANT_M4A] ?: true,
            smbUrl = prefs[SMB_URL].orEmpty(),
            smbUser = prefs[SMB_USER].orEmpty(),
            smbPassword = prefs[SMB_PASSWORD].orEmpty(),
            smbDomain = prefs[SMB_DOMAIN].orEmpty(),
            webdavUrl = prefs[WEBDAV_URL].orEmpty(),
            webdavUser = prefs[WEBDAV_USER].orEmpty(),
            webdavPassword = prefs[WEBDAV_PASSWORD].orEmpty(),
            nfsUrl = prefs[NFS_URL].orEmpty(),
            nfsUser = prefs[NFS_USER].orEmpty(),
            nfsPassword = prefs[NFS_PASSWORD].orEmpty(),
            yandexToken = prefs[YANDEX_TOKEN].orEmpty(),
            eqEnabled = prefs[EQ_ENABLED] ?: false,
            eqBands = prefs[EQ_BANDS] ?: 10,
            eqGains = prefs[EQ_GAINS].orEmpty(),
            eqPreampDb = prefs[EQ_PREAMP] ?: 0f,
            updateUrl = prefs[UPDATE_URL].orEmpty(),
            playOrder = prefs[PLAY_ORDER] ?: migratedOrder(prefs[PLAY_MODE]),
            playScope = prefs[PLAY_SCOPE] ?: migratedScope(prefs[PLAY_MODE]),
            playRepeat = prefs[PLAY_REPEAT] ?: migratedRepeat(prefs[PLAY_MODE]),
            localFolders = prefs[LOCAL_FOLDERS].orEmpty(),
        )
    }

    suspend fun update(transform: (PlayerSettings) -> PlayerSettings) {
        context.dataStore.edit { prefs ->
            val current = PlayerSettings(
                indexerUrl = prefs[INDEXER_URL].orEmpty(),
                indexerKey = prefs[INDEXER_KEY].orEmpty(),
                streamUrl = prefs[STREAM_URL].orEmpty(),
                streamUser = prefs[STREAM_USER].orEmpty(),
                streamPassword = prefs[STREAM_PASSWORD].orEmpty(),
                allowRemoteResolve = prefs[ALLOW_REMOTE] ?: false,
                preferLossless = prefs[PREFER_LOSSLESS] ?: true,
                wantFlac = prefs[WANT_FLAC] ?: true,
                wantMp3 = prefs[WANT_MP3] ?: true,
                wantApe = prefs[WANT_APE] ?: true,
                wantM4a = prefs[WANT_M4A] ?: true,
                smbUrl = prefs[SMB_URL].orEmpty(),
                smbUser = prefs[SMB_USER].orEmpty(),
                smbPassword = prefs[SMB_PASSWORD].orEmpty(),
                smbDomain = prefs[SMB_DOMAIN].orEmpty(),
                webdavUrl = prefs[WEBDAV_URL].orEmpty(),
                webdavUser = prefs[WEBDAV_USER].orEmpty(),
                webdavPassword = prefs[WEBDAV_PASSWORD].orEmpty(),
                nfsUrl = prefs[NFS_URL].orEmpty(),
                nfsUser = prefs[NFS_USER].orEmpty(),
                nfsPassword = prefs[NFS_PASSWORD].orEmpty(),
                yandexToken = prefs[YANDEX_TOKEN].orEmpty(),
                eqEnabled = prefs[EQ_ENABLED] ?: false,
                eqBands = prefs[EQ_BANDS] ?: 10,
                eqGains = prefs[EQ_GAINS].orEmpty(),
                eqPreampDb = prefs[EQ_PREAMP] ?: 0f,
                updateUrl = prefs[UPDATE_URL].orEmpty(),
                playOrder = prefs[PLAY_ORDER] ?: migratedOrder(prefs[PLAY_MODE]),
                playScope = prefs[PLAY_SCOPE] ?: migratedScope(prefs[PLAY_MODE]),
                playRepeat = prefs[PLAY_REPEAT] ?: migratedRepeat(prefs[PLAY_MODE]),
                localFolders = prefs[LOCAL_FOLDERS].orEmpty(),
            )
            val next = transform(current)
            prefs[INDEXER_URL] = next.indexerUrl
            prefs[INDEXER_KEY] = next.indexerKey
            prefs[STREAM_URL] = next.streamUrl
            prefs[STREAM_USER] = next.streamUser
            prefs[STREAM_PASSWORD] = next.streamPassword
            prefs[ALLOW_REMOTE] = next.allowRemoteResolve
            prefs[PREFER_LOSSLESS] = next.wantFlac || next.wantApe
            prefs[WANT_FLAC] = next.wantFlac
            prefs[WANT_MP3] = next.wantMp3
            prefs[WANT_APE] = next.wantApe
            prefs[WANT_M4A] = next.wantM4a
            prefs[SMB_URL] = next.smbUrl
            prefs[SMB_USER] = next.smbUser
            prefs[SMB_PASSWORD] = next.smbPassword
            prefs[SMB_DOMAIN] = next.smbDomain
            prefs[WEBDAV_URL] = next.webdavUrl
            prefs[WEBDAV_USER] = next.webdavUser
            prefs[WEBDAV_PASSWORD] = next.webdavPassword
            prefs[NFS_URL] = next.nfsUrl
            prefs[NFS_USER] = next.nfsUser
            prefs[NFS_PASSWORD] = next.nfsPassword
            prefs[YANDEX_TOKEN] = next.yandexToken
            prefs[EQ_ENABLED] = next.eqEnabled
            prefs[EQ_BANDS] = next.eqBands
            prefs[EQ_GAINS] = next.eqGains
            prefs[EQ_PREAMP] = next.eqPreampDb
            prefs[UPDATE_URL] = next.updateUrl
            prefs[PLAY_ORDER] = next.playOrder
            prefs[PLAY_SCOPE] = next.playScope
            prefs[PLAY_REPEAT] = next.playRepeat
            prefs[LOCAL_FOLDERS] = next.localFolders
        }
    }

    private fun migratedOrder(old: String?): String = if (old == "random") "random" else "order"

    private fun migratedScope(old: String?): String = if (old == "loop_folder") "folder" else "tree"

    private fun migratedRepeat(old: String?): String = when (old) {
        "loop_one" -> "one"
        "loop_folder" -> "folder"
        else -> "all"
    }

    private companion object {
        val INDEXER_URL = stringPreferencesKey("indexer_url")
        val INDEXER_KEY = stringPreferencesKey("indexer_key")
        val STREAM_URL = stringPreferencesKey("stream_url")
        val STREAM_USER = stringPreferencesKey("stream_user")
        val STREAM_PASSWORD = stringPreferencesKey("stream_password")
        val ALLOW_REMOTE = booleanPreferencesKey("allow_remote")
        val PREFER_LOSSLESS = booleanPreferencesKey("prefer_lossless")
        val WANT_FLAC = booleanPreferencesKey("want_flac")
        val WANT_MP3 = booleanPreferencesKey("want_mp3")
        val WANT_APE = booleanPreferencesKey("want_ape")
        val WANT_M4A = booleanPreferencesKey("want_m4a")
        val SMB_URL = stringPreferencesKey("smb_url")
        val SMB_USER = stringPreferencesKey("smb_user")
        val SMB_PASSWORD = stringPreferencesKey("smb_password")
        val SMB_DOMAIN = stringPreferencesKey("smb_domain")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USER = stringPreferencesKey("webdav_user")
        val WEBDAV_PASSWORD = stringPreferencesKey("webdav_password")
        val NFS_URL = stringPreferencesKey("nfs_url")
        val NFS_USER = stringPreferencesKey("nfs_user")
        val NFS_PASSWORD = stringPreferencesKey("nfs_password")
        val YANDEX_TOKEN = stringPreferencesKey("yandex_token")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_BANDS = intPreferencesKey("eq_bands")
        val EQ_GAINS = stringPreferencesKey("eq_gains")
        val EQ_PREAMP = floatPreferencesKey("eq_preamp")
        val UPDATE_URL = stringPreferencesKey("update_url")
        val PLAY_MODE = stringPreferencesKey("play_mode")
        val PLAY_ORDER = stringPreferencesKey("play_order")
        val PLAY_SCOPE = stringPreferencesKey("play_scope")
        val PLAY_REPEAT = stringPreferencesKey("play_repeat")
        val LOCAL_FOLDERS = stringPreferencesKey("local_folders")
    }
}
