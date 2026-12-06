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
        val lang = language ?: if (avatar == Avatar.RIYA || avatar == Avatar.NEXULA) "hi" else "en"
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
        val profile = profile(avatar)
        val language = preferredLanguage(avatar, text)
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
    private val sharedPitchSlots = listOf(0.60f, 0.85f, 1.10f, 1.35f)

    fun assign(
        candidates: List<FreeVoiceCandidate>,
        manual: Map<Avatar, Pair<String, Float>> = emptyMap(),
        persisted: Map<Avatar, Pair<String, Float>> = emptyMap()
    ): Map<Avatar, FreeVoiceAssignment> {
        val usable = candidates.filter(FreeVoiceMatcher::isUsableOffline).distinctBy { it.name }
        val result = linkedMapOf<Avatar, FreeVoiceAssignment>()
        val used = linkedMapOf<String, MutableList<Pair<Avatar, Float>>>()

        fun add(avatar: Avatar, name: String, pitch: Float, warning: String? = null) {
            result[avatar] = FreeVoiceAssignment(name, pitch.coerceIn(0.65f, 1.40f), warning)
            used.getOrPut(name) { mutableListOf() }.add(avatar to pitch.coerceIn(0.60f, 1.40f))
        }

        // Hand-saved voices always win and reserve their exact voice/pitch first.
        priority.forEach { avatar ->
            manual[avatar]?.let { (name, pitch) ->
                if (usable.any { it.name == name }) add(avatar, name, pitch)
                else result[avatar] = FreeVoiceAssignment(null, null, "Saved manual voice for ${avatar.name} is unavailable.")
            }
        }
        // Keep existing automatic assignments stable across launches.
        priority.forEach { avatar ->
            if (avatar !in result) {
                val saved = persisted[avatar]
                if (saved != null && usable.any { it.name == saved.first }) add(avatar, saved.first, saved.second)
            }
        }

        priority.forEach { avatar ->
            if (avatar in result) return@forEach
            val sample = if (FreeVoiceMatcher.profile(avatar).language == "hi") "नमस्ते" else "Hello"
            val ranked = FreeVoiceMatcher.rank(usable, avatar, sample)
            val unused = ranked.firstOrNull { it.name !in used }
            if (unused != null) {
                add(avatar, unused.name, FreeVoiceMatcher.profile(avatar).pitch)
                return@forEach
            }
            val shared = ranked.firstOrNull { candidate ->
                val existing = used[candidate.name].orEmpty()
                sharedPitchSlots.any { pitch -> existing.all { kotlin.math.abs(it.second - pitch) >= 0.25f } }
            }
            if (shared != null) {
                val existing = used[shared.name].orEmpty()
                val pitch = sharedPitchSlots
                    .filter { p -> existing.all { kotlin.math.abs(it.second - p) >= 0.25f } }
                    .minByOrNull { p -> kotlin.math.abs(p - FreeVoiceMatcher.profile(avatar).pitch) }
                if (pitch != null) add(avatar, shared.name, pitch)
                else {
                    val names = (existing.map { it.first } + avatar).distinct().joinToString(", ") { it.name }
                    result[avatar] = FreeVoiceAssignment(null, null, "Voice collision: $names — no safe pitch slot.")
                }
            } else {
                val clashing = ranked.firstOrNull()?.name
                val names = (clashing?.let { used[it] }.orEmpty().map { it.first } + avatar).distinct().joinToString(", ") { it.name }
                result[avatar] = FreeVoiceAssignment(null, null, "Voice collision: $names")
            }
        }

        used.forEach { (_, group) ->
            val clashing = group.filter { a -> group.any { b -> a.first != b.first && kotlin.math.abs(a.second - b.second) < 0.25f } }
            if (clashing.isNotEmpty()) {
                val names = clashing.map { it.first }.distinct().joinToString(", ") { it.name }
                clashing.forEach { (avatar, _) ->
                    val current = result[avatar]!!
                    result[avatar] = current.copy(warning = "Voice collision: $names")
                }
            }
        }
        return result
    }
}
