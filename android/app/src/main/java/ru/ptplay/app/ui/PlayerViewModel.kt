package ru.ptplay.app.ui

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.ptplay.app.catalog.CatalogTrack
import ru.ptplay.app.catalog.YandexCatalog
import ru.ptplay.app.catalog.matchLocal
import ru.ptplay.app.eq.EqLayout
import ru.ptplay.app.eq.EqualizerHub
import ru.ptplay.app.eq.formatGains
import ru.ptplay.app.eq.parseGains
import ru.ptplay.app.eq.presetGains
import ru.ptplay.app.eq.remapGains
import ru.ptplay.app.library.LocalFolderLibrary
import ru.ptplay.app.library.MediaStoreLibrary
import ru.ptplay.app.library.SavableTrack
import ru.ptplay.app.library.Track
import ru.ptplay.app.library.TrackSaver
import ru.ptplay.app.library.safeTrackFileName
import ru.ptplay.app.library.localFolderList
import ru.ptplay.app.playback.PlayOrder
import ru.ptplay.app.playback.PlayRepeat
import ru.ptplay.app.playback.PlayScope
import ru.ptplay.app.playback.PlaybackService
import ru.ptplay.app.playback.applyPlayMode
import ru.ptplay.app.settings.PlayerSettings
import ru.ptplay.app.settings.SettingsStore
import ru.ptplay.app.smb.RemoteConfig
import ru.ptplay.app.smb.SmbAccount
import ru.ptplay.app.smb.SmbEntry
import ru.ptplay.app.smb.SmbSessions
import ru.ptplay.app.smb.SmbTarget
import ru.ptplay.app.smb.isAudioName
import ru.ptplay.app.smb.parseSmb
import ru.ptplay.app.nfs.NfsAccount
import ru.ptplay.app.nfs.NfsEntry
import ru.ptplay.app.nfs.NfsSessions
import ru.ptplay.app.nfs.NfsTarget
import ru.ptplay.app.nfs.NfsTrack
import ru.ptplay.app.nfs.parseNfs
import ru.ptplay.app.torrent.RemoteResolver
import ru.ptplay.app.update.UpdateClient
import ru.ptplay.app.update.UpdateDownloadHub
import ru.ptplay.app.update.UpdateDownloadService
import ru.ptplay.app.update.UpdateInfo
import ru.ptplay.app.update.versionNewer
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import ru.ptplay.app.AppLog
import ru.ptplay.app.BuildConfig
import ru.ptplay.app.webdav.WebDavAccount
import ru.ptplay.app.webdav.WebDavClient
import ru.ptplay.app.webdav.WebDavEntry
import ru.ptplay.app.webdav.isWebDavAudio
import ru.ptplay.app.webdav.normalizeWebDav

enum class HomeMode(val title: String, val subtitle: String) {
    Local("Локальная библиотека", "файлы на устройстве"),
    Network("Сетевые библиотеки", "WebDAV · SMB · NFS"),
    Discover("Онлайн сервисы", "топы · рекомендации · поток"),
    Settings("Настройки", "библиотеки и серверы"),
}

data class NowPlaying(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val location: String = "",
    val artwork: ByteArray? = null,
    val mediaId: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val sourceLabel: String = "",
)

