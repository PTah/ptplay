package ru.ptplay.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.Panel

@Composable
fun MiniPlayer(state: PlayerUiState, vm: PlayerViewModel) {
    val now = state.now
    val hasTrack = now.title.isNotBlank()
    Column(
        Modifier
            .fillMaxWidth()
            .background(Panel)
            .navigationBarsPadding(),
    ) {
        if (state.playPanelOpen && hasTrack) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Режим воспроизведения", color = Gold, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                ru.ptplay.app.playback.PlayMode.entries.forEach { mode ->
                    val selected = state.settings.playMode == mode.id
                    Text(
                        mode.title,
                        color = if (selected) Ink else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Gold else Mute.copy(alpha = 0.12f))
                            .clickable { vm.setPlayMode(mode.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
        if (hasTrack && now.durationMs > 0) {
            LinearProgressIndicator(
                progress = { (now.positionMs.toFloat() / now.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = Gold,
                trackColor = Mute.copy(alpha = 0.2f),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Gold.copy(alpha = 0.18f))
                    .clickable(enabled = hasTrack) { vm.setPlayPanel(!state.playPanelOpen) },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (hasTrack) "♪" else "·", color = Gold, fontSize = 20.sp)
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .clickable(enabled = hasTrack) { vm.setPlayPanel(!state.playPanelOpen) },
            ) {
                Text(
                    if (hasTrack) now.title else "Ничего не играет",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (hasTrack) listOf(now.artist, now.sourceLabel).filter { it.isNotBlank() }.joinToString(" · ")
                    else "Выберите трек в библиотеке",
                    color = Mute,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "EQ",
                    color = if (vm.state.value.settings.eqEnabled) Gold else Mute,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.setEqOpen(true) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
                IconButton(onClick = vm::skipPrev, enabled = hasTrack) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onSurface)
                }
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Gold)
                        .clickable(enabled = hasTrack, onClick = vm::togglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Пуск",
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                IconButton(onClick = vm::skipNext, enabled = hasTrack) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Вперёд", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
