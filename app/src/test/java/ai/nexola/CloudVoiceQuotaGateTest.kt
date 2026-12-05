package ai.nexola

import ai.nexola.jarvis.Avatar as CharacterAvatar
import org.junit.Assert.*
import org.junit.Test

class CloudVoiceQuotaGateTest {
    @Test fun quota429ImmediatelySelectsOfflineVoice() {
        var now = 1_000L
        val gate = CloudVoiceQuotaGate({ now })
        gate.onQuotaReached()
        assertTrue(gate.shouldUseOffline())
        assertEquals(now + CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS, gate.blockedUntilMillis)
    }
    @Test fun expiredBlockAllowsOnlyOneProbeAndSuccessUnblocks() {
        var now = 5_000L
        val gate = CloudVoiceQuotaGate({ now })
        gate.onQuotaReached()
        now += CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS
        assertFalse(gate.shouldUseOffline())
        assertTrue(gate.shouldUseOffline())
        gate.onCloudSuccess()
        assertFalse(gate.hasBlockHistory)
        assertFalse(gate.shouldUseOffline())
    }
    @Test fun quotaProbeRestartsThirtyMinuteBlock() {
        var now = 10_000L
        val gate = CloudVoiceQuotaGate({ now })
        gate.onQuotaReached()
        now += CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS
        assertFalse(gate.shouldUseOffline())
        gate.onQuotaReached()
        assertEquals(now + CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS, gate.blockedUntilMillis)
        assertTrue(gate.shouldUseOffline())
    }
    @Test fun transientProbeFailureStartsAnotherThirtyMinuteWindow() {
        var now = 10_000L
        val gate = CloudVoiceQuotaGate({ now })
        gate.onQuotaReached()
        now += CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS
        assertFalse(gate.shouldUseOffline())
        gate.onCloudFailure()
        assertTrue(gate.shouldUseOffline())
        assertEquals(now + CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS, gate.blockedUntilMillis)
    }
    @Test fun fallbackCannotCrossAvatarLock() {
        assertTrue(AvatarVoiceRouting.canFallbackFor(Avatar.JARVIS, Avatar.JARVIS))
        assertFalse(AvatarVoiceRouting.canFallbackFor(Avatar.JARVIS, Avatar.FRIDAY))
        assertFalse(AvatarVoiceRouting.canFallbackFor(Avatar.RIYA, Avatar.NEXULA))
    }
    @Test fun deviceAlwaysUsesNexulaProfile() {
        assertEquals(Avatar.NEXULA, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.DEVICE))
        assertEquals(Avatar.NEXULA, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.NEXULA))
        assertEquals(Avatar.JARVIS, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.JARVIS))
    }
    @Test fun eachCharacterKeepsItsOwnOfflineProfile() {
        assertEquals(Avatar.JARVIS, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.JARVIS))
        assertEquals(Avatar.ULTRON, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.ULTRON))
        assertEquals(Avatar.FRIDAY, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.FRIDAY))
        assertEquals(Avatar.RIYA, AvatarVoiceRouting.voiceAvatarFor(CharacterAvatar.RIYA))
    }
    @Test fun geminiQuotaAndDailyCapUseTheSameThirtyMinuteGate() {
        assertTrue(HumanVoice.isQuotaErrorCode("GEMINI_QUOTA"))
        assertTrue(HumanVoice.isQuotaErrorCode("TTS_DAILY_CAP"))
        assertFalse(HumanVoice.isQuotaErrorCode("NETWORK_ERROR"))
        var now = 25_000L
        val gate = CloudVoiceQuotaGate({ now })
        gate.onQuotaReached()
        assertEquals(now + CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS, gate.blockedUntilMillis)
        assertTrue(gate.shouldUseOffline())
    }

    @Test fun interruptedProbeAfterProcessRestartIsBlockedAgain() {
        var now = 90_000L
        val gate = CloudVoiceQuotaGate({ now }, initialProbeInFlight = true)
        gate.recoverInterruptedProbe()
        assertFalse(gate.isProbeInFlight)
        assertEquals(now + CloudVoiceQuotaGate.DEFAULT_BLOCK_DURATION_MS, gate.blockedUntilMillis)
        assertTrue(gate.shouldUseOffline())
    }

}
