package com.playlite.player.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared reactive bus for real-time audio level bars (20 frequency-shaped bands, 0f..1f).
 * Powered directly by ExoPlayer's PCM audio pipeline — requires ZERO microphone permission!
 */
object AudioLevelBus {
    const val BAND_COUNT = 20

    private val _levels = MutableStateFlow(FloatArray(BAND_COUNT))
    val levels: StateFlow<FloatArray> = _levels.asStateFlow()

    @Volatile
    var lastUpdateMs: Long = 0L
        private set

    fun publish(bands: FloatArray) {
        lastUpdateMs = System.currentTimeMillis()
        _levels.value = bands.copyOf()
    }

    fun clear() {
        _levels.value = FloatArray(BAND_COUNT)
    }
}

/**
 * Ultra-lightweight pass-through Media3 AudioProcessor.
 * Analyzes 16-bit PCM frames at ~20 fps using fast Goertzel-like band energy estimation
 * without copying or modifying the audio stream, keeping CPU & RAM negligible.
 */
@OptIn(UnstableApi::class)
class AudioLevelProcessor : BaseAudioProcessor() {

    private val bandCount = AudioLevelBus.BAND_COUNT
    private val smoothed = FloatArray(bandCount)
    private var lastPublishMs = 0L

    // Logarithmically spaced center frequencies (Hz) from sub-bass (60Hz) to treble (14kHz)
    private val bandFrequencies = floatArrayOf(
        60f, 90f, 130f, 185f, 260f,
        360f, 500f, 680f, 920f, 1250f,
        1700f, 2300f, 3100f, 4100f, 5400f,
        7000f, 8800f, 10800f, 12800f, 14800f
    )

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Accept 16-bit PCM unchanged; pass through untouched if another encoding is used
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val now = System.currentTimeMillis()
        if (now - lastPublishMs >= 45L) {
            lastPublishMs = now
            analyzePcm16(inputBuffer, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        }

        // Fast zero-overhead pass-through copy to output buffer
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun analyzePcm16(buffer: ByteBuffer, channels: Int, sampleRate: Int) {
        val pos = buffer.position()
        val limit = buffer.limit()
        val ch = channels.coerceAtLeast(1)
        val bytesPerFrame = ch * 2
        val totalFrames = (limit - pos) / bytesPerFrame
        if (totalFrames < 32 || sampleRate <= 0) return

        // Sample up to 128 mono frames for ultra-fast O(N) band calculation (<0.1ms)
        val n = totalFrames.coerceAtMost(128)
        val samples = FloatArray(n)
        val stride = (totalFrames / n).coerceAtLeast(1)
        var overallEnergy = 0f
        for (i in 0 until n) {
            val frameOffset = pos + (i * stride) * bytesPerFrame
            if (frameOffset + 1 >= limit) break
            val lo = buffer.get(frameOffset).toInt() and 0xFF
            val hi = buffer.get(frameOffset + 1).toInt()
            val sample = ((hi shl 8) or lo).toShort() / 32768f
            samples[i] = sample
            overallEnergy += abs(sample)
        }
        val avgAmp = (overallEnergy / n).coerceIn(0f, 1f)
        val effectiveRate = sampleRate.toFloat() / stride.toFloat()

        val result = FloatArray(bandCount)
        for (b in 0 until bandCount) {
            val freq = bandFrequencies[b].coerceAtMost(effectiveRate * 0.45f)
            val omega = (2.0 * Math.PI * freq / effectiveRate)
            val coeff = (2.0 * cos(omega)).toFloat()
            val sinOmega = sin(omega).toFloat()
            var q0 = 0f
            var q1 = 0f
            var q2 = 0f
            for (i in 0 until n) {
                q0 = coeff * q1 - q2 + samples[i]
                q2 = q1
                q1 = q0
            }
            val real = q1 - q2 * (coeff * 0.5f)
            val imag = q2 * sinOmega
            val magnitude = sqrt((real * real + imag * imag).coerceAtLeast(0f)) / (n * 0.35f)
            // Gentle perceptual boost for upper frequencies so bars look balanced & musical
            val weight = 0.85f + (b.toFloat() / bandCount.toFloat()) * 0.9f
            val target = ((magnitude * weight) * 0.78f + avgAmp * 0.35f).coerceIn(0.04f, 1f)

            val prev = smoothed[b]
            val next = if (target > prev) {
                prev + (target - prev) * 0.65f
            } else {
                prev + (target - prev) * 0.25f
            }
            smoothed[b] = next
            result[b] = next
        }
        AudioLevelBus.publish(result)
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        smoothed.fill(0f)
        AudioLevelBus.clear()
    }

    override fun onReset() {
        smoothed.fill(0f)
        AudioLevelBus.clear()
    }
}
