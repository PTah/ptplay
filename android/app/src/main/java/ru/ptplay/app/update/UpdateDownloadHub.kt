package ru.ptplay.app.update

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class UpdateDownloadState(
    val busy: Boolean = false,
    val progress: Float = -1f,
    val message: String = "",
    val apkPath: String = "",
    val error: String = "",
    val done: Boolean = false,
    val version: String = "",
)

object UpdateDownloadHub {
    private val _state = MutableStateFlow(UpdateDownloadState())
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    fun start(version: String) {
        _state.value = UpdateDownloadState(busy = true, progress = 0f, message = "Загрузка…", version = version)
    }

    fun progress(read: Long, total: Long) {
        val progress = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else -1f
        val text = if (total > 0) {
            "Загрузка ${(progress * 100).toInt()}%"
        } else {
            "Загрузка ${read / (1024 * 1024)} МБ"
        }
        _state.update { it.copy(busy = true, progress = progress, message = text, error = "", done = false) }
    }

    fun success(apkPath: String, version: String) {
        _state.value = UpdateDownloadState(
            busy = false,
            progress = 1f,
            message = "Обновление скачано",
            apkPath = apkPath,
            done = true,
            version = version,
        )
    }

    fun fail(message: String) {
        _state.update {
            it.copy(busy = false, progress = -1f, message = message, error = message, done = false, apkPath = "")
        }
    }

    fun consumeDone() {
        _state.update { it.copy(done = false, apkPath = "") }
    }
}
