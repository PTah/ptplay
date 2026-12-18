package ru.ptplay.app.playback

import androidx.media3.common.Player

enum class PlayOrder(val id: String, val title: String) {
    Sequential("order", "По очереди"),
    Random("random", "Случайно"),
    ;

    fun next(): PlayOrder = if (this == Sequential) Random else Sequential

    companion object {
        fun from(id: String): PlayOrder = entries.firstOrNull { it.id == id } ?: Sequential
    }
}

enum class PlayScope(val id: String, val title: String) {
    All("all", "Все файлы во всех папках"),
    Folder("folder", "Только эта папка"),
    Tree("tree", "Эта папка и подпапки"),
    ;

    fun next(): PlayScope = entries[(ordinal + 1) % entries.size]

    companion object {
        fun from(id: String): PlayScope = entries.firstOrNull { it.id == id } ?: Tree
    }
}

enum class PlayRepeat(val id: String, val title: String) {
    All("all", "Зациклить все песни"),
    One("one", "Зациклить эту песню"),
    Folder("folder", "Зациклить папку"),
    ;

    fun next(): PlayRepeat = entries[(ordinal + 1) % entries.size]

    companion object {
        fun from(id: String): PlayRepeat = entries.firstOrNull { it.id == id } ?: All
    }
}

fun Player.applyPlayMode(order: PlayOrder, repeat: PlayRepeat) {
    shuffleModeEnabled = order == PlayOrder.Random
    repeatMode = if (repeat == PlayRepeat.One) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
}
