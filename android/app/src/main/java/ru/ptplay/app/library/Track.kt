package ru.ptplay.app.library

import android.net.Uri

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val albumId: Long,
    val location: String,
    val durationMs: Long,
    val uri: Uri,
    val mime: String?,
)

fun visibleArtist(raw: String?): String {
    val value = raw?.trim().orEmpty()
    return if (value.isBlank() || value.equals("<unknown>", ignoreCase = true) || value.equals("unknown", ignoreCase = true)) {
        "Неизвестный исполнитель"
    } else {
        value
    }
}
