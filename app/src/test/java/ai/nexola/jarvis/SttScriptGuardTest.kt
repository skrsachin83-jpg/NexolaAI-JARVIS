package ai.nexola.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SttScriptGuardTest {
    @Test fun latinAndDevanagariPass() {
        assertTrue(SttScriptGuard.isAllowed("Hello Nexula"))
        assertTrue(SttScriptGuard.isAllowed("नमस्ते Nexula, कैसे हैं?"))
    }
    @Test fun unsupportedScriptsFail() {
        assertFalse(SttScriptGuard.isAllowed("جاروید"))
        assertFalse(SttScriptGuard.isAllowed("అల్ట్రాన్"))
        assertFalse(SttScriptGuard.isAllowed("ಕನ್ನಡ"))
        assertFalse(SttScriptGuard.isAllowed("বাংলা"))
    }
}
