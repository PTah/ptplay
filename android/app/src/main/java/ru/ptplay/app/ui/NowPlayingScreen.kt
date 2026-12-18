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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.playback.PlayMode
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute

@Composable
fun NowPlayingScreen(state: PlayerUiState, vm: PlayerViewModel) {
    val now = state.now
    val cover = remember(now.mediaId, now.artwork) {
        now.artwork?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Text("Закрыть", color = Gold, modifier = Modifier.clickable { vm.setNowOpen(false) }.padding(vertical = 8.dp))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .size(240.dp)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(24.dp))
                .background(Gold.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                Image(cover, contentDescription = "Обложка", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text("♪", color = Gold, fontSize = 64.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(now.title.ifBlank { "Ничего не играет" }, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Info("Исполнитель", now.artist)
        Info("Альбом", now.album)
        if (now.year.isNotBlank()) Info("Год", now.year)
        Info("Файл", now.location)
        Spacer(Modifier.height(16.dp))
        Text("Режим воспроизведения", color = Gold, fontWeight = FontWeight.SemiBold)
        PlayMode.entries.forEach { mode ->
            val selected = state.settings.playMode == mode.id
            Text(
                mode.title,
                color = if (selected) Ink else Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Gold else Mute.copy(alpha = 0.14f))
                    .clickable { vm.setPlayMode(mode.id) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Info(label: String, value: String) {
    if (value.isBlank()) return
    Spacer(Modifier.height(8.dp))
    Text(label, color = Mute, fontSize = 12.sp)
    Text(value, color = Color.White, fontSize = 16.sp)
}

@Composable
fun PlayModeRow(state: PlayerUiState, vm: PlayerViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlayMode.entries.forEach { mode ->
            val selected = state.settings.playMode == mode.id
            Text(
                modeShort(mode),
                color = if (selected) Ink else Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Gold else Mute.copy(alpha = 0.16f))
                    .clickable { vm.setPlayMode(mode.id) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

private fun modeShort(mode: PlayMode): String = when (mode) {
    PlayMode.Order -> "Порядок"
    PlayMode.Random -> "Случайно"
    PlayMode.LoopOne -> "Одна"
    PlayMode.LoopFolder -> "Папка"
    PlayMode.LoopAll -> "Всё"
}
