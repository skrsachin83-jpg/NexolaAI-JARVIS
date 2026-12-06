package ai.nexola

import java.util.Locale

enum class PreferredVoiceGender { FEMALE, MALE }

data class AvatarFreeVoiceProfile(
    val gender: PreferredVoiceGender,
    val language: String,
    val pitch: Float,
    val rate: Float
)

data class FreeVoiceCandidate(
    val name: String,
    val localeTag: String,
    val features: Set<String> = emptySet(),
    val quality: Int = 0,
    val requiresNetwork: Boolean = false,
    val taggedGender: PreferredVoiceGender? = null
)

/**
 * Android's TextToSpeech.Voice has no gender property. Match only explicit
 * gender hints exposed in the voice name/features; otherwise rank by language
 * and let the avatar's pitch/rate preserve its character.
 */
object FreeVoiceMatcher {
    fun profile(avatar: Avatar, language: String? = null): AvatarFreeVoiceProfile {
        val lang = language ?: "en"
        val gender = if (avatar == Avatar.JARVIS || avatar == Avatar.ULTRON) PreferredVoiceGender.MALE else PreferredVoiceGender.FEMALE
        val values = when (avatar) {
            Avatar.JARVIS -> 0.90f to 0.92f
            Avatar.ULTRON -> 0.72f to 0.85f
            Avatar.FRIDAY -> 1.10f to 1.10f
            Avatar.RIYA -> 1.18f to 0.94f
            Avatar.NEXULA -> 1.00f to 1.02f
        }
        return AvatarFreeVoiceProfile(gender, lang, values.first.coerceIn(0.65f, 1.40f), values.second.coerceIn(0.80f, 1.20f))
    }

    fun guessGender(candidate: FreeVoiceCandidate): PreferredVoiceGender? {
        candidate.taggedGender?.let { return it }
        val value = (candidate.name + " " + candidate.features.joinToString(" ")).lowercase(Locale.ROOT)
        return when {
            Regex("smtf|female|woman|feminine").containsMatchIn(value) -> PreferredVoiceGender.FEMALE
            Regex("smtm|male|man|masculine").containsMatchIn(value) -> PreferredVoiceGender.MALE
            else -> null
        }
    }

    fun isUsableOffline(candidate: FreeVoiceCandidate): Boolean =
        !candidate.requiresNetwork && candidate.features.none {
            it.equals("notInstalled", true) || it.equals("not_installed", true)
        }

