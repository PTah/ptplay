package ru.ptplay.app.eq

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.tanh

data class EqSnapshot(
    val enabled: Boolean,
    val layout: EqLayout,
    val gains: FloatArray,
    val preampDb: Float,
    val version: Int,
)

@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var snapshot = EqSnapshot(false, EqLayout.Ten, FloatArray(10), 0f, 0)

    private var appliedVersion = -1
    private var filters: Array<Array<Biquad>> = emptyArray()
    private var active = BooleanArray(0)
    private var preamp = 1.0

    fun publish(next: EqSnapshot) {
        snapshot = next
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        val supported = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_FLOAT ||
            encoding == C.ENCODING_PCM_24BIT ||
            encoding == C.ENCODING_PCM_32BIT
        if (!supported || inputAudioFormat.channelCount !in 1..8) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        appliedVersion = -1
        return inputAudioFormat
    }

    override fun isActive(): Boolean = true

    override fun queueInput(inputBuffer: ByteBuffer) {
        val format = inputAudioFormat
        val current = snapshot
        if (current.version != appliedVersion) rebuild(current, format.sampleRate, format.channelCount)
        // Копия до replaceOutputBuffer: входной буфер конвейера может совпасть с выходным.
        val input = ByteBuffer.allocate(inputBuffer.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        val source = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        input.put(source)
        input.flip()
        inputBuffer.position(inputBuffer.limit())
        val out = replaceOutputBuffer(input.remaining())
        out.order(ByteOrder.LITTLE_ENDIAN)
        if (!current.enabled) {
            out.put(input)
            out.flip()
            return
        }
        val channels = format.channelCount
        when (format.encoding) {
            C.ENCODING_PCM_16BIT -> process16(input, out, channels)
            C.ENCODING_PCM_FLOAT -> processFloat(input, out, channels)
            C.ENCODING_PCM_24BIT -> process24(input, out, channels)
            C.ENCODING_PCM_32BIT -> process32(input, out, channels)
        }
        out.flip()
    }

    override fun onFlush() {
        filters.forEach { channel -> channel.forEach { it.reset() } }
    }

    override fun onReset() {
        filters = emptyArray()
        appliedVersion = -1
    }

    private fun rebuild(current: EqSnapshot, sampleRate: Int, channels: Int) {
        val layout = current.layout
        filters = Array(channels) { Array(layout.bands) { Biquad() } }
        active = BooleanArray(layout.bands)
        var headroom = 0f
        for (band in 0 until layout.bands) {
            val gain = current.gains.getOrElse(band) { 0f }
            val freq = layout.frequencies[band]
            active[band] = abs(gain) > 0.05f && freq < sampleRate * 0.45f
            headroom = maxOf(headroom, gain)
            if (!active[band]) continue
            val q = layout.q(band)
            for (channel in 0 until channels) {
                filters[channel][band].peaking(sampleRate, freq, q, gain)
            }
        }
        val auto = if (headroom > 0f) -headroom else 0f
        preamp = 10.0.pow(((auto + current.preampDb) / 20.0))
        appliedVersion = current.version
    }

    private fun process16(input: ByteBuffer, out: ByteBuffer, channels: Int) {
        while (input.remaining() >= 2 * channels) {
            for (channel in 0 until channels) {
                val sample = input.short / 32768.0
                out.putShort((shape(sample, channel) * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
    }

    private fun processFloat(input: ByteBuffer, out: ByteBuffer, channels: Int) {
        while (input.remaining() >= 4 * channels) {
            for (channel in 0 until channels) {
                out.putFloat(shape(input.float.toDouble(), channel).toFloat())
            }
        }
    }

    private fun process24(input: ByteBuffer, out: ByteBuffer, channels: Int) {
        while (input.remaining() >= 3 * channels) {
            for (channel in 0 until channels) {
                val b0 = input.get().toInt() and 0xFF
                val b1 = input.get().toInt() and 0xFF
                val b2 = input.get().toInt()
                var packed = b0 or (b1 shl 8) or (b2 shl 16)
                if (packed and 0x800000 != 0) packed = packed or -0x1000000
                val shaped = (shape(packed / 8388608.0, channel) * 8388607.0).toInt().coerceIn(-8388608, 8388607)
                out.put((shaped and 0xFF).toByte())
                out.put((shaped shr 8 and 0xFF).toByte())
                out.put((shaped shr 16 and 0xFF).toByte())
            }
        }
    }

    private fun process32(input: ByteBuffer, out: ByteBuffer, channels: Int) {
        while (input.remaining() >= 4 * channels) {
            for (channel in 0 until channels) {
                val shaped = shape(input.int / 2147483648.0, channel)
                out.putInt((shaped * 2147483647.0).toInt())
            }
        }
    }

    private fun shape(sample: Double, channel: Int): Double {
        var value = sample * preamp
        val bank = filters.getOrNull(channel) ?: return clip(value)
        for (band in bank.indices) {
            if (active[band]) value = bank[band].process(value)
        }
        return clip(value)
    }

    private fun clip(value: Double): Double {
        val magnitude = abs(value)
        if (magnitude <= 0.98) return value
        val limited = 0.98 + 0.02 * tanh((magnitude - 0.98) / 0.02)
        return sign(value) * limited.coerceAtMost(1.0)
    }
}

object EqualizerHub {
    val processor = EqualizerAudioProcessor()
    private var version = 0

    @Synchronized
    fun apply(enabled: Boolean, layout: EqLayout, gains: FloatArray, preampDb: Float) {
        version += 1
        processor.publish(
            EqSnapshot(
                enabled = enabled,
                layout = layout,
                gains = gains.copyOf(),
                preampDb = preampDb.coerceIn(-12f, 6f),
                version = version,
            ),
        )
    }
}
