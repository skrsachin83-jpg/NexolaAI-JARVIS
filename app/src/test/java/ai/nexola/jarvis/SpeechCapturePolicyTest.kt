package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechCapturePolicyTest {
    @Test fun preRollKeepsExactlyTheNewestFourHundredMilliseconds() {
        val ring = PcmPreRollBuffer(AdaptiveSpeechGate.SAMPLE_RATE * AdaptiveSpeechGate.PRE_ROLL_MS / 1_000)
        ring.append(ShortArray(5_000) { it.toShort() })
        ring.append(ShortArray(3_000) { (5_000 + it).toShort() })
        val kept = ring.snapshot()
        assertEquals(6_400, kept.size)
        assertEquals(1_600.toShort(), kept.first())
        assertEquals(7_999.toShort(), kept.last())
    }

    @Test fun ambientNoiseSetsAdaptiveThreshold() {
        assertEquals(280.0, AdaptiveSpeechGate.threshold(40.0), 0.0)
        assertEquals(750.0, AdaptiveSpeechGate.threshold(300.0), 0.0)
    }

    @Test fun silenceAndMinimumSpeechBoundariesAreCorrect() {
        assertEquals(900L, AdaptiveSpeechGate.silenceTimeoutMs(1_999L))
        assertEquals(1_300L, AdaptiveSpeechGate.silenceTimeoutMs(2_000L))
        assertEquals(4_000, AdaptiveSpeechGate.minimumSpeechSamples())
        assertEquals(10_000, AdaptiveSpeechGate.MAX_CLIP_MS)
    }

    @Test fun preRollSpeechDurationExcludesAmbientGaps() {
        val shortSpeech = ShortArray(16_000) { if (it < 3_200) 700 else 0 }
        val validSpeech = ShortArray(16_000) { if (it < 4_000) 700 else 0 }
        val shortActive = AdaptiveSpeechGate.activeSampleCount(shortSpeech, 280.0)
        val validActive = AdaptiveSpeechGate.activeSampleCount(validSpeech, 280.0)
        assertEquals(3_200, shortActive)
        assertTrue(shortActive < AdaptiveSpeechGate.minimumSpeechSamples())
        assertEquals(4_000, validActive)
        assertTrue(validActive >= AdaptiveSpeechGate.minimumSpeechSamples())
    }

    @Test fun rmsWorksForSyntheticPcm() {
        assertTrue(AdaptiveSpeechGate.rms(ShortArray(100) { 400 }) >= 399.0)
        assertEquals(0.0, AdaptiveSpeechGate.rms(ShortArray(100)), 0.0)
    }
}
