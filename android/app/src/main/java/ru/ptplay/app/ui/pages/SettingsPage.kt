package ru.ptplay.app.ui.pages

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.ptplay.app.library.LocalFolderLibrary
import ru.ptplay.app.library.localFolderList
import ru.ptplay.app.settings.PlayerSettings
import ru.ptplay.app.ui.PlayerUiState
import ru.ptplay.app.ui.PlayerViewModel
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Mute

@Composable
fun SettingsPage(state: PlayerUiState, vm: PlayerViewModel) {
    var draft by remember { mutableStateOf(state.settings) }
    var dirty by remember { mutableStateOf(false) }
    var hydrated by remember { mutableStateOf(false) }

    LaunchedEffect(state.settings) {
        if (!dirty) {
            draft = state.settings
            hydrated = true
        }
    }
    LaunchedEffect(draft) {
        if (!hydrated) return@LaunchedEffect
        delay(350)
        if (draft != state.settings) vm.saveSettings(draft)
        if (draft == state.settings) dirty = false
    }

    fun edit(next: PlayerSettings) {
        dirty = true
        draft = next
    }

    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addLocalFolder(uri)
    }
    val folders = localFolderList(state.settings.localFolders)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Block("Библиотеки", "Локальные папки устройства и сетевые источники.")
        Section("Локальные библиотеки", "Укажите папки на телефоне, где лежит музыка. Если папки не выбраны, плеер читает всю музыку устройства. Сохранённый поток пишется в первую выбранную папку; если раньше папка была только для чтения, укажите её заново.")
        if (folders.isEmpty()) {
            Text("Папки не выбраны: читается вся музыка устройства.", color = Mute, fontSize = 13.sp)
        }
        folders.forEach { uri ->
            val label = remember(uri) { LocalFolderLibrary(context).folderLabel(Uri.parse(uri)) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.weight(1f))
                Text(
                    "Убрать",
                    color = Gold,
                    modifier = Modifier.clickable { vm.removeLocalFolder(uri) }.padding(8.dp),
                )
            }
        }
        Text(
            "Добавить папку",
            color = Gold,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { folderPicker.launch(null) }.padding(vertical = 6.dp),
        )

        Section("Сетевые библиотеки", "SMB, NFS, WebDAV, торрент, каталоги и обновления.")
        Section("SMB", "Адрес шары и учётная запись. Пустой пользователь — гостевой вход. Домен можно не заполнять.")
        Field("Адрес SMB", draft.smbUrl, hint = "smb://10.0.0.1/Music") { edit(draft.copy(smbUrl = it)) }
        Field("Пользователь SMB", draft.smbUser) { edit(draft.copy(smbUser = it)) }
        Field("Домен SMB", draft.smbDomain) { edit(draft.copy(smbDomain = it)) }
        Field("Пароль SMB", draft.smbPassword, password = true) { edit(draft.copy(smbPassword = it)) }

        Section("WebDAV", "Яндекс.Диск или свой сервер. Для Диска нужен пароль приложения, не пароль почты.")
        Field("Адрес WebDAV", draft.webdavUrl, hint = "https://webdav.yandex.ru") { edit(draft.copy(webdavUrl = it)) }
        Field("Пользователь WebDAV", draft.webdavUser) { edit(draft.copy(webdavUser = it)) }
        Field("Пароль WebDAV", draft.webdavPassword, password = true) { edit(draft.copy(webdavPassword = it)) }

        Section("NFS", "Адрес экспорта NFSv3. Логин — числовой UID, если сервер пускает не всех. На Android клиент ходит с порта выше 1024: на NAS включите insecure / non-privileged ports.")
        Field("Адрес NFS", draft.nfsUrl, hint = "nfs://10.0.0.1/music") { edit(draft.copy(nfsUrl = it)) }
        Field("Пользователь NFS", draft.nfsUser) { edit(draft.copy(nfsUser = it)) }
        Field("Пароль NFS", draft.nfsPassword, password = true) { edit(draft.copy(nfsPassword = it)) }

        Section(
            "Яндекс Музыка",
            "Нужен OAuth-токен, не пароль аккаунта. Токен открывает чарт, рекомендации и плейлисты как список названий. Аудио из Яндекса плеер не качает.",
        )
        Field("Токен Яндекс Музыки", draft.yandexToken, password = true) { edit(draft.copy(yandexToken = it)) }
        Text("Apple Music и Spotify пока без входа: каталоги ещё не подключены.", color = Mute, fontSize = 13.sp)

        Section(
            "Торрент-сервер",
            "TorrServer качает раздачу и отдаёт файл плееру. Дома достаточно локального адреса. Вне дома сервер виден только через VPN или внешний адрес, и тогда нужны логин и пароль. Пустые поля: плеер к торрентам не ходит.",
        )
        Field("Адрес TorrServer", draft.streamUrl, hint = "http://10.0.0.1:8090") { edit(draft.copy(streamUrl = it)) }
        Field("Логин TorrServer", draft.streamUser) { edit(draft.copy(streamUser = it)) }
        Field("Пароль TorrServer", draft.streamPassword, password = true) { edit(draft.copy(streamPassword = it)) }

        Section("Что брать с торрента", "Плеер будет искать только отмеченные форматы.")
        Toggle("FLAC", draft.wantFlac) { edit(draft.copy(wantFlac = it, preferLossless = it || draft.wantApe)) }
        Toggle("MP3", draft.wantMp3) { edit(draft.copy(wantMp3 = it)) }
        Toggle("APE", draft.wantApe) { edit(draft.copy(wantApe = it, preferLossless = draft.wantFlac || it)) }
        Toggle("M4A", draft.wantM4a) { edit(draft.copy(wantM4a = it)) }

        Section(
            "Поиск раздач",
            "Индексатор — отдельный сервер поиска, Jackett, Prowlarr или Jacred. Он находит раздачу по названию, а TorrServer уже качает файл. Ключ — API-ключ индексатора.",
        )
        Field("Адрес индексатора", draft.indexerUrl, hint = "http://10.0.0.1:9117/jackett") { edit(draft.copy(indexerUrl = it)) }
        Field("Ключ индексатора", draft.indexerKey, password = true) { edit(draft.copy(indexerKey = it)) }
        Toggle("Искать трек вне своей библиотеки", draft.allowRemoteResolve) {
            edit(draft.copy(allowRemoteResolve = it))
        }
        Section(
            "Обновления",
            "Плеер сравнивает свою версию с последним релизом на GitHub и предлагает скачать APK.",
        )
        Text(
            "Проверить обновление",
            color = Gold,
            modifier = Modifier.clickable { vm.checkUpdate(manual = true) }.padding(vertical = 6.dp),
        )
        if (state.updateMessage.isNotBlank()) {
            Text(state.updateMessage, color = Mute, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text("После сохранения откройте «Сетевые библиотеки» и нажмите SMB, WebDAV или NFS.", color = Mute, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Block(title: String, hint: String) {
    Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 22.sp)
    Text(hint, color = Mute, fontSize = 13.sp)
}

@Composable
private fun Section(title: String, hint: String) {
    Spacer(Modifier.height(6.dp))
    Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    Text(hint, color = Mute, fontSize = 13.sp)
}

@Composable
private fun Field(
    label: String,
    value: String,
    password: Boolean = false,
    hint: String = "",
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (hint.isBlank()) null else ({ Text(hint) }),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = androidx.compose.ui.graphics.Color.White)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
