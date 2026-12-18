package ru.ptplay.app.torrent

import ru.ptplay.app.settings.PlayerSettings

data class AudioKind(val name: String, val lossless: Boolean, val rank: Int)

fun allowedKinds(settings: PlayerSettings): List<AudioKind> = buildList {
    if (settings.wantFlac) {
        add(AudioKind("flac", true, 400))
        add(AudioKind("alac", true, 380))
        add(AudioKind("wav", true, 340))
    }
    if (settings.wantApe) add(AudioKind("ape", true, 360))
    if (settings.wantM4a) {
        add(AudioKind("m4a", false, 180))
        add(AudioKind("aac", false, 160))
    }
    if (settings.wantMp3) add(AudioKind("mp3", false, 140))
}

fun kindOf(name: String, kinds: List<AudioKind>): AudioKind? {
    val lower = name.lowercase()
    return kinds.firstOrNull { lower.contains(".${it.name}") || lower.contains(it.name) }
}

fun isAudioHit(hit: JackettHit, settings: PlayerSettings): Boolean {
    val kinds = allowedKinds(settings)
    if (kinds.isEmpty()) return false
    val audioCat = hit.category.startsWith("Audio", ignoreCase = true) ||
        hit.categories.any { it in 3000..3999 }
    val kind = kindOf(hit.title, kinds)
    if (kind != null) return true
    return audioCat
}

fun scoreHit(hit: JackettHit, title: String, artist: String, settings: PlayerSettings): Int {
    val kinds = allowedKinds(settings)
    val kind = kindOf(hit.title, kinds)
    val format = kind?.rank ?: if (hit.category.contains("Lossless", true)) 300 else 80
    val prefer = if (settings.preferLossless && kind?.lossless == true) 80 else 0
    val hay = normalizeTorrent(hit.title)
    val wantTitle = normalizeTorrent(title)
    val wantArtist = normalizeTorrent(artist)
    val titleScore = when {
        wantTitle.isNotBlank() && hay.contains(wantTitle) -> 120
        wantTitle.length >= 4 && hay.contains(wantTitle.take(wantTitle.length / 2)) -> 40
        else -> 0
    }
    val artistScore = if (wantArtist.isNotBlank() && hay.contains(wantArtist)) 80 else 0
    val seeds = hit.seeders.coerceIn(0, 80)
    return format + prefer + titleScore + artistScore + seeds
}

fun pickHit(hits: List<JackettHit>, title: String, artist: String, settings: PlayerSettings): JackettHit? =
    hits.filter { isAudioHit(it, settings) && torrentLink(it).isNotBlank() }
        .maxByOrNull { scoreHit(it, title, artist, settings) }

fun torrentLink(hit: JackettHit): String {
    val magnet = hit.magnet.trim()
    if (magnet.startsWith("magnet:", ignoreCase = true)) return magnet
    val link = hit.link.trim()
    if (link.startsWith("magnet:", ignoreCase = true) || link.startsWith("http", ignoreCase = true)) return link
    return ""
}

fun pickAudioFile(files: List<TorrServerFile>, title: String, settings: PlayerSettings): TorrServerFile? {
    val kinds = allowedKinds(settings)
    val audio = files.filter { kindOf(it.path, kinds) != null }
    if (audio.isEmpty()) return null
    val want = normalizeTorrent(title)
    val named = audio.filter { want.isNotBlank() && normalizeTorrent(it.path).contains(want) }
    val pool = named.ifEmpty { audio }
    return pool.maxWithOrNull(
        compareBy<TorrServerFile> { kindOf(it.path, kinds)?.rank ?: 0 }
            .thenBy { it.length },
    )
}

fun normalizeTorrent(value: String): String =
    value.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