data class PlayerUiState(
    val mode: HomeMode = HomeMode.Local,
    val tracks: List<Track> = emptyList(),
    val libraryReady: Boolean = false,
    val permissionNeeded: Boolean = true,
    val now: NowPlaying = NowPlaying(),
    val settings: PlayerSettings = PlayerSettings(),
    val smbBrowsing: Boolean = false,
    val smbPath: String = "",
    val smbEntries: List<SmbEntry> = emptyList(),
    val smbLoading: Boolean = false,
    val smbError: String = "",
    val webdavBrowsing: Boolean = false,
    val webdavPath: String = "",
    val webdavEntries: List<WebDavEntry> = emptyList(),
    val webdavLoading: Boolean = false,
    val webdavError: String = "",
    val nfsBrowsing: Boolean = false,
    val nfsPath: String = "",
    val nfsEntries: List<NfsEntry> = emptyList(),
    val nfsLoading: Boolean = false,
    val nfsError: String = "",
    val catalog: List<CatalogTrack> = emptyList(),
    val catalogLoading: Boolean = false,
    val catalogError: String = "",
    val playError: String = "",
    val resolveBusy: Boolean = false,
    val resolveId: String = "",
    val canSave: Boolean = false,
    val saveBusy: Boolean = false,
    val saveMessage: String = "",
    val saveCatalogId: String = "",
    val folderPlayBusy: Boolean = false,
    val eqOpen: Boolean = false,
    val playPanelOpen: Boolean = false,
    val nowOpen: Boolean = false,
    val pendingUpdate: UpdateInfo? = null,
    val updateBusy: Boolean = false,
    val updateMessage: String = "",
    val updateProgress: Float = -1f,
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val library = MediaStoreLibrary(app)
    private val folderLibrary = LocalFolderLibrary(app)
    private val trackSaver = TrackSaver(app)
    private var loadedFolders: String? = null
    private val settingsStore = SettingsStore(app)
    private val smbSessions = SmbSessions()
    private val nfsSessions = NfsSessions()
    private val webdav = WebDavClient()
    private val yandex = YandexCatalog()
    private val remote = RemoteResolver()
    private val updates = UpdateClient()
    private var checkedFeed: String = ""
    private var updateChecking = false
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var smbTarget: SmbTarget? = null
    private var nfsTarget: NfsTarget? = null
    private var webdavFolder: String = ""
    private var launchedApk: String = ""
    private var loadedToken: String = ""
    private var folderItems: List<MediaItem> = emptyList()
    private var treeItems: List<MediaItem> = emptyList()
    private var allItems: List<MediaItem> = emptyList()
    private var shareQueueReady = false
    private var artLoading: String = ""
    private var pendingLocal: Track? = null
    private var catalogMode = false
    private var catalogIndex = -1
    private var resolveJob = 0
    private var savable: SavableTrack? = null
    private val savedCatalogIds = HashSet<String>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishNow(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            val item = controller?.currentMediaItem
            val message = error.message ?: "Не удалось открыть файл"
            AppLog.e("play error id=${item?.mediaId} uri=${item?.localConfiguration?.uri} $message", error)
            _state.update { it.copy(playError = message) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && catalogMode) {
                playCatalogIndex(catalogIndex + 1)
            }
        }
    }

    init {
        viewModelScope.launch {
            settingsStore.flow.collect { settings ->
                RemoteConfig.settings = settings
                applyEq(settings)
                _state.update { it.copy(settings = settings) }
                if (settings.yandexToken.isNotBlank() && settings.yandexToken != loadedToken) {
                    loadCatalog()
                }
                applyPlayMode(settings)
                if (loadedFolders != settings.localFolders) {
                    loadedFolders = settings.localFolders
                    refreshLibrary()
                }
                if (checkedFeed.isBlank()) {
                    checkedFeed = "github"
                    checkUpdate(manual = false)
                }
            }
        }
        connect()
        viewModelScope.launch {
            UpdateDownloadHub.state.collect { download ->
                if (download.busy || download.error.isNotBlank() || download.done) {
                    _state.update {
                        it.copy(
                            updateBusy = download.busy,
                            updateProgress = download.progress,
                            updateMessage = download.message.ifBlank { it.updateMessage },
                        )
                    }
                }
                if (download.done && download.apkPath.isNotBlank() && download.apkPath != launchedApk) {
                    launchedApk = download.apkPath
                    launchInstaller(download.apkPath)
                    UpdateDownloadHub.consumeDone()
                    val mandatory = _state.value.pendingUpdate?.mandatory == true
                    if (!mandatory) {
                        _state.update { it.copy(pendingUpdate = null, updateBusy = false, updateProgress = -1f, updateMessage = "") }
                    } else {
                        _state.update { it.copy(updateBusy = false, updateProgress = -1f) }
                    }
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(400)
                controller?.let(::publishNow)
            }
        }
    }

    fun setMode(mode: HomeMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun onPermission(granted: Boolean) {
        _state.update { it.copy(permissionNeeded = !granted) }
        if (granted || localFolderList(_state.value.settings.localFolders).isNotEmpty()) refreshLibrary()
    }

    fun addLocalFolder(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val folders = localFolderList(_state.value.settings.localFolders)
        if (uri.toString() in folders) return
        saveSettings(_state.value.settings.copy(localFolders = (folders + uri.toString()).joinToString("\n")))
    }

    fun removeLocalFolder(uri: String) {
        val folders = localFolderList(_state.value.settings.localFolders).filterNot { it == uri }
        saveSettings(_state.value.settings.copy(localFolders = folders.joinToString("\n")))
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val folders = localFolderList(_state.value.settings.localFolders)
            val tracks = withContext(Dispatchers.IO) {
                if (folders.isNotEmpty()) folderLibrary.loadTracks(folders) else library.loadTracks()
            }
            _state.update { current ->
                current.copy(
                    tracks = tracks,
                    libraryReady = true,
                    permissionNeeded = folders.isEmpty() && current.permissionNeeded,
                    catalog = current.catalog.map { item ->
                        item.copy(localTrackId = matchLocal(item.title, item.artist, tracks))
                    },
                )
            }
        }
    }

    fun playLocal(track: Track) {
        val player = controller
        if (player == null) {
            pendingLocal = track
            AppLog.i("play local queued, player is not ready: ${track.title}")
            _state.update { it.copy(playError = "Плеер ещё запускается, повторю само") }
            return
        }
        AppLog.i("play local title=${track.title} artist=${track.artist} uri=${track.uri}")
        _state.update { it.copy(playError = "") }
        val tracks = _state.value.tracks
        val folder = parentPath(track.location)
        folderItems = tracks.filter { parentPath(it.location) == folder }.map { it.toMediaItem("local") }
        treeItems = tracks.filter { inTree(it.location, folder) }.map { it.toMediaItem("local") }
        allItems = tracks.map { it.toMediaItem("local") }
        shareQueueReady = true
        catalogMode = false
        catalogIndex = -1
        savable = null
        _state.update { it.copy(canSave = false, saveMessage = "", saveCatalogId = "") }
        val queue = activeQueue()
        val index = queue.indexOfFirst { it.mediaId == "local:${track.id}" }.coerceAtLeast(0)
        startQueue(player, queue.ifEmpty { folderItems }, index)
    }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun skipNext() {
        if (catalogMode) {
            playCatalogIndex(catalogIndex + 1)
            return
        }
        controller?.seekToNextMediaItem()
    }

    fun skipPrev() {
        if (catalogMode) {
            playCatalogIndex(catalogIndex - 1)
            return
        }
        controller?.seekToPreviousMediaItem()
    }

    fun seek(fraction: Float) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it > 0 } ?: return
        player.seekTo((duration * fraction).toLong())
    }

    fun loadCatalog() {
        val token = _state.value.settings.yandexToken.trim()
        if (token.isBlank()) {
            loadedToken = ""
            _state.update { it.copy(catalog = emptyList(), catalogLoading = false, catalogError = "Укажите токен Яндекс Музыки в Настройках") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(catalogLoading = true, catalogError = "") }
            val result = withContext(Dispatchers.IO) { runCatching { yandex.chart(token) } }
            loadedToken = token
            _state.update { current ->
                result.fold(
                    onSuccess = { items ->
                        current.copy(
                            catalogLoading = false,
                            catalogError = "",
                            catalog = items.map { item ->
                                item.copy(localTrackId = matchLocal(item.title, item.artist, current.tracks))
                            },
                        )
                    },
                    onFailure = { err ->
                        current.copy(catalogLoading = false, catalog = emptyList(), catalogError = err.message ?: "Каталог недоступен")
                    },
                )
            }
        }
    }

    fun playSmbFolder(name: String? = null) {
        val current = smbTarget ?: return
        val folder = if (name.isNullOrBlank()) current else current.child(name)
        val account = SmbAccount.from(_state.value.settings)
        playRemoteFolder(
            label = folder.uriFor(),
            load = { smbSessions.collectAudio(folder, account, recursive = true).map { it.toMediaItem(folder.host) } },
        )
    }

    fun playWebDavFolder(url: String? = null) {
        val folder = url?.ifBlank { null } ?: webdavFolder
        if (folder.isBlank()) return
        val settings = _state.value.settings
        val account = WebDavAccount(normalizeWebDav(settings.webdavUrl), settings.webdavUser, settings.webdavPassword)
        playRemoteFolder(
            label = folder,
            load = { webdav.collectAudio(account, folder, recursive = true).map { it.toMediaItem() } },
        )
    }

    private fun playRemoteFolder(label: String, load: () -> List<MediaItem>) {
        viewModelScope.launch {
            _state.update { it.copy(folderPlayBusy = true, playError = "") }
            AppLog.i("play folder $label")
            val items = withContext(Dispatchers.IO) { runCatching(load) }
            val player = controller
            items.fold(
                onSuccess = { queue ->
                    if (queue.isEmpty()) {
                        AppLog.i("play folder empty $label")
                        _state.update { it.copy(folderPlayBusy = false, playError = "В этой папке нет аудиофайлов") }
                        return@launch
                    }
                    if (player == null) {
                        AppLog.e("play folder skipped, player is not ready")
                        _state.update { it.copy(folderPlayBusy = false, playError = "Плеер ещё запускается") }
                        return@launch
                    }
                    catalogMode = false
                    savable = null
                    _state.update { it.copy(canSave = false, saveMessage = "", saveCatalogId = "") }
                    folderItems = queue
                    treeItems = queue
                    allItems = queue
                    shareQueueReady = true
                    startQueue(player, queue, 0)
                    _state.update { it.copy(folderPlayBusy = false) }
                },
                onFailure = { err ->
                    AppLog.e("play folder failed $label", err)
                    _state.update { it.copy(folderPlayBusy = false, playError = err.message ?: "Не удалось открыть папку") }
                },
            )
        }
    }

    fun playCatalog(item: CatalogTrack) {
        val index = _state.value.catalog.indexOfFirst { it.id == item.id }
        playCatalogIndex(if (index >= 0) index else 0, item)
    }

    private fun playCatalogIndex(index: Int, fallback: CatalogTrack? = null) {
        val catalog = _state.value.catalog
        val item = catalog.getOrNull(index) ?: fallback ?: return
        val player = controller
        if (player == null) {
            _state.update { it.copy(playError = "Плеер ещё запускается") }
            return
        }
        val localId = item.localTrackId
        if (localId != null) {
            val track = _state.value.tracks.firstOrNull { it.id == localId }
            if (track != null) {
                catalogMode = true
                catalogIndex = catalog.indexOfFirst { it.id == item.id }.coerceAtLeast(index)
                shareQueueReady = true
                savable = null
                folderItems = listOf(track.toMediaItem("local"))
                treeItems = folderItems
                allItems = folderItems
                _state.update { it.copy(playError = "", resolveBusy = false, resolveId = "", canSave = false, saveMessage = "", saveCatalogId = "") }
                startQueue(player, folderItems, 0)
                return
            }
        }
        val settings = _state.value.settings
        if (!settings.allowRemoteResolve || settings.indexerUrl.isBlank() || settings.streamUrl.isBlank()) {
            _state.update { it.copy(playError = "Нет файла. Включите поиск вне библиотеки и задайте Jackett с TorrServer.") }
            return
        }
        val job = ++resolveJob
        catalogMode = true
        catalogIndex = catalog.indexOfFirst { it.id == item.id }.coerceAtLeast(index)
        savable = null
        _state.update { it.copy(resolveBusy = true, resolveId = item.id, playError = "", canSave = false, saveMessage = "", saveCatalogId = "") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { remote.resolve(settings, item) } }
            if (job != resolveJob) return@launch
            result.onSuccess { stream ->
                val media = MediaItem.Builder()
                    .setMediaId("torrent:${stream.hash}:${stream.file.id}")
                    .setUri(stream.url)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.artist)
                            .setAlbumTitle(item.album)
                            .build(),
                    )
                    .build()
                shareQueueReady = true
                savable = SavableTrack(
                    catalogId = item.id,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    streamUrl = stream.url,
                    fileName = safeTrackFileName(item.artist, item.title, stream.file.path),
                )
                folderItems = listOf(media)
                treeItems = folderItems
                allItems = folderItems
                _state.update {
                    it.copy(
                        resolveBusy = false,
                        resolveId = "",
                        playError = "",
                        canSave = item.id !in savedCatalogIds,
                        saveMessage = "",
                        saveCatalogId = item.id,
                    )
                }
                startQueue(player, folderItems, 0)
            }.onFailure { err ->
                AppLog.e("catalog resolve failed ${item.title}", err)
                _state.update {
                    it.copy(
                        resolveBusy = false,
                        resolveId = "",
                        playError = err.message ?: "Не удалось найти поток",
                    )
                }
            }
        }
    }

    fun saveCurrentTrack() {
        val track = savable ?: return
        if (_state.value.saveBusy) return
        if (track.catalogId in savedCatalogIds) {
            _state.update { it.copy(canSave = false, saveMessage = "Уже в библиотеке", saveCatalogId = track.catalogId) }
            return
        }
        _state.update { it.copy(saveBusy = true, saveMessage = "Сохраняю…", playError = "") }
        viewModelScope.launch {
            val settings = _state.value.settings
            val result = withContext(Dispatchers.IO) { runCatching { trackSaver.save(settings, track) } }
            result.onSuccess {
                savedCatalogIds += track.catalogId
                refreshLibrary()
                _state.update { it.copy(saveBusy = false, canSave = false, saveMessage = "Сохранено в библиотеку") }
            }.onFailure { err ->
                AppLog.e("save track failed ${track.title}", err)
                _state.update {
                    it.copy(saveBusy = false, saveMessage = "", playError = err.message ?: "Не удалось сохранить")
                }
            }
        }
    }

    fun openWebDav() {
        val base = normalizeWebDav(_state.value.settings.webdavUrl)
        if (base.isBlank()) {
            _state.update { it.copy(webdavBrowsing = true, webdavError = "Укажите адрес WebDAV в Настройках", webdavEntries = emptyList()) }
            return
        }
        loadWebDav(base)
    }

    fun closeWebDav() {
        webdavFolder = ""
        _state.update { it.copy(webdavBrowsing = false, webdavEntries = emptyList(), webdavError = "", webdavPath = "") }
    }

    fun enterWebDav(entry: WebDavEntry) {
        if (entry.directory) {
            loadWebDav(entry.url)
        } else if (isWebDavAudio(entry)) {
            playWebDav(entry)
        }
    }

    fun webdavUp() {
        val base = normalizeWebDav(_state.value.settings.webdavUrl)
        val current = webdavFolder.trimEnd('/')
        if (current.isBlank() || current == base) {
            closeWebDav()
            return
        }
        val parent = current.substringBeforeLast('/')
        loadWebDav(if (parent.length < base.length) base else parent)
    }

    private fun loadWebDav(folder: String) {
        webdavFolder = folder
        viewModelScope.launch {
            _state.update {
                it.copy(webdavBrowsing = true, webdavLoading = true, webdavError = "", webdavPath = folder)
            }
            val settings = _state.value.settings
            val account = WebDavAccount(normalizeWebDav(settings.webdavUrl), settings.webdavUser, settings.webdavPassword)
            val result = withContext(Dispatchers.IO) { runCatching { webdav.list(account, folder) } }
            _state.update {
                result.fold(
                    onSuccess = { entries -> it.copy(webdavLoading = false, webdavEntries = entries, webdavError = "") },
                    onFailure = { err -> it.copy(webdavLoading = false, webdavEntries = emptyList(), webdavError = err.message ?: "Ошибка WebDAV") },
                )
            }
        }
    }

    private fun playWebDav(entry: WebDavEntry) {
        catalogMode = false
        savable = null
        _state.update { it.copy(canSave = false, saveMessage = "", saveCatalogId = "") }
        val folder = webdavFolder
        val settings = _state.value.settings
        val account = WebDavAccount(normalizeWebDav(settings.webdavUrl), settings.webdavUser, settings.webdavPassword)
        viewModelScope.launch {
            val direct = withContext(Dispatchers.IO) {
                runCatching { webdav.collectAudio(account, folder, recursive = false) }
                    .getOrDefault(_state.value.webdavEntries.filter(::isWebDavAudio))
            }
            val nested = withContext(Dispatchers.IO) {
                runCatching { webdav.collectAudio(account, folder, recursive = true) }.getOrDefault(direct)
            }
            val player = controller ?: return@launch
            folderItems = direct.map { it.toMediaItem() }
            treeItems = nested.map { it.toMediaItem() }
            allItems = treeItems
            shareQueueReady = false
            val queue = activeQueue()
            val index = queue.indexOfFirst { it.mediaId == entry.url }.coerceAtLeast(0)
            startQueue(player, queue.ifEmpty { folderItems }, index)
            ensureShareQueue()
        }
    }

    fun saveSettings(next: PlayerSettings) {
        RemoteConfig.settings = next
        applyEq(next)
        _state.update { it.copy(settings = next) }
        viewModelScope.launch { settingsStore.update { next } }
    }

    fun checkUpdate(manual: Boolean) {
        if (!manual && _state.value.pendingUpdate != null) return
        if (updateChecking) return
        updateChecking = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { updates.latestGithub() } }
            updateChecking = false
            result.fold(
                onSuccess = { info ->
                    if (versionNewer(info.version, BuildConfig.VERSION_NAME)) {
                        _state.update { it.copy(pendingUpdate = info, updateMessage = "", updateProgress = -1f) }
                    } else if (manual) {
                        _state.update { it.copy(updateMessage = "Установлена актуальная версия ${BuildConfig.VERSION_NAME}") }
                    }
                },
                onFailure = { err ->
                    if (manual) _state.update { it.copy(updateMessage = err.message ?: "Проверка обновления не удалась") }
                },
            )
        }
    }

    fun dismissUpdate() {
        if (_state.value.pendingUpdate?.mandatory == true) return
        _state.update { it.copy(pendingUpdate = null) }
    }

    fun installUpdate() {
        val info = _state.value.pendingUpdate ?: return
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${app.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
            _state.update { it.copy(updateMessage = "Разрешите установку из этого источника и нажмите «Обновить» снова") }
            return
        }
        launchedApk = ""
        _state.update { it.copy(updateBusy = true, updateMessage = "Загрузка…", updateProgress = 0f) }
        UpdateDownloadService.start(app, info)
    }

    private fun launchInstaller(apkPath: String) {
        val app = getApplication<Application>()
        val apk = java.io.File(apkPath)
        if (!apk.exists()) {
            _state.update { it.copy(updateBusy = false, updateMessage = "Файл обновления не найден") }
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(intent)
    }

    fun setEqOpen(open: Boolean) {
        _state.update { it.copy(eqOpen = open) }
    }

    fun setEqEnabled(enabled: Boolean) {
        saveSettings(_state.value.settings.copy(eqEnabled = enabled))
    }

    fun setEqLayout(bands: Int) {
        val current = _state.value.settings
        val from = EqLayout.fromBands(current.eqBands)
        val to = EqLayout.fromBands(bands)
        val gains = remapGains(from, parseGains(current.eqGains, from), to)
        saveSettings(current.copy(eqBands = to.bands, eqGains = formatGains(gains)))
    }

    fun setEqBand(index: Int, gainDb: Float) {
        val current = _state.value.settings
        val layout = EqLayout.fromBands(current.eqBands)
        val gains = parseGains(current.eqGains, layout)
        if (index !in gains.indices) return
        gains[index] = gainDb.coerceIn(-12f, 12f)
        saveSettings(current.copy(eqGains = formatGains(gains), eqEnabled = true))
    }

    fun setEqPreamp(preampDb: Float) {
        saveSettings(_state.value.settings.copy(eqPreampDb = preampDb.coerceIn(-12f, 6f), eqEnabled = true))
    }

    fun applyEqPreset(name: String) {
        val layout = EqLayout.fromBands(_state.value.settings.eqBands)
        saveSettings(
            _state.value.settings.copy(
                eqEnabled = name != "flat" || _state.value.settings.eqEnabled,
                eqGains = formatGains(presetGains(name, layout)),
            ),
        )
    }

    private fun applyEq(settings: PlayerSettings) {
        val layout = EqLayout.fromBands(settings.eqBands)
        EqualizerHub.apply(settings.eqEnabled, layout, parseGains(settings.eqGains, layout), settings.eqPreampDb)
    }

    fun openNfs() {
        val target = parseNfs(_state.value.settings.nfsUrl)
        if (target == null) {
            _state.update { it.copy(nfsBrowsing = true, nfsError = "Укажите NFS в Настройках: nfs://host/export", nfsEntries = emptyList()) }
            return
        }
        nfsTarget = target
        loadNfs(target)
    }

    fun closeNfs() {
        nfsTarget = null
        _state.update { it.copy(nfsBrowsing = false, nfsEntries = emptyList(), nfsError = "", nfsPath = "") }
    }

    fun enterNfs(entry: NfsEntry) {
        val current = nfsTarget ?: return
        if (entry.directory) {
            val next = current.child(entry.name)
            nfsTarget = next
            loadNfs(next)
        } else if (isAudioName(entry.name)) {
            playNfs(entry)
        }
    }

    fun nfsUp() {
        val current = nfsTarget ?: return
        if (current.path.isBlank()) {
            closeNfs()
            return
        }
        val parent = current.parent()
        nfsTarget = parent
        loadNfs(parent)
    }

    fun playNfsFolder(name: String? = null) {
        val current = nfsTarget ?: return
        val folder = if (name.isNullOrBlank()) current else current.child(name)
        val account = NfsAccount(_state.value.settings.nfsUser, _state.value.settings.nfsPassword)
        playRemoteFolder(
            label = folder.uriFor(),
            load = { nfsSessions.collectAudio(folder, account, recursive = true).map { it.toMediaItem() } },
        )
    }

    private fun loadNfs(target: NfsTarget) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    nfsBrowsing = true,
                    nfsLoading = true,
                    nfsError = "",
                    nfsPath = target.uriFor(),
                )
            }
            val settings = _state.value.settings
            val account = NfsAccount(settings.nfsUser, settings.nfsPassword)
            val result = withContext(Dispatchers.IO) { runCatching { nfsSessions.list(target, account) } }
            _state.update {
                result.fold(
                    onSuccess = { entries -> it.copy(nfsLoading = false, nfsEntries = entries, nfsError = "") },
                    onFailure = { err -> it.copy(nfsLoading = false, nfsEntries = emptyList(), nfsError = err.message ?: "Ошибка NFS") },
                )
            }
        }
    }

    private fun playNfs(entry: NfsEntry) {
        catalogMode = false
        savable = null
        _state.update { it.copy(canSave = false, saveMessage = "", saveCatalogId = "") }
        val current = nfsTarget ?: return
        val account = NfsAccount(_state.value.settings.nfsUser, _state.value.settings.nfsPassword)
        viewModelScope.launch {
            val direct = withContext(Dispatchers.IO) {
                runCatching { nfsSessions.collectAudio(current, account, recursive = false) }.getOrDefault(emptyList())
            }
            val nested = withContext(Dispatchers.IO) {
                runCatching { nfsSessions.collectAudio(current, account, recursive = true) }.getOrDefault(direct)
            }
            val player = controller ?: return@launch
            folderItems = direct.map { it.toMediaItem() }
            treeItems = nested.map { it.toMediaItem() }
            allItems = treeItems
            shareQueueReady = false
            val queue = activeQueue()
            val index = queue.indexOfFirst { it.mediaId == current.uriFor(entry.name) }.coerceAtLeast(0)
            startQueue(player, queue.ifEmpty { folderItems }, index)
            ensureShareQueue()
        }
    }

    fun openSmb() {
        val target = parseSmb(_state.value.settings.smbUrl)
        if (target == null) {
            _state.update { it.copy(smbBrowsing = true, smbError = "Укажите SMB в Настройках: smb://host/share", smbEntries = emptyList()) }
            return
        }
        smbTarget = target
        loadSmb(target)
    }

    fun closeSmb() {
        smbTarget = null
        _state.update { it.copy(smbBrowsing = false, smbEntries = emptyList(), smbError = "", smbPath = "") }
    }

    fun enterSmb(entry: SmbEntry) {
        val current = smbTarget ?: return
        if (entry.directory) {
            val next = current.child(entry.name)
            smbTarget = next
            loadSmb(next)
        } else if (isAudioName(entry.name)) {
            playSmb(entry)
        }
    }

    fun smbUp() {
        val current = smbTarget ?: return
        val root = parseSmb(_state.value.settings.smbUrl) ?: return
        if (current.path == root.path) {
            closeSmb()
            return
        }
        val parent = current.parent()
        smbTarget = parent
        loadSmb(parent)
    }

    private fun loadSmb(target: SmbTarget) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    smbBrowsing = true,
                    smbLoading = true,
                    smbError = "",
                    smbPath = target.uriFor(),
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { smbSessions.list(target, SmbAccount.from(_state.value.settings)) }
            }
            _state.update {
                result.fold(
                    onSuccess = { entries -> it.copy(smbLoading = false, smbEntries = entries, smbError = "") },
                    onFailure = { err -> it.copy(smbLoading = false, smbEntries = emptyList(), smbError = err.message ?: "Ошибка SMB") },
                )
            }
        }
    }

    private fun playSmb(entry: SmbEntry) {
        catalogMode = false
        savable = null
        _state.update { it.copy(canSave = false, saveMessage = "", saveCatalogId = "") }
        val current = smbTarget ?: return
        val account = SmbAccount.from(_state.value.settings)
        viewModelScope.launch {
            val direct = withContext(Dispatchers.IO) {
                runCatching { smbSessions.collectAudio(current, account, recursive = false) }.getOrDefault(emptyList())
            }
            val nested = withContext(Dispatchers.IO) {
                runCatching { smbSessions.collectAudio(current, account, recursive = true) }.getOrDefault(direct)
            }
            val player = controller ?: return@launch
            folderItems = direct.map { it.toMediaItem(current.host) }
            treeItems = nested.map { it.toMediaItem(current.host) }
            allItems = treeItems
            shareQueueReady = false
            val queue = activeQueue()
            val index = queue.indexOfFirst { it.localConfiguration?.uri?.toString() == current.uriFor(entry.name) }.coerceAtLeast(0)
            startQueue(player, queue.ifEmpty { folderItems }, index)
            ensureShareQueue()
        }
    }

    fun setPlayPanel(open: Boolean) {
        _state.update { it.copy(playPanelOpen = open, nowOpen = open) }
    }

    fun setNowOpen(open: Boolean) {
        _state.update { it.copy(nowOpen = open, playPanelOpen = false) }
    }

    fun cyclePlayOrder() {
        val next = PlayOrder.from(_state.value.settings.playOrder).next()
        saveSettings(_state.value.settings.copy(playOrder = next.id))
        controller?.applyPlayMode(next, PlayRepeat.from(_state.value.settings.playRepeat))
    }

    fun cyclePlayScope() {
        val next = PlayScope.from(_state.value.settings.playScope).next()
        saveSettings(_state.value.settings.copy(playScope = next.id))
        if (next == PlayScope.All) ensureShareQueue() else rebuildQueue()
    }

    fun cyclePlayRepeat() {
        val next = PlayRepeat.from(_state.value.settings.playRepeat).next()
        saveSettings(_state.value.settings.copy(playRepeat = next.id))
        controller?.applyPlayMode(PlayOrder.from(_state.value.settings.playOrder), next)
        rebuildQueue()
    }

    private fun activeQueue(): List<MediaItem> {
        val settings = _state.value.settings
        if (PlayRepeat.from(settings.playRepeat) == PlayRepeat.Folder && folderItems.isNotEmpty()) return folderItems
        return when (PlayScope.from(settings.playScope)) {
            PlayScope.Folder -> folderItems
            PlayScope.Tree -> treeItems.ifEmpty { folderItems }
            PlayScope.All -> allItems.ifEmpty { treeItems.ifEmpty { folderItems } }
        }
    }

    private fun rebuildQueue() {
        val player = controller ?: return
        val queue = activeQueue()
        val currentId = player.currentMediaItem?.mediaId ?: return
        if (queue.isEmpty()) return
        val items = if (queue.any { it.mediaId == currentId }) queue else listOfNotNull(player.currentMediaItem) + queue
        if (player.mediaItemCount == items.size && (0 until player.mediaItemCount).all { player.getMediaItemAt(it).mediaId == items[it].mediaId }) {
            return
        }
        val index = items.indexOfFirst { it.mediaId == currentId }.coerceAtLeast(0)
        val position = player.currentPosition
        val playing = player.playWhenReady
        player.setMediaItems(items, index, position)
        player.prepare()
        player.playWhenReady = playing
        player.applyPlayMode(PlayOrder.from(_state.value.settings.playOrder), PlayRepeat.from(_state.value.settings.playRepeat))
    }

    private fun ensureShareQueue() {
        if (shareQueueReady) {
            rebuildQueue()
            return
        }
        val settings = _state.value.settings
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        nfsTarget != null || _state.value.now.location.startsWith("nfs://") -> {
                            val root = parseNfs(settings.nfsUrl)
                            if (root == null) emptyList()
                            else nfsSessions.collectAudio(root, NfsAccount(settings.nfsUser, settings.nfsPassword), recursive = true)
                                .map { it.toMediaItem() }
                        }
                        smbTarget != null || _state.value.now.location.startsWith("smb://") -> {
                            val root = parseSmb(settings.smbUrl)?.let { SmbTarget(it.host, it.share, "") }
                            if (root == null) emptyList()
                            else smbSessions.collectAudio(root, SmbAccount.from(settings), recursive = true)
                                .map { it.toMediaItem(root.host) }
                        }
                        else -> {
                            val base = normalizeWebDav(settings.webdavUrl)
                            if (base.isBlank()) emptyList()
                            else {
                                val account = WebDavAccount(base, settings.webdavUser, settings.webdavPassword)
                                webdav.collectAudio(account, base, recursive = true).map { it.toMediaItem() }
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            }
            if (loaded.isNotEmpty()) {
                allItems = loaded
                shareQueueReady = true
            }
            rebuildQueue()
        }
    }

    private fun startQueue(player: Player, items: List<MediaItem>, index: Int) {
        if (items.isEmpty()) {
            AppLog.e("play queue is empty")
            _state.update { it.copy(playError = "Очередь пустая") }
            return
        }
        AppLog.i("play queue size=${items.size} index=$index id=${items.getOrNull(index)?.mediaId}")
        player.setMediaItems(items, index.coerceIn(0, items.lastIndex), 0)
        applyPlayMode(_state.value.settings, player)
        player.prepare()
        player.play()
    }

    private fun applyPlayMode(settings: PlayerSettings, player: Player? = controller) {
        player?.applyPlayMode(PlayOrder.from(settings.playOrder), PlayRepeat.from(settings.playRepeat))
    }

    private fun connect() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                val media = future.get()
                controller = media
                media.addListener(listener)
                pendingLocal?.let { track ->
                    pendingLocal = null
                    playLocal(track)
                }
                media.applyPlayMode(
                    PlayOrder.from(_state.value.settings.playOrder),
                    PlayRepeat.from(_state.value.settings.playRepeat),
                )
                publishNow(media)
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun publishNow(player: Player) {
        val meta = player.mediaMetadata
        val item = player.currentMediaItem
        val mediaId = item?.mediaId.orEmpty()
        val previous = _state.value.now
        val local = localTrack(mediaId)
        val artwork = meta.artworkData ?: previous.artwork.takeIf { previous.mediaId == mediaId }
        val year = (meta.releaseYear ?: meta.recordingYear)?.takeIf { it > 0 }?.toString()
            ?: local?.year?.takeIf { it > 0 }?.toString()
            ?: previous.year.takeIf { previous.mediaId == mediaId }.orEmpty()
        val location = local?.location?.ifBlank { null }
            ?: item?.localConfiguration?.uri?.toString().orEmpty()
        _state.update {
            it.copy(
                now = NowPlaying(
                    title = meta.title?.toString()?.ifBlank { null } ?: local?.title.orEmpty(),
                    artist = realArtist(meta, item) ?: local?.artist.orEmpty(),
                    album = meta.albumTitle?.toString()?.ifBlank { null } ?: local?.album.orEmpty(),
                    year = year,
                    location = location,
                    artwork = artwork,
                    mediaId = mediaId,
                    playing = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0),
                    durationMs = player.duration.coerceAtLeast(0),
                    sourceLabel = if (mediaId.startsWith("torrent:")) "поток" else item?.localConfiguration?.uri?.scheme.orEmpty(),
                ),
            )
        }
        if (artwork == null && local != null) loadAlbumArt(mediaId, local.albumId)
    }

    private fun realArtist(meta: MediaMetadata, item: MediaItem?): String? {
        val artist = meta.artist?.toString()?.trim().orEmpty()
        if (artist.isBlank() || artist == "WebDAV" || artist.equals("<unknown>", ignoreCase = true)) return null
        val host = item?.localConfiguration?.uri?.host.orEmpty()
        if (host.isNotBlank() && artist.equals(host, ignoreCase = true)) return null
        return artist
    }

    private fun localTrack(mediaId: String): Track? {
        if (!mediaId.startsWith("local:")) return null
        val id = mediaId.removePrefix("local:").toLongOrNull() ?: return null
        return _state.value.tracks.firstOrNull { it.id == id }
    }

    private fun loadAlbumArt(mediaId: String, albumId: Long) {
        if (albumId <= 0L || artLoading == mediaId) return
        artLoading = mediaId
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { library.albumArt(albumId) }
            artLoading = ""
            if (bytes == null) return@launch
            _state.update { current ->
                if (current.now.mediaId == mediaId && current.now.artwork == null) {
                    current.copy(now = current.now.copy(artwork = bytes))
                } else {
                    current
                }
            }
        }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        smbSessions.close()
        nfsSessions.close()
        super.onCleared()
    }
}

private fun parentPath(location: String): String {
    val norm = location.replace('\\', '/').trimEnd('/')
    return norm.substringBeforeLast('/', missingDelimiterValue = "")
}

private fun inTree(location: String, folder: String): Boolean {
    if (folder.isBlank()) return true
    val parent = parentPath(location)
    return parent == folder || parent.startsWith("$folder/")
}

private fun ru.ptplay.app.smb.SmbTrack.toMediaItem(host: String): MediaItem =
    MediaItem.Builder()
        .setMediaId(uri)
        .setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
        .build()

private fun Track.toMediaItem(source: String): MediaItem =
    MediaItem.Builder()
        .setMediaId("$source:$id")
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .apply { if (year > 0) setReleaseYear(year) }
                .build(),
        )
        .build()

private fun WebDavEntry.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(url)
        .setUri(url)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
        .build()

private fun NfsTrack.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(uri)
        .setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
        .build()
