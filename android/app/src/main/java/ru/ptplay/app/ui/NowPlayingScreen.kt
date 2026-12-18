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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.ptplay.app.playback.PlayOrder
import ru.ptplay.app.playback.PlayRepeat
import ru.ptplay.app.playback.PlayScope
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.PanelSoft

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
        if (state.playError.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(state.playError, color = Gold, fontSize = 14.sp)
        }
        if (state.canSave || state.saveBusy || state.saveMessage.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Text(
                when {
                    state.saveBusy -> "Сохраняю…"
                    state.saveMessage.isNotBlank() -> state.saveMessage
                    else -> "Сохранить"
                },
                color = Ink,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Gold)
                    .clickable(enabled = state.canSave && !state.saveBusy) { vm.saveCurrentTrack() }
                    .padding(horizontal = 22.dp, vertical = 12.dp),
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
    val order = PlayOrder.from(state.settings.playOrder)
    val scope = PlayScope.from(state.settings.playScope)
    val repeat = PlayRepeat.from(state.settings.playRepeat)
    var hint by remember { mutableStateOf("") }
    LaunchedEffect(hint) {
        if (hint.isBlank()) return@LaunchedEffect
        delay(1600)
        hint = ""
    }
    Column(Modifier.fillMaxWidth()) {
        if (hint.isNotBlank()) {
            Text(
                hint,
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Gold)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeButton(orderIcon(order), order.title) {
                vm.cyclePlayOrder()
                hint = order.next().title
            }
            ModeButton(scopeIcon(scope), scope.title) {
                vm.cyclePlayScope()
                hint = scope.next().title
            }
            ModeButton(repeatIcon(repeat), repeat.title) {
                vm.cyclePlayRepeat()
                hint = repeat.next().title
            }
        }
    }
}

@Composable
private fun ModeButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PanelSoft),
    ) {
        Icon(icon, contentDescription = label, tint = Gold)
    }
}

private fun orderIcon(order: PlayOrder): ImageVector = when (order) {
    PlayOrder.Sequential -> Icons.AutoMirrored.Filled.List
    PlayOrder.Random -> Icons.Filled.Shuffle
}

private fun scopeIcon(scope: PlayScope): ImageVector = when (scope) {
    PlayScope.All -> Icons.Filled.LibraryMusic
    PlayScope.Folder -> Icons.Filled.Folder
    PlayScope.Tree -> Icons.Filled.FolderCopy
}

private fun repeatIcon(repeat: PlayRepeat): ImageVector = when (repeat) {
    PlayRepeat.All -> Icons.Filled.Repeat
    PlayRepeat.One -> Icons.Filled.RepeatOne
    PlayRepeat.Folder -> Icons.AutoMirrored.Filled.QueueMusic
}
