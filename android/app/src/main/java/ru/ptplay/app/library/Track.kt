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
