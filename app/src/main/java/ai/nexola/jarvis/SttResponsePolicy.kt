package ai.nexola.jarvis

/** Client-side final gate: only a successful, non-empty, supported-script transcript may reach /chat. */
object SttResponsePolicy {
    fun shouldForward(reason: String, text: String): Boolean =
        reason == "ok" && text.isNotBlank() && SttScriptGuard.isAllowed(text)
}
