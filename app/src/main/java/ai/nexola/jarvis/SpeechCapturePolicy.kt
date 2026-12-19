package ai.nexola.jarvis

import java.util.ArrayDeque
import kotlin.math.sqrt

/** Small, deterministic PCM helpers shared by live capture and JVM tests. */
class PcmPreRollBuffer(private val capacitySamples: Int = 6_400) {
    private val samples = ArrayDeque<Short>()

    init { require(capacitySamples > 0) }

    fun append(source: ShortArray, count: Int = source.size) {
        require(count in 0..source.size)
        for (i in 0 until count) {
            if (samples.size == capacitySamples) samples.removeFirst()
            samples.addLast(source[i])
        }
    }

    fun snapshot(): ShortArray = samples.toList().toShortArray()
    fun size(): Int = samples.size
}

object AdaptiveSpeechGate {
    const val SAMPLE_RATE = 16_000
    const val PRE_ROLL_MS = 400
    const val AMBIENT_SAMPLE_COUNT = 4_800 // first 300 ms
    const val MIN_SPEECH_MS = 250
    const val MAX_CLIP_MS = 10_000

    fun threshold(ambientRms: Double): Double = maxOf(280.0, 2.5 * ambientRms)

    fun silenceTimeoutMs(speechDurationMs: Long): Long =
        if (speechDurationMs < 2_000L) 900L else 1_300L

    fun rms(samples: ShortArray, count: Int = samples.size): Double {
        if (count <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until minOf(count, samples.size)) {
            val value = samples[i].toDouble()
            sum += value * value
        }
        return sqrt(sum / minOf(count, samples.size))
    }

    /** Count speech-like 10 ms frames in a pre-roll window without counting its ambient gaps. */
    fun activeSampleCount(samples: ShortArray, threshold: Double, frameSamples: Int = SAMPLE_RATE / 100): Int {
        require(frameSamples > 0)
        var start = 0
        var active = 0
        while (start < samples.size) {
            val end = minOf(start + frameSamples, samples.size)
            if (rmsRange(samples, start, end) >= threshold) active += end - start
            start = end
        }
        return active
    }

    private fun rmsRange(samples: ShortArray, start: Int, end: Int): Double {
        if (end <= start) return 0.0
        var sum = 0.0
        for (i in start until end) {
            val value = samples[i].toDouble()
            sum += value * value
        }
        return sqrt(sum / (end - start))
    }

    fun minimumSpeechSamples(): Int = SAMPLE_RATE * MIN_SPEECH_MS / 1_000
}