    fun preferredLanguage(avatar: Avatar, text: String): String {
        if (text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.DEVANAGARI }) return "hi"
        val latinWords = text.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        if (latinWords.isEmpty()) return FreeVoiceMatcher.profile(avatar).language
        if (latinWords.any { it in HINGLISH_HINTS }) return "hi"
        return "en"
    }

    fun rank(candidates: List<FreeVoiceCandidate>, avatar: Avatar, text: String): List<FreeVoiceCandidate> {
        val language = preferredLanguage(avatar, text)
        val profile = profile(avatar, language)
        val valid = candidates.filter(::isUsableOffline)
        val expected = profile.gender
        val genderMatches = valid.filter { guessGender(it) == null || guessGender(it) == expected }
        val pool = if (genderMatches.isNotEmpty()) genderMatches else valid
        return pool.asSequence()
            .sortedWith(
                compareByDescending<FreeVoiceCandidate> { score(it, profile, language) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
            .toList()
    }

    private fun score(candidate: FreeVoiceCandidate, profile: AvatarFreeVoiceProfile, language: String): Int {
        val locale = Locale.forLanguageTag(candidate.localeTag)
        val gender = guessGender(candidate)
        val genderScore = when (gender) {
            profile.gender -> 24
            null -> 0
            else -> -12
        }
        val languageScore = if (locale.language.equals(language, true)) 40 else 0
        val countryScore = when {
            language == "hi" && locale.country.equals("IN", true) -> 18
            language == "en" && profile.gender == PreferredVoiceGender.MALE && locale.country.equals("GB", true) -> 18
            language == "en" && profile.gender == PreferredVoiceGender.FEMALE && locale.country.equals("IE", true) -> 20
            language == "en" && profile.gender == PreferredVoiceGender.FEMALE && locale.country.equals("GB", true) -> 16
            language == "en" && locale.country.equals("IN", true) -> 10
            language == "en" && locale.country.equals("US", true) -> 6
            else -> 0
        }
        return languageScore + countryScore + genderScore + candidate.quality.coerceIn(0, 500) / 100
    }

    private val HINGLISH_HINTS = setOf(
        "aap", "apka", "apki", "hai", "hain", "ho", "hun", "hu", "haan",
        "kya", "kaise", "kaisa", "kaisi", "kyun", "kyuki", "nahi", "nahin",
        "mujhe", "mujhko", "mera", "meri", "mere", "tum", "tumhara", "tumhari",
        "main", "mai", "hum", "ham", "kar", "karo", "karein", "batao", "boliye",
        "ji", "achha", "accha", "theek", "thik", "rahi", "raha", "rahe"
    )
    private val FEMALE_HINT = Regex("(?:^|[^a-z])(?:female|woman|feminine)(?:$|[^a-z])")
    private val MALE_HINT = Regex("(?:^|[^a-z])(?:male|man|masculine)(?:$|[^a-z])")
}

data class FreeVoiceAssignment(
    val voiceName: String?,
    val pitch: Float?,
    val warning: String? = null
)

object FreeVoiceAssignmentPlanner {
    val priority = listOf(Avatar.JARVIS, Avatar.ULTRON, Avatar.FRIDAY, Avatar.RIYA, Avatar.NEXULA)

    fun assign(
        candidates: List<FreeVoiceCandidate>,
        manual: Map<Avatar, Pair<String, Float>> = emptyMap(),
        persisted: Map<Avatar, Pair<String, Float>> = emptyMap(),
        language: String = "en"
    ): Map<Avatar, FreeVoiceAssignment> {
        val usable = candidates.filter(FreeVoiceMatcher::isUsableOffline).distinctBy { it.name }
        val result = linkedMapOf<Avatar, FreeVoiceAssignment>()
        val used = linkedMapOf<String, MutableList<Pair<Avatar, Float>>>()
        val warnings = linkedMapOf<Avatar, String>()

        fun put(avatar: Avatar, name: String, pitch: Float) {
            val safePitch = pitch.coerceIn(0.65f, 1.40f)
            result[avatar] = FreeVoiceAssignment(name, safePitch)
            used.getOrPut(name) { mutableListOf() }.add(avatar to safePitch)
        }
        fun profilePitch(avatar: Avatar, shared: Boolean): Float {
            if (!shared) return FreeVoiceMatcher.profile(avatar, language).pitch
            return when (avatar) {
                Avatar.JARVIS -> 0.98f
                Avatar.ULTRON -> 0.70f
                Avatar.NEXULA -> 0.92f
                Avatar.FRIDAY -> 1.15f
                Avatar.RIYA -> 1.40f
            }
        }
        fun gender(avatar: Avatar) = FreeVoiceMatcher.profile(avatar, language).gender

        // Explicitly saved voices reserve their exact name and pitch first.
        priority.forEach { avatar ->
            manual[avatar]?.let { (name, pitch) ->
                if (usable.any { it.name == name }) put(avatar, name, pitch)
                else warnings[avatar] = "Saved offline voice for ${avatar.name} is missing; re-pick it."
            }
        }
        priority.forEach { avatar ->
            if (avatar !in result) persisted[avatar]?.let { (name, pitch) ->
                if (usable.any { it.name == name }) put(avatar, name, pitch)
            }
        }

        priority.forEach { avatar ->
            if (avatar in result) return@forEach
            val sample = if (language == "hi") "नमस्ते" else "Hello"
            val ranked = FreeVoiceMatcher.rank(usable, avatar, sample)
            val sameGender = ranked.filter { candidate ->
                FreeVoiceMatcher.guessGender(candidate)?.let { it == gender(avatar) } ?: true
            }
            val pool = if (sameGender.isNotEmpty()) sameGender else ranked
            val unused = pool.firstOrNull { it.name !in used }
            if (unused != null) {
                put(avatar, unused.name, profilePitch(avatar, false))
                if (sameGender.isEmpty()) warnings[avatar] = "इस फोन पर ${gender(avatar).name.lowercase()} offline voice नहीं मिली।"
                return@forEach
            }

            // Share only within the same gender. Apply the dedicated shared profiles
            // to every member of that voice group, while preserving hand-picked pitch.
            val shareCandidate = pool.firstOrNull { candidate ->
                used[candidate.name].orEmpty().any { gender(it.first) == gender(avatar) }
            }
            if (shareCandidate != null) {
                val group = used[shareCandidate.name].orEmpty()
                val proposed = profilePitch(avatar, true)
                if (group.all { kotlin.math.abs(it.second - proposed) >= 0.22f }) {
                    group.toList().forEach { (member, oldPitch) ->
                        if (member !in manual) {
                            val shared = profilePitch(member, true)
                            if (kotlin.math.abs(shared - proposed) >= 0.22f) {
                                used[shareCandidate.name]?.remove(member to oldPitch)
                                put(member, shareCandidate.name, shared)
                            }
                        }
                    }
                    if (used[shareCandidate.name].orEmpty().all { kotlin.math.abs(it.second - proposed) >= 0.22f }) {
                        put(avatar, shareCandidate.name, proposed)
                    } else {
                    put(avatar, shareCandidate.name, proposed)
                    warnings[avatar] = "Voice collision: ${(group.map { it.first } + avatar).distinct().joinToString { it.name }} — pitch gap 0.22 नहीं बन रहा।"
                }
                } else {
                    val names = (group.map { it.first } + avatar).distinct().joinToString { it.name }
                    warnings[avatar] = "Voice collision: $names — pitch gap 0.22 नहीं बन रहा।"
                }
            } else {
                val fallback = ranked.firstOrNull()
                if (fallback != null) {
                    val existing = used[fallback.name].orEmpty()
                    val proposed = profilePitch(avatar, true)
                    if (existing.all { kotlin.math.abs(it.second - proposed) >= 0.22f }) put(avatar, fallback.name, proposed)
                    else {
                        val names = (existing.map { it.first } + avatar).distinct().joinToString { it.name }
                        put(avatar, fallback.name, proposed)
                        warnings[avatar] = "Voice collision: $names — pitch gap 0.22 नहीं बन रहा।"
                    }
                    warnings.putIfAbsent(avatar, "इस फोन पर ${gender(avatar).name.lowercase()} offline voice नहीं मिली।")
                }
            }
        }

        used.forEach { (voiceName, group) ->
            group.forEach { (avatar, pitch) ->
                val close = group.filter { it.first != avatar && kotlin.math.abs(it.second - pitch) < 0.22f }
                if (close.isNotEmpty()) {
                    val names = (close.map { it.first } + avatar).distinct().joinToString { it.name }
                    warnings[avatar] = "Voice collision: $names — pitch gap 0.22 नहीं बन रहा।"
                }
            }
        }
        return priority.associateWith { avatar ->
            val current = result[avatar] ?: FreeVoiceAssignment(null, null, warnings[avatar] ?: "कोई offline voice pack उपलब्ध नहीं है।")
            if (warnings.containsKey(avatar)) current.copy(warning = warnings[avatar]) else current
        }
    }
}
