package ru.ptplay.app.torrent

import ru.ptplay.app.catalog.CatalogTrack
import ru.ptplay.app.settings.PlayerSettings
import java.io.IOException

class RemoteResolver(
    private val jackett: JackettClient = JackettClient(),
    private val torr: TorrServerClient = TorrServerClient(),
) {
    fun resolve(settings: PlayerSettings, item: CatalogTrack): TorrServerStream {
        if (!settings.allowRemoteResolve) {
            throw IOException("Поиск вне библиотеки выключен")
        }
        val query = listOf(item.artist, item.title).filter { it.isNotBlank() }.joinToString(" ")
        val hits = jackett.search(settings, query)
        val hit = pickHit(hits, item.title, item.artist, settings)
            ?: throw IOException("Индексатор не нашёл подходящую аудиораздачу")
        return torr.openTrack(settings, torrentLink(hit), item.title)
    }
}
