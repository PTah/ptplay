package ru.ptplay.app.smb

data class SmbTarget(
    val host: String,
    val share: String,
    val path: String,
) {
    fun child(name: String): SmbTarget =
        copy(path = listOf(path, name).filter { it.isNotBlank() }.joinToString("/"))

    fun parent(): SmbTarget {
        if (path.isBlank()) return this
        val parent = path.substringBeforeLast('/', missingDelimiterValue = "")
        return copy(path = parent)
    }

    fun uriFor(fileName: String? = null): String {
        val rel = listOf(path, fileName).filter { !it.isNullOrBlank() }.joinToString("/")
        return if (rel.isBlank()) "smb://$host/$share" else "smb://$host/$share/$rel"
    }
}

fun parseSmb(raw: String): SmbTarget? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    value = value.replace('\\', '/')
    value = value.removePrefix("smb:").removePrefix("SMB:")
    value = value.trimStart('/')
    val parts = value.split('/').filter { it.isNotBlank() }
    if (parts.size < 2) return null
    val host = parts[0].substringAfter('@')
    val share = parts[1]
    val path = parts.drop(2).joinToString("/")
    if (host.isBlank() || share.isBlank()) return null
    return SmbTarget(host = host, share = share, path = path)
}

fun isAudioName(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in AUDIO_EXT
}

private val AUDIO_EXT = setOf(
    "mp3", "flac", "wav", "wave", "m4a", "aac", "ogg", "oga", "opus",
    "wma", "ape", "wv", "aiff", "aif", "alac", "dsf", "dff", "mp2",
)
