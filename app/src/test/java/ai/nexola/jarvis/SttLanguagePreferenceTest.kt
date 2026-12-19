package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class SttLanguagePreferenceTest {
    @Test fun defaultIsHindiAndOnlyEnglishIsOptIn() {
        assertEquals("hi", SttLanguagePreference.DEFAULT)
        assertEquals("hi", SttLanguagePreference.normalize(null))
        assertEquals("hi", SttLanguagePreference.normalize("other"))
        assertEquals("en", SttLanguagePreference.normalize("en"))
    }
}
