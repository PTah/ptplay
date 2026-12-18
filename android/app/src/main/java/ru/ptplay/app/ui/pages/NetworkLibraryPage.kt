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
            error = state.smbError,
            onBack = vm::smbUp,
        ) {
            items(state.smbEntries, key = { it.name }) { entry ->
                val playing = !entry.directory && state.now.mediaId == state.smbPath.trimEnd('/') + "/" + entry.name
                RemoteRow(entry.name, entry.directory, entry.size, entry.directory || isAudioName(entry.name), playing) {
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
            error = state.webdavError,
            onBack = vm::webdavUp,
        ) {
            items(state.webdavEntries, key = { it.url }) { entry ->
                RemoteRow(entry.name, entry.directory, entry.size, entry.directory || isWebDavAudio(entry), state.now.mediaId == entry.url) {
                    vm.enterWebDav(entry)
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
        Text("Нажмите SMB или WebDAV. Логин и пароль задаются в Настройках. NFS — следующим шагом.", color = Mute, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 6.dp))
        SourceCard("SMB", "Windows / NAS", s.smbUrl, onClick = vm::openSmb)
        SourceCard("WebDAV", "Яндекс.Диск и свой сервер", s.webdavUrl, onClick = vm::openWebDav)
        SourceCard("NFS", nfsHint(s.nfsUser), s.nfsUrl, onClick = null)
    }
}

private fun nfsHint(user: String): String =
    if (user.isBlank()) "Домашний NAS, клиент ещё не открывает шару" else "Учётка сохранена, клиент NFS ещё не открывает шару"

@Composable
private fun RemoteBrowser(
    path: String,
    loading: Boolean,
    error: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                Text("Назад")
            }
            Text(path, color = Mute, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading -> Text("Читаю шару…", color = Mute)
            error.isNotBlank() -> Text(error, color = Gold)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun RemoteRow(name: String, directory: Boolean, size: Long, playable: Boolean, playing: Boolean = false, onClick: () -> Unit) {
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
