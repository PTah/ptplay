package ru.ptplay.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
        if (hasTrack && now.durationMs > 0) {
            SeekBar(
                positionMs = now.positionMs,
                durationMs = now.durationMs,
                onSeek = vm::seek,
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = remember(now.mediaId, now.artwork) {
                now.artwork?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Gold.copy(alpha = 0.18f))
                    .clickable(enabled = hasTrack) { vm.setNowOpen(true) },
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null) {
                    Image(
                        cover,
                        contentDescription = "Обложка",
                        modifier = Modifier.size(48.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(if (hasTrack) "♪" else "·", color = Gold, fontSize = 20.sp)
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .clickable(enabled = hasTrack) { vm.setNowOpen(true) },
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
                if (state.canSave || state.saveBusy || (hasTrack && state.saveMessage.isNotBlank())) {
                    Text(
                        when {
                            state.saveBusy -> "Сохраняю…"
                            state.saveMessage.isNotBlank() -> state.saveMessage
                            else -> "Сохранить"
                        },
                        color = Gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable(enabled = state.canSave && !state.saveBusy) { vm.saveCurrentTrack() }
                            .padding(top = 2.dp),
                    )
                }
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
        PlayModeRow(state, vm)
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Float) -> Unit) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(durationMs) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun fractionAt(x: Float): Float = (x / size.width.toFloat()).coerceIn(0f, 1f)
                    var current = fractionAt(down.position.x)
                    dragFraction = current
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        current = fractionAt(change.position.x)
                        dragFraction = current
                        change.consume()
                        if (change.changedToUp() || !change.pressed) {
                            onSeek(current)
                            dragFraction = null
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(Mute.copy(alpha = 0.28f)),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .background(Gold),
        )
    }
}
