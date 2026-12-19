package ai.nexola.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SttResponsePolicyTest {
    @Test fun emptyTranscriptIsNeverForwarded() {
        assertFalse(SttResponsePolicy.shouldForward("ok", ""))
        assertFalse(SttResponsePolicy.shouldForward("empty", ""))
    }

    @Test fun lowConfidenceAndProviderFailureAreNeverForwarded() {
        assertFalse(SttResponsePolicy.shouldForward("low_confidence", "Jarvis"))
        assertFalse(SttResponsePolicy.shouldForward("deepgram 401", "Jarvis"))
        assertFalse(SttResponsePolicy.shouldForward("gemini_cap", "Nexula"))
    }

    @Test fun unsupportedScriptsAreNeverForwarded() {
        assertFalse(SttResponsePolicy.shouldForward("ok", "ಅಲ್ಟ್ರಾನ್"))
        assertFalse(SttResponsePolicy.shouldForward("ok", "جاروید"))
    }

    @Test fun nonEmptyHindiAndEnglishAreForwarded() {
        assertTrue(SttResponsePolicy.shouldForward("ok", "Hello Nexula"))
        assertTrue(SttResponsePolicy.shouldForward("ok", "नमस्ते Nexula"))
    }
}
