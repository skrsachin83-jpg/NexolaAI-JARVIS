package ai.nexola.jarvis

import java.util.Locale

sealed class VoiceIntent {
    data class SwitchAvatar(val avatar: Avatar) : VoiceIntent()
    object Time : VoiceIntent()
    object Weather : VoiceIntent()
    object News : VoiceIntent()
    object SystemCheck : VoiceIntent()
    data class MapNavigation(val destination: String) : VoiceIntent()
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
        "(रुक जा|रुक जाओ|रुकिए|रुक|रुको|बंद हो जा|बंद हो जाओ|चले जाओ|हट जाओ|गायब हो जाओ|यहाँ से जाओ|चुप हो जाओ|चुप हो जाए|चुप रहो|चुप|खामोश|शांत हो जाओ|बोलना बंद करो|बोलना बंद|बोलना रोक दो|stop(\\s+(now|talking|speaking))?|cancel|बंद|go away|disappear|dismiss|be quiet|mute|quiet)", ci
    )
    private val endSessionWords = Regex(
        "(बातचीत बंद करो|बातचीत बंद|बात बंद करो|लाइव वॉइस बंद करो|लाइव वॉइस बंद|live voice बंद|voice बंद करो|बंद हो जा|बंद हो जाओ|बंद हो जाए|चले जाओ|हट जाओ|गायब हो जाओ|stop listening|stop voice|go away|disappear|end session|end conversation|turn off live voice)", ci
    )
    private val characterCallWords = Regex(
        "(बात करो|से बात|talk to|switch to|call|बुलाओ|बुला दो|आ जाओ|activate|summon|come here|बोलो|बोल रही हूँ|बोल रहा हूँ|i am|मैं.*(?:बोल|हूँ))", ci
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
        val candidates = text.split(Regex("\\s+")).filter { it.matches(Regex("[a-z]+")) }.flatMap { rawToken ->
            val token = normalizeLatinToken(rawToken)
            names.mapNotNull { (name, avatar) ->
                val target = normalizeLatinToken(name)
                val distance = editDistance(token, target)
                if (distance in 1..(if (target.length >= 7) 2 else 1)) avatar to distance else null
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

    private val observedAliases = mapOf(
        Avatar.NEXULA to listOf("neckla", "nexola", "nexilla", "नेक्सोला", "नेक्सिला", "ای نکلاه", "مکثولا"),
        Avatar.ULTRON to listOf("altron", "oltron", "ultran", "ऑल्ट्रॉन", "अलट्रॉन", "అల్ట్రాన్", "పల్ట్రాన్"),
        Avatar.JARVIS to listOf("jarvez", "jarviz", "jarbis", "जरविस", "جاروید", "ای جاربت", "جاربیس", "ఏ జార్బీస్"),
        Avatar.FRIDAY to listOf("fryday", "फ्राईडे", "फ्रायडे", "ప్రైడే"),
        Avatar.RIYA to listOf("reya", "रीया", "ریا", "రియా")
    )
    private val learned = linkedMapOf<Avatar, LinkedHashSet<String>>()
    private val commonWords = setOf(
        "hello", "hi", "hey", "how are you", "how are", "thank you", "thanks", "yes", "no",
        "okay", "ok", "please", "good morning", "good night", "stop", "cancel", "help",
        "नमस्ते", "हैलो", "धन्यवाद", "शुक्रिया", "हाँ", "नहीं", "ठीक है",
        "today", "tomorrow", "weather", "news", "time", "music", "play", "open",
        "search", "settings", "phone", "start", "stop", "please", "okay sir",
        "yes sir", "no sir", "hello there", "what is this", "what's up",
        "good afternoon", "good evening", "good morning sir", "good night sir",
        "आज", "कल", "मौसम", "समाचार", "समय", "संगीत", "चलाओ", "खोलो", "खोजो",
        "सेटिंग", "फोन", "शुरू", "बंद", "कृपया", "जी सर", "हाँ सर", "नहीं सर"
    )

    fun setLearnedAliases(values: Map<Avatar, List<String>>) {
        learned.clear()
        values.forEach { (avatar, aliases) -> aliases.forEach { addLearnedAlias(avatar, it) } }
    }

    fun learnedAliases(): Map<Avatar, List<String>> = learned.mapValues { it.value.toList() }

    fun removeLearnedAlias(avatar: Avatar, alias: String): Boolean {
        val removed = learned[avatar]?.remove(normalize(alias)) ?: false
        if (learned[avatar].isNullOrEmpty()) learned.remove(avatar)
        return removed
    }

    fun addLearnedAlias(avatar: Avatar, raw: String): Boolean {
        val alias = normalize(raw)
        if (alias.isBlank() || alias.length > 40 || alias.split(Regex("\\s+")).size > 3) return false
        if (!SttScriptGuard.isAllowed(alias) || Regex("[^\\p{L}\\p{M}\\s]").containsMatchIn(alias)) return false
        if (alias in commonWords || fuzzyMatches(alias).isNotEmpty()) return false
        if (Avatar.values().any { other ->
                other != avatar && (other.triggers.any { normalize(it) == alias } ||
                    observedAliases[other].orEmpty().any { normalize(it) == alias } ||
                    learned[other].orEmpty().contains(alias))
            }) return false
        if (Avatar.values().any { other ->
                other.triggers.any { normalize(it) == alias } ||
                    observedAliases[other].orEmpty().any { normalize(it) == alias }
            }) return false
        if (learned.values.sumOf { it.size } >= 20 && learned[avatar]?.contains(alias) != true) return false
        val own = learned.getOrPut(avatar) { linkedSetOf() }
        if (own.contains(alias)) return false
        own += alias
        return true
    }

    fun isLearnableCandidate(raw: String): Boolean {
        val alias = normalize(raw)
        if (alias.isBlank() || alias.length > 40 || alias.split(Regex("\\s+")).size > 3) return false
        if (!SttScriptGuard.isAllowed(alias) || Regex("[^\\p{L}\\p{M}\\s]").containsMatchIn(alias)) return false
        if (alias in commonWords) return false
        if (Avatar.values().any { avatar ->
                avatar.triggers.any { normalize(it) == alias } ||
                    observedAliases[avatar].orEmpty().any { normalize(it) == alias } ||
                    learned[avatar].orEmpty().contains(alias)
            }) return false
        return fuzzyMatches(alias).isEmpty()
    }

    private fun normalizeLatinToken(value: String): String =
        value.lowercase(Locale.ROOT).replace("x", "ks")
            .replace(Regex("(.)\\1+")) { it.groupValues[1] }

    fun route(raw: String, sessionActive: Boolean = false): VoiceIntent {
        val t = normalize(raw)
        if (t.isEmpty()) return VoiceIntent.Chat(raw.trim())

        val words = t.split(Regex("\\s+")).size
        // Stop/dismiss commands always win, even when an utterance also contains an avatar name.
        if (endSessionWords.containsMatchIn(t)) return VoiceIntent.EndSession
        if (silenceWords.containsMatchIn(t)) return VoiceIntent.Silence
        if (words <= 4 && dismissWords.containsMatchIn(t)) return VoiceIntent.Dismiss

        // Longest aliases first, then the exact spoken name / natural activation phrase.
        val matches = Avatar.values().mapNotNull { avatar ->
            val aliases = avatar.triggers + observedAliases[avatar].orEmpty() + learned[avatar].orEmpty()
            val alias = aliases.sortedByDescending { normalize(it).length }
                .firstOrNull { containsAlias(t, it) }
            if (alias == null) null else avatar to alias
        }.sortedByDescending { normalize(it.second).length }

        val navigationDestination = sequenceOf(
            Regex("""(?:मुझे|मुझको|मेरे को|मेरेको|mujhe|mujhko|mere ko|mereko)\s+(.+?)\s+(?:जाना है|jana hai|ले चलो|le chalo)""", ci),
            Regex("""(?:navigate to|directions to|take me to|route to|go to)\s+(.+)""", ci),
            Regex("""(?:रास्ता बताओ|रूट बताओ|नेविगेशन शुरू करो|rasta batao|route batao)\s+(.+)""", ci)
        ).mapNotNull { it.find(raw)?.groupValues?.getOrNull(1)?.trim() }
            .firstOrNull { it.isNotBlank() }
            ?.trimEnd(' ', '.', ',', '!', '?', '।')
        if (!navigationDestination.isNullOrBlank() && navigationDestination.length <= 120) {
            return VoiceIntent.MapNavigation(navigationDestination)
        }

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
        val fuzzy = if (words <= 3) fuzzyMatches(t) else emptySet()
        val allCandidates = (exactAvatars + fuzzy).toSet()
        val selected = allCandidates.singleOrNull()
        if (selected != null &&
            (words <= 3 || characterCallWords.containsMatchIn(t)) &&
            OrbBehaviorPolicy.canActivateFromIdle(OrbBehaviorPolicy.Trigger.CHARACTER_NAME) &&
            OrbBehaviorPolicy.canSwitchCharacter(true, explicitlyNamed = true, requested = selected)
        ) {
            return VoiceIntent.SwitchAvatar(selected)
        }

        if (system.containsMatchIn(t)) return VoiceIntent.SystemCheck
        if (weather.containsMatchIn(t)) return VoiceIntent.Weather
        if (news.containsMatchIn(t)) return VoiceIntent.News
        if (time.containsMatchIn(t)) return VoiceIntent.Time
        return VoiceIntent.Chat(raw.trim())
    }
}
