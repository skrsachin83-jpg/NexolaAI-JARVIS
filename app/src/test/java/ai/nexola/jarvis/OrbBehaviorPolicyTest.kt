package ai.nexola.jarvis

import org.junit.Assert.*
import org.junit.Test

class OrbBehaviorPolicyTest {
    @Test fun idleDrawsNothing() {
        assertFalse(OrbBehaviorPolicy.shouldDraw(OrbState.IDLE))
        assertTrue(OrbBehaviorPolicy.shouldDraw(OrbState.LISTENING))
        assertTrue(OrbBehaviorPolicy.shouldDraw(OrbState.THINKING))
        assertTrue(OrbBehaviorPolicy.shouldDraw(OrbState.SPEAKING))
    }

    @Test fun onlyWhitelistedTriggersCanActivateFromIdle() {
        assertTrue(OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.NEXULA_WAKE_WORD))
        assertTrue(OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.IN_APP_MIC))
        assertTrue(OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.CHARACTER_NAME))
        assertFalse(OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.SHAKE))
        assertFalse(OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.SHAKE, shakeEnabled = true))
        assertTrue(OrbBehaviorPolicy.isExactWakeWord("Nexula"))
        assertFalse(OrbBehaviorPolicy.isExactWakeWord("Jarvis"))
        assertFalse(OrbBehaviorPolicy.isExactWakeWord("Nexula please"))
    }

    @Test fun characterSwitchRequiresAnExplicitNameDuringSession() {
        assertFalse(OrbBehaviorPolicy.canSwitchCharacter(false, true, Avatar.JARVIS))
        assertFalse(OrbBehaviorPolicy.canSwitchCharacter(true, false, Avatar.JARVIS))
        assertTrue(OrbBehaviorPolicy.canSwitchCharacter(true, true, Avatar.JARVIS))
        assertFalse(OrbBehaviorPolicy.canSwitchCharacter(true, true, Avatar.DEVICE))
    }

    @Test fun hideDeadlineIs2000MsAndNewCallCancelsIt() {
        val idleAt = 10_000L
        assertEquals(12_000L, OrbBehaviorPolicy.hideAt(idleAt))
        assertFalse(OrbBehaviorPolicy.shouldHide(11_999L, idleAt, true))
        assertTrue(OrbBehaviorPolicy.shouldHide(12_000L, idleAt, true))
        assertFalse(OrbBehaviorPolicy.shouldHide(12_000L, idleAt, false))
    }

    @Test fun newCommandInterruptsOnlySpeakingState() {
        assertTrue(OrbBehaviorPolicy.shouldInterrupt(OrbState.SPEAKING, true))
        assertFalse(OrbBehaviorPolicy.shouldInterrupt(OrbState.LISTENING, true))
        assertFalse(OrbBehaviorPolicy.shouldInterrupt(OrbState.SPEAKING, false))
    }

    @Test fun voiceOrderIsCloudThenSameCharacterOfflineThenSilent() {
        assertEquals(OrbBehaviorPolicy.VoiceRoute.CLOUD, OrbBehaviorPolicy.voiceRoute(true, true))
        assertEquals(OrbBehaviorPolicy.VoiceRoute.OFFLINE, OrbBehaviorPolicy.voiceRoute(false, true))
        assertEquals(OrbBehaviorPolicy.VoiceRoute.SILENT, OrbBehaviorPolicy.voiceRoute(false, false))
    }

    @Test fun sensitiveActionsNeedUnlockedDeviceAndConfirmation() {
        assertFalse(OrbBehaviorPolicy.mayRunSensitivePhoneAction(true, true))
        assertFalse(OrbBehaviorPolicy.mayRunSensitivePhoneAction(false, false))
        assertTrue(OrbBehaviorPolicy.mayRunSensitivePhoneAction(false, true))
    }
}
