package ai.nexola

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice

/**
 * Same-avatar free device TTS. A user's explicitly saved+enabled offline voice
 * is preferred; otherwise a language/gender-hint matcher chooses an offline
 * voice and the avatar's pitch/rate preserve its speaking character.
 */
object OfflineAvatarSpeech {
    @Volatile private var generation = 0
    @Volatile private var activeEngine: TextToSpeech? = null

    @Synchronized
    fun stop() {
        generation++
        val engine = activeEngine
        activeEngine = null
        try { engine?.stop() } catch (_: Exception) {}
        try { engine?.shutdown() } catch (_: Exception) {}
    }

    fun speak(
        context: Context,
        avatar: Avatar,
        text: String,
        started: () -> Unit,
        completed: () -> Unit,
        failed: (String) -> Unit
    ) {
        stop()
        val token = generation
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("nexolaai", Context.MODE_PRIVATE)
        val language = FreeVoiceMatcher.preferredLanguage(avatar, text)
        val profile = FreeVoiceMatcher.profile(avatar, language)

        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            val tts = engine ?: return@TextToSpeech
            if (token != generation) { tts.shutdown(); return@TextToSpeech }
            activeEngine = tts
            if (status != TextToSpeech.SUCCESS) {
                activeEngine = null
                tts.shutdown()
                failed("Free device TTS engine शुरू नहीं हुआ।")
                return@TextToSpeech
            }

            val available = tts.voices.orEmpty().filter { voice ->
                !voice.isNetworkConnectionRequired && voice.features.orEmpty().none {
                    it.equals("notInstalled", true) || it.equals("not_installed", true)
                }
            }
            val candidates = available.map { voice ->
                FreeVoiceCandidate(
                    name = voice.name,
                    localeTag = voice.locale.toLanguageTag(),
                    features = voice.features.orEmpty(),
                    quality = voice.quality,
                    requiresNetwork = voice.isNetworkConnectionRequired,
                    taggedGender = when (prefs.getString("offline_voice_gender_${voice.name}", null)) {
                        "MALE" -> PreferredVoiceGender.MALE
                        "FEMALE" -> PreferredVoiceGender.FEMALE
                        else -> null
                    }
                )
            }
            val byName = available.associateBy { it.name }
            val manualAssignments = FreeVoiceAssignmentPlanner.priority.mapNotNull { character ->
                val langKey = "${character.name}_${language}"
                val languageName = prefs.getString("offline_voice_voice_name_$langKey", null)
                val legacyName = prefs.getString("offline_voice_voice_name_${character.name}", null)
                    ?.takeIf { byName[it]?.locale?.language.equals(language, true) }
                val name = languageName ?: legacyName
                val manuallySet = prefs.getBoolean("offline_voice_is_set_$langKey", false) ||
                    (legacyName != null && prefs.getBoolean("offline_voice_is_set_${character.name}", false))
                if (manuallySet && !name.isNullOrBlank()) {
                    character to (name to prefs.getFloat("offline_voice_pitch_$langKey", prefs.getFloat("offline_voice_pitch_${character.name}", FreeVoiceMatcher.profile(character, language).pitch)))
                } else null
            }.toMap()
            val persistedAssignments = FreeVoiceAssignmentPlanner.priority.mapNotNull { character ->
                val langKey = "${character.name}_${language}"
                val languageName = prefs.getString("offline_voice_auto_voice_name_$langKey", null)
                val legacyName = prefs.getString("offline_voice_auto_voice_name_${character.name}", null)
                    ?.takeIf { byName[it]?.locale?.language.equals(language, true) }
                val name = languageName ?: legacyName
                if (!name.isNullOrBlank()) character to (name to prefs.getFloat("offline_voice_auto_pitch_$langKey", prefs.getFloat("offline_voice_auto_pitch_${character.name}", FreeVoiceMatcher.profile(character, language).pitch)))
                else null
            }.toMap()
            val assignments = FreeVoiceAssignmentPlanner.assign(candidates, manualAssignments, persistedAssignments, language)
            val editor = prefs.edit()
            assignments.forEach { (character, assignment) ->
                if (character !in manualAssignments && assignment.voiceName != null && assignment.pitch != null) {
                    val langKey = "${character.name}_${language}"
                    editor.putString("offline_voice_auto_voice_name_$langKey", assignment.voiceName)
                    editor.putFloat("offline_voice_auto_pitch_$langKey", assignment.pitch)
                }
            }
            editor.putString(
                "offline_voice_auto_collision_warning",
                assignments.values.mapNotNull { it.warning }.distinct().joinToString("; ")
            ).apply()

            val isManual = avatar in manualAssignments
            val assignment = assignments[avatar]
            val selectedName = if (isManual) manualAssignments[avatar]?.first else assignment?.voiceName
            val selected = selectedName?.let(byName::get)
            if (selected == null || tts.setVoice(selected) == TextToSpeech.ERROR) {
                activeEngine = null
                tts.shutdown()
                val warning = assignment?.warning?.let { " $it" }.orEmpty()
                failed("इस character के लिए सुरक्षित offline voice उपलब्ध नहीं है।$warning")
                return@TextToSpeech
            }

            val langKey = "${avatar.name}_${language}"
            val pitch = if (isManual) prefs.getFloat("offline_voice_pitch_$langKey", prefs.getFloat("offline_voice_pitch_${avatar.name}", profile.pitch)).coerceIn(0.65f, 1.40f) else (assignment?.pitch ?: profile.pitch).coerceIn(0.65f, 1.40f)
            val sharedRate = when (avatar) {
                Avatar.JARVIS -> 0.95f
                Avatar.ULTRON -> 0.85f
                Avatar.NEXULA -> 1.00f
                Avatar.FRIDAY -> 1.12f
                Avatar.RIYA -> 0.92f
            }
            val isShared = assignment?.warning?.contains("Shared offline voice") == true ||
                assignment?.warning?.contains("Voice collision") == true
            val rate = (if (isManual) prefs.getFloat("offline_voice_rate_$langKey", prefs.getFloat("offline_voice_rate_${avatar.name}", profile.rate))
                else if (isShared) sharedRate else profile.rate).coerceIn(0.80f, 1.20f)
            tts.setPitch(pitch)
            tts.setSpeechRate(rate)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (token == generation) started()
                }
                override fun onDone(utteranceId: String?) {
                    if (token == generation) {
                        activeEngine = null
                        tts.shutdown()
                        completed()
                    }
                }
                @Deprecated("Deprecated by Android")
                override fun onError(utteranceId: String?) {
                    if (token == generation) {
                        activeEngine = null
                        tts.shutdown()
                        failed("Free device TTS playback failed.")
                    }
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (token == generation) {
                        activeEngine = null
                        tts.shutdown()
                        failed("Free device TTS playback failed ($errorCode).")
                    }
                }
            })
            val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "free_${avatar.name}_${System.nanoTime()}")
            if (result == TextToSpeech.ERROR) {
                activeEngine = null
                tts.shutdown()
                failed("Free device TTS playback शुरू नहीं हो सका।")
            }
        }
    }
}
