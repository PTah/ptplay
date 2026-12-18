package ru.ptplay.app.nfs

data class NfsTarget(
    val host: String,
    val export: String,
    val path: String,
) {
    fun child(name: String): NfsTarget =
        copy(path = listOf(path, name).filter { it.isNotBlank() }.joinToString("/"))

    fun parent(): NfsTarget {
        if (path.isBlank()) return this
        return copy(path = path.substringBeforeLast('/', missingDelimiterValue = ""))
    }

    fun remotePath(fileName: String? = null): String {
        val rel = listOf(path, fileName).filter { !it.isNullOrBlank() }.joinToString("/")
        return if (rel.isBlank()) "/" else "/$rel"
    }

    fun uriFor(fileName: String? = null): String {
        val exportPart = export.trim('/')
        val rel = listOf(path, fileName).filter { !it.isNullOrBlank() }.joinToString("/")
        return if (rel.isBlank()) "nfs://$host/$exportPart" else "nfs://$host/$exportPart/$rel"
    }
}

data class NfsEntry(
    val name: String,
    val directory: Boolean,
    val size: Long,
)

data class NfsTrack(
    val name: String,
    val uri: String,
)

data class NfsAccount(
    val user: String,
    val password: String,
) {
    val uid: Int
        get() = user.trim().toIntOrNull() ?: 1000
    val gid: Int
        get() = uid
}

fun parseNfs(raw: String): NfsTarget? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    value = value.replace('\\', '/')
    if (value.startsWith("nfs://", ignoreCase = true)) {
        value = value.substring(6)
    } else if (value.contains(":/") && !value.startsWith("/")) {
        value = value.replaceFirst(":/", "/")
    }
    value = value.trimStart('/')
    val parts = value.split('/').filter { it.isNotBlank() }
    if (parts.size < 2) return null
    val host = parts[0].substringAfter('@')
    val export = "/" + parts.drop(1).joinToString("/")
    if (host.isBlank() || export == "/") return null
    return NfsTarget(host = host, export = export, path = "")
}

fun isNfsUri(uri: String): Boolean = uri.startsWith("nfs://", ignoreCase = true)
