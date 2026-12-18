package ru.ptplay.app.eq

import kotlin.math.sqrt

enum class EqLayout(val bands: Int, val frequencies: FloatArray) {
    Ten(
        10,
        floatArrayOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f),
    ),
    Twelve(
        12,
        floatArrayOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 6300f, 8000f, 12500f, 16000f),
    ),
    Twenty(
        20,
        floatArrayOf(
            32f, 44f, 61f, 85f, 118f, 164f, 227f, 315f, 438f, 607f,
            843f, 1170f, 1624f, 2254f, 3128f, 4342f, 6026f, 8363f, 11608f, 16110f,
        ),
    );

    fun q(index: Int): Float {
        val freq = frequencies[index]
        val prev = if (index == 0) freq * freq / frequencies[1] else frequencies[index - 1]
        val next = if (index == frequencies.lastIndex) freq * freq / frequencies[index - 1] else frequencies[index + 1]
        val low = sqrt(prev * freq)
        val high = sqrt(freq * next)
        return (freq / (high - low)).coerceIn(0.7f, 6f)
    }

    companion object {
        fun fromBands(bands: Int): EqLayout = entries.firstOrNull { it.bands == bands } ?: Ten
    }
}

fun parseGains(raw: String, layout: EqLayout): FloatArray {
    val parsed = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
    return FloatArray(layout.bands) { index -> parsed.getOrElse(index) { 0f }.coerceIn(-12f, 12f) }
}

fun formatGains(gains: FloatArray): String = gains.joinToString(",") { "%.1f".format(java.util.Locale.US, it) }

fun remapGains(from: EqLayout, gains: FloatArray, to: EqLayout): FloatArray {
    if (from == to && gains.size == to.bands) return gains.copyOf()
    return FloatArray(to.bands) { index ->
        val freq = to.frequencies[index]
        val nearest = from.frequencies.indices.minBy { kotlin.math.abs(from.frequencies[it] - freq) }
        gains.getOrElse(nearest) { 0f }
    }
}

fun presetGains(name: String, layout: EqLayout): FloatArray {
    val ten = when (name) {
        "bass" -> floatArrayOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, -1f, -1f)
        "vocal" -> floatArrayOf(-2f, -1f, 0f, 2f, 4f, 4f, 3f, 1f, 0f, -1f)
        "treble" -> floatArrayOf(-1f, -1f, 0f, 0f, 0f, 1f, 2f, 3f, 5f, 6f)
        else -> FloatArray(10)
    }
    return if (layout == EqLayout.Ten) ten else remapGains(EqLayout.Ten, ten, layout)
}
