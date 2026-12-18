package ru.ptplay.app.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.catalog.CatalogTrack
import ru.ptplay.app.ui.PlayerUiState
import ru.ptplay.app.ui.PlayerViewModel
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.Panel
import ru.ptplay.app.ui.theme.PanelSoft

@Composable
fun DiscoverPage(state: PlayerUiState, vm: PlayerViewModel) {
    val s = state.settings
    LaunchedEffect(s.yandexToken) {
        if (s.yandexToken.isNotBlank() && state.catalog.isEmpty() && !state.catalogLoading) {
            vm.loadCatalog()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("Яндекс Музыка")
            Chip("Apple Music")
            Chip("Spotify")
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (s.indexerUrl.isBlank() || s.streamUrl.isBlank()) {
                "Индексатор и TorrServer не заданы. Нет файла дома — плеер не ищет его в интернете."
            } else {
                "Поиск вне библиотеки: ${if (s.allowRemoteResolve) "вкл" else "выкл"}. Поток с TorrServer подключим следующим шагом."
            },
            color = Mute,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        when {
            s.yandexToken.isBlank() -> Block("Чарт Яндекса", "Вставьте OAuth-токен в Настройках. Каталог даст только имена треков.")
            state.catalogLoading -> Text("Читаю чарт…", color = Mute)
            state.catalogError.isNotBlank() -> Text(state.catalogError, color = Gold)
            state.catalog.isEmpty() -> Text("Чарт пустой", color = Mute)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.catalog, key = { it.id + it.title }) { item ->
                    CatalogRow(item) { vm.playCatalog(item) }
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(item: CatalogTrack, onPlay: () -> Unit) {
    val local = item.localTrackId != null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .clickable(enabled = local, onClick = onPlay)
            .padding(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(item.artist.ifBlank { "исполнитель не указан" }, color = Mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (local) "есть" else "нет файла", color = if (local) Gold else Mute, fontSize = 12.sp)
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(PanelSoft)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        fontSize = 13.sp,
    )
}

@Composable
private fun Block(title: String, body: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .padding(18.dp),
    ) {
        Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        Text(body, color = Mute, fontSize = 14.sp)
    }
}
