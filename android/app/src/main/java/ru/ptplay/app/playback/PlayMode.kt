package ru.ptplay.app.playback

import androidx.media3.common.Player

enum class PlayMode(val id: String, val title: String) {
    Order("order", "Все по порядку"),
    Random("random", "Случайно"),
    LoopOne("loop_one", "Зациклить одну"),
    LoopFolder("loop_folder", "Зациклить папку"),
    LoopAll("loop_all", "Зациклить всё"),
    ;

    companion object {
        fun from(id: String): PlayMode = entries.firstOrNull { it.id == id } ?: Order
    }
}

fun Player.applyPlayMode(mode: PlayMode) {
    shuffleModeEnabled = mode == PlayMode.Random
    repeatMode = when (mode) {
        PlayMode.LoopOne -> Player.REPEAT_MODE_ONE
        PlayMode.LoopFolder, PlayMode.LoopAll -> Player.REPEAT_MODE_ALL
        PlayMode.Order, PlayMode.Random -> Player.REPEAT_MODE_OFF
    }
}
