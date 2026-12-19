package ai.nexola.jarvis

object SttScriptGuard {
    fun isAllowed(text: String): Boolean = text.all { ch ->
        when (Character.UnicodeScript.of(ch.code)) {
            Character.UnicodeScript.LATIN, Character.UnicodeScript.DEVANAGARI,
            Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED -> true
            else -> !Character.isLetter(ch)
        }
    }
}
