package ru.ptplay.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import ru.ptplay.app.ui.pages.DiscoverPage
import ru.ptplay.app.ui.pages.LocalLibraryPage
import ru.ptplay.app.ui.pages.NetworkLibraryPage
import ru.ptplay.app.ui.pages.SettingsPage
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Mute

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PtPlayRoot(vm: PlayerViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val modes = HomeMode.entries
    val pager = rememberPagerState(pageCount = { modes.size })

    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        vm.onPermission(result[permission] == true)
    }

    LaunchedEffect(Unit) {
        val asked = buildList {
            add(permission)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        launcher.launch(asked.toTypedArray())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.checkUpdate(manual = false)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { page ->
            vm.setMode(modes[page])
        }
    }
    LaunchedEffect(state.mode) {
        val target = modes.indexOf(state.mode)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(Modifier.fillMaxSize()) {
            Header(mode = modes[pager.currentPage], page = pager.currentPage, pages = modes.size)
            HorizontalPager(
                state = pager,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                when (modes[page]) {
                    HomeMode.Local -> LocalLibraryPage(state, vm)
                    HomeMode.Network -> NetworkLibraryPage(state, vm)
                    HomeMode.Discover -> DiscoverPage(state, vm)
                    HomeMode.Settings -> SettingsPage(state, vm)
                }
            }
            MiniPlayer(state, vm)
        }
        if (state.nowOpen) {
            NowPlayingScreen(state, vm)
        }
        if (state.eqOpen) {
            EqualizerPanel(state, vm)
        }
        val update = state.pendingUpdate
        if (update != null) {
            AlertDialog(
                onDismissRequest = vm::dismissUpdate,
                title = { Text("Доступна новая версия ${update.version}") },
                text = {
                    Column {
                        update.note?.let { Text(it) }
                        if (update.mandatory) Text("Обновление обязательно.")
                        if (state.updateBusy) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { state.updateProgress.coerceAtLeast(0f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.updateMessage.isNotBlank()) Text(state.updateMessage)
                    }
                },
                confirmButton = {
                    TextButton(onClick = vm::installUpdate, enabled = !state.updateBusy) {
                        Text(if (state.updateBusy) "Загрузка…" else "Обновить")
                    }
                },
                dismissButton = if (!update.mandatory) {
                    { TextButton(onClick = vm::dismissUpdate) { Text("Позже") } }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun Header(mode: HomeMode, page: Int, pages: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        Text("ptplay", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
        Spacer(Modifier.height(6.dp))
        Text(mode.title, color = MaterialTheme.colorScheme.onBackground, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(mode.subtitle, color = Mute, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(pages) { index ->
                Box(
                    Modifier
                        .size(if (index == page) 18.dp else 7.dp, 7.dp)
                        .clip(CircleShape)
                        .background(if (index == page) Gold else Mute.copy(alpha = 0.35f)),
                )
            }
            Text("  свайп", color = Mute, fontSize = 12.sp)
        }
    }
}
