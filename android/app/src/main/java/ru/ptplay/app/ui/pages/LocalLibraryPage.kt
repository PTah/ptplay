package ru.ptplay.app.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.library.Track
import ru.ptplay.app.ui.PlayerUiState
import ru.ptplay.app.ui.PlayerViewModel
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.Panel

@Composable
fun LocalLibraryPage(state: PlayerUiState, vm: PlayerViewModel) {
    when {
        state.permissionNeeded && state.settings.localFolders.isBlank() -> EmptyState(
            title = "Нужен доступ к музыке",
            text = "Разрешите чтение аудио, чтобы собрать локальную библиотеку.",
            action = "Запросить снова",
            onAction = vm::refreshLibrary,
        )
        !state.libraryReady -> EmptyState("Сканирую устройство", "Читаю MediaStore в фоне.", null, null)
        state.tracks.isEmpty() -> EmptyState(
            title = "Пока пусто",
            text = "В выбранных папках нет музыки. Добавьте папку в Настройках или положите FLAC и MP3.",
            action = "Обновить",
            onAction = vm::refreshLibrary,
        )
        else -> Column(Modifier.fillMaxSize()) {
            if (state.playError.isNotBlank()) {
                Text(state.playError, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("${state.tracks.size} треков", color = Mute, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
            }
            items(state.tracks, key = { it.id }) { track ->
                TrackRow(track, playing = state.now.mediaId == "local:${track.id}") { vm.playLocal(track) }
            }
            item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, playing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Gold.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (playing) {
                Text("▶", color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            } else {
                Text(track.title.take(1).uppercase(), color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(track.title, color = if (playing) Gold else androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatDuration(track.durationMs), color = Mute, fontSize = 12.sp)
    }
}

@Composable
fun EmptyState(title: String, text: String, action: String?, onAction: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(title, color = androidx.compose.ui.graphics.Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(text, color = Mute, fontSize = 15.sp)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                Text(action)
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return ""
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}
