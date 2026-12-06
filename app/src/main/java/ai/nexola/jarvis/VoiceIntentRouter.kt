package ai.nexola.jarvis

import java.util.Locale

sealed class VoiceIntent {
    data class SwitchAvatar(val avatar: Avatar) : VoiceIntent()
    object Time : VoiceIntent()
    object Weather : VoiceIntent()
    object News : VoiceIntent()
    object SystemCheck : VoiceIntent()
    data class YouTubeSearch(val query: String) : VoiceIntent()
    data class CalendarRead(val range: CalendarReadRange) : VoiceIntent()
    object Silence : VoiceIntent()
    object EndSession : VoiceIntent()
    object Dismiss : VoiceIntent()
    data class Chat(val text: String) : VoiceIntent()
}

/** Routes Hindi, Hinglish and English commands. Avatar names are matched before generic chat. */
object VoiceIntentRouter {
    private val ci = RegexOption.IGNORE_CASE

    private val silenceWords = Regex(
        "(चुप हो जाओ|चुप हो जाए|चुप रहो|चुप|खामोश|शांत हो जाओ|बोलना बंद करो|बोलना बंद|बोलना रोक दो|stop|cancel|बंद|be quiet|mute|quiet)", ci
    )
    private val endSessionWords = Regex(
        "(बातचीत बंद करो|बातचीत बंद|बात बंद करो|लाइव वॉइस बंद करो|लाइव वॉइस बंद|live voice बंद|voice बंद करो|बंद हो जाओ|बंद हो जाए|रुक जाओ|रुको|stop listening|stop voice|end session|end conversation|turn off live voice)", ci
    )
    private val dismissWords = Regex(
        "^(बस|cancel|ठीक है|ठीक है धन्यवाद|धन्यवाद|शुक्रिया|thanks|thank you|bye|बाय|जाओ|हो गया|thats all|nothing|कुछ नहीं)$", ci
    )
    private val system = Regex(
        "(सिस्टम चेक|system check|डायग्नोस्टिक|diagnostic|बैटरी कितनी|स्टोरेज कितना|फ़ोन का हाल|फोन का हाल|फोन कैसा है|फ़ोन कैसा है)", ci
    )
    private val weather = Regex("(मौसम|weather|तापमान|temperature|बारिश होगी|कितनी गर्मी|कितनी ठंड)", ci)
    private val news = Regex("(खबर|खबरें|न्यूज़|न्यूज|news|समाचार|headlines)", ci)
    private val time = Regex("(कितने बजे|टाइम क्या|समय क्या|समय बताओ|टाइम बताओ|what('?s| is) the time|what time|आज की तारीख|आज कौन सा दिन|date today)", ci)

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun editDistance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        var prev = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val cur = IntArray(b.length + 1); cur[0] = i + 1
            for (j in b.indices) cur[j + 1] = minOf(cur[j] + 1, prev[j + 1] + 1, prev[j] + if (a[i] == b[j]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    private fun fuzzyMatches(text: String): Set<Avatar> {
        val names = mapOf("nexula" to Avatar.NEXULA, "ultron" to Avatar.ULTRON, "jarvis" to Avatar.JARVIS, "friday" to Avatar.FRIDAY, "riya" to Avatar.RIYA)
        val candidates = text.split(Regex("\\s+")).filter { it.matches(Regex("[a-z]+")) }.flatMap { token ->
            names.mapNotNull { (name, avatar) ->
                val distance = editDistance(token, name)
                if (distance in 1..(if (name.length >= 7) 2 else 1)) avatar to distance else null
            }
        }
        if (candidates.isEmpty()) return emptySet()
        val best = candidates.minOf { it.second }
        return candidates.filter { it.second == best }.map { it.first }.toSet()
    }

    private fun containsAlias(text: String, alias: String): Boolean {
        val key = normalize(alias)
        if (key.isEmpty()) return false
        // Match complete spoken names only (including Devanagari), never accidental substrings.
        return Regex("(^|\\s)" + Regex.escape(key) + "($|\\s)", ci).containsMatchIn(text)
    }

    fun route(raw: String, sessionActive: Boolean = false): VoiceIntent {
        val t = normalize(raw)
        if (t.isEmpty()) return VoiceIntent.Chat(raw.trim())

        val words = t.split(Regex("\\s+")).size
        // Longest aliases first, then the exact spoken name / natural activation phrase.
        val matches = Avatar.values().mapNotNull { avatar ->
            val alias = avatar.triggers.sortedByDescending { normalize(it).length }
                .firstOrNull { containsAlias(t, it) }
            if (alias == null) null else avatar to alias
        }.sortedByDescending { normalize(it.second).length }

        val youtubeQuery = Regex(
            """(?:youtube(?:\s+pe)?|यूट्यूब(?:\s+पर)?)\s+(.+?)\s+(?:chalao|चलाओ|search(?:\s+karo)?|खोजो|dikhao|दिखाओ|play|चलाना)""",
            ci
        ).find(raw)?.groupValues?.getOrNull(1)?.trim()
            ?: Regex("""(?:play|search|show)\s+(.+?)\s+on\s+youtube""", ci)
                .find(raw)?.groupValues?.getOrNull(1)?.trim()
        if (!youtubeQuery.isNullOrBlank()) return VoiceIntent.YouTubeSearch(youtubeQuery)

        if (Regex("(next event|अगला इवेंट|अगली मीटिंग|अगला कार्यक्रम)", ci).containsMatchIn(t)) {
            return VoiceIntent.CalendarRead(CalendarReadRange.NEXT_EVENT)
        }
        if (Regex("(कल|kal|tomorrow).*(schedule|meeting|मीटिंग|बैठक|कार्यक्रम)|(?:schedule|meeting|मीटिंग|बैठक).*(कल|kal|tomorrow)", ci).containsMatchIn(t)) {
            return VoiceIntent.CalendarRead(CalendarReadRange.TOMORROW)
        }
        if (Regex("(आज|aaj|today).*(schedule|meeting|मीटिंग|बैठक|कार्यक्रम)|(?:schedule|meeting|मीटिंग|बैठक).*(आज|aaj|today)", ci).containsMatchIn(t)) {
            return VoiceIntent.CalendarRead(CalendarReadRange.TODAY)
        }

        val exactAvatars = matches.map { it.first }.distinct()
        val fuzzy = fuzzyMatches(t)
        val selected = when {
            exactAvatars.size == 1 -> exactAvatars.single()
            exactAvatars.size > 1 -> null
            fuzzy.size == 1 -> fuzzy.single()
            else -> null
        }
        if (selected != null && sessionActive && OrbBehaviorPolicy.canSwitchCharacter(true, explicitlyNamed = true, requested = selected)) {
            return VoiceIntent.SwitchAvatar(selected)
        }

        if (endSessionWords.containsMatchIn(t)) return VoiceIntent.EndSession
        if (silenceWords.containsMatchIn(t)) return VoiceIntent.Silence
        if (words <= 4 && dismissWords.containsMatchIn(t)) return VoiceIntent.Dismiss
        if (system.containsMatchIn(t)) return VoiceIntent.SystemCheck
        if (weather.containsMatchIn(t)) return VoiceIntent.Weather
        if (news.containsMatchIn(t)) return VoiceIntent.News
        if (time.containsMatchIn(t)) return VoiceIntent.Time
        return VoiceIntent.Chat(raw.trim())
    }
}
