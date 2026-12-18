package ru.ptplay.app.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.nfs.NfsEntry
import ru.ptplay.app.smb.isAudioName
import ru.ptplay.app.webdav.isWebDavAudio
import ru.ptplay.app.ui.PlayerUiState
import ru.ptplay.app.ui.PlayerViewModel
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.Panel

@Composable
fun NetworkLibraryPage(state: PlayerUiState, vm: PlayerViewModel) {
    if (state.smbBrowsing) {
        RemoteBrowser(
            path = state.smbPath,
            loading = state.smbLoading,
            error = state.smbError.ifBlank { state.playError },
            busy = state.folderPlayBusy,
            onBack = vm::smbUp,
            onPlayFolder = { vm.playSmbFolder() },
        ) {
            items(state.smbEntries, key = { it.name }) { entry ->
                val playing = !entry.directory && state.now.mediaId == state.smbPath.trimEnd('/') + "/" + entry.name
                RemoteRow(
                    name = entry.name,
                    directory = entry.directory,
                    size = entry.size,
                    playable = entry.directory || isAudioName(entry.name),
                    playing = playing,
                    onPlayFolder = if (entry.directory) ({ vm.playSmbFolder(entry.name) }) else null,
                ) {
                    vm.enterSmb(entry)
                }
            }
        }
        return
    }
    if (state.webdavBrowsing) {
        RemoteBrowser(
            path = state.webdavPath,
            loading = state.webdavLoading,
            error = state.webdavError.ifBlank { state.playError },
            busy = state.folderPlayBusy,
            onBack = vm::webdavUp,
            onPlayFolder = { vm.playWebDavFolder() },
        ) {
            items(state.webdavEntries, key = { it.url }) { entry ->
                RemoteRow(
                    name = entry.name,
                    directory = entry.directory,
                    size = entry.size,
                    playable = entry.directory || isWebDavAudio(entry),
                    playing = state.now.mediaId == entry.url,
                    onPlayFolder = if (entry.directory) ({ vm.playWebDavFolder(entry.url) }) else null,
                ) {
                    vm.enterWebDav(entry)
                }
            }
        }
        return
    }
    if (state.nfsBrowsing) {
        RemoteBrowser(
            path = state.nfsPath,
            loading = state.nfsLoading,
            error = state.nfsError.ifBlank { state.playError },
            busy = state.folderPlayBusy,
            onBack = vm::nfsUp,
            onPlayFolder = { vm.playNfsFolder() },
        ) {
            items(state.nfsEntries, key = { it.name }) { entry: NfsEntry ->
                RemoteRow(
                    name = entry.name,
                    directory = entry.directory,
                    size = entry.size,
                    playable = entry.directory || isAudioName(entry.name),
                    playing = !entry.directory && state.now.mediaId == state.nfsPath.trimEnd('/') + "/" + entry.name,
                    onPlayFolder = if (entry.directory) ({ vm.playNfsFolder(entry.name) }) else null,
                ) {
                    vm.enterNfs(entry)
                }
            }
        }
        return
    }
    val s = state.settings
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Нажмите SMB, WebDAV или NFS. Логин и пароль задаются в Настройках.", color = Mute, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 6.dp))
        SourceCard("SMB", "Windows / NAS", s.smbUrl, onClick = vm::openSmb)
        SourceCard("WebDAV", "Яндекс.Диск и свой сервер", s.webdavUrl, onClick = vm::openWebDav)
        SourceCard("NFS", nfsHint(s.nfsUser), s.nfsUrl, onClick = vm::openNfs)
    }
}

private fun nfsHint(user: String): String =
    if (user.isBlank()) "Домашний NAS, NFSv3" else "UID $user, NFSv3"

@Composable
private fun RemoteBrowser(
    path: String,
    loading: Boolean,
    error: String,
    busy: Boolean,
    onBack: () -> Unit,
    onPlayFolder: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                Text("Назад")
            }
            Button(
                onClick = onPlayFolder,
                enabled = !busy && !loading,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            ) {
                Text(if (busy) "Собираю…" else "Играть папку")
            }
            Text(path, color = Mute, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading -> Text("Читаю шару…", color = Mute)
            else -> {
                if (error.isNotBlank()) {
                    Text(error, color = Gold, modifier = Modifier.padding(bottom = 8.dp))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            }
        }
    }
}

@Composable
private fun RemoteRow(
    name: String,
    directory: Boolean,
    size: Long,
    playable: Boolean,
    playing: Boolean = false,
    onPlayFolder: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .clickable(enabled = playable, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (playing) "▶" else if (directory) "▸" else "♪", color = Gold, modifier = Modifier.padding(end = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = if (playing) Gold else if (playable) Color.White else Mute, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(if (directory) "папка" else formatSize(size), color = Mute, fontSize = 12.sp)
        }
        if (onPlayFolder != null) {
            Text(
                "▶",
                color = Gold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onPlayFolder)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun SourceCard(title: String, hint: String, url: String, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(18.dp),
    ) {
        Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(hint, color = Mute, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            if (url.isBlank()) "не задано" else url,
            color = if (url.isBlank()) Mute else Color.White,
            fontSize = 14.sp,
        )
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes Б"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f КБ".format(kb)
    return "%.1f МБ".format(kb / 1024.0)
}
