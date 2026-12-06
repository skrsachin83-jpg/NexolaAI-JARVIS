package ai.nexola.jarvis

object SttLanguagePreference {
    const val DEFAULT = "hi"
    fun normalize(value: String?): String = if (value == "en") "en" else DEFAULT
}
