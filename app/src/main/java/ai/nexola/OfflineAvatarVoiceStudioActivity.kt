package ai.nexola

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.Gravity
import android.widget.*
import java.util.Locale

/**
 * Explicit, per-avatar offline voice assignment. No gender inference and no
 * default voice playback: every preview first selects a concrete offline Voice.
 */
class OfflineAvatarVoiceStudioActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var engine: TextToSpeech
    private lateinit var avatarPicker: Spinner
    private lateinit var languagePicker: Spinner
    private lateinit var target: TextView
    private lateinit var styleProfile: TextView
    private lateinit var voiceName: TextView
    private lateinit var pitchValue: TextView
    private lateinit var rateValue: TextView
    private lateinit var pitch: SeekBar
    private lateinit var rate: SeekBar
    private lateinit var save: Button
    private lateinit var offlineSwitch: Switch
    private lateinit var bodyContainer: LinearLayout
    private lateinit var voiceCheckButton: Button
    private lateinit var offlineTestButton: Button
    private lateinit var offlineTestResults: TextView
    private lateinit var missingPackCard: LinearLayout
    private var collisionCard: LinearLayout? = null
    private val avatars = listOf("JARVIS", "ULTRON", "FRIDAY", "RIYA", "NEXULA")
    private var currentAvatar = "JARVIS"
    private var currentLanguage = "en"
    private var voices: List<Voice> = emptyList()
    private var voiceIndex = -1
    private var ready = false
    private var updating = false
    private val prefs by lazy { getSharedPreferences("nexolaai", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        engine = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            runOnUiThread { toast("इस फोन का offline Text-to-Speech engine शुरू नहीं हुआ।") }
            return
        }
        ready = true
        loadAvatar(currentAvatar)
        showMissingVoicePackCard()
        voiceCheckButton.visibility = if (prefs.getBoolean("offline_voice_voice_check_done", false)) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(20))
            setBackgroundColor(0xFF0B0B10.toInt())
        }
        val scroll = ScrollView(this)
        bodyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val body = bodyContainer
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        body.addView(label("OFFLINE VOICE STUDIO", 22f, 0xFFFFD36A.toInt(), true))
        body.addView(label("हर किरदार की offline आवाज़ चुनें। Gender पहचान केवल सुझाव है; Voice Check टैग अंतिम होगा।", 13f))
                body.addView(label("किरदार चुनें", 14f, 0xFFFFD36A.toInt(), true))
        avatarPicker = Spinner(this)
        avatarPicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, avatars)
        body.addView(avatarPicker)
        body.addView(label("भाषा चुनें", 13f, 0xFFFFD36A.toInt(), true))
        languagePicker = Spinner(this)
        languagePicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("English", "Hindi"))
        body.addView(languagePicker)
        target = label("", 14f, 0xFFFFFFFF.toInt(), true)
        body.addView(target)
        body.addView(label("Character speaking style / TTS पहचान", 13f, 0xFFFFD36A.toInt(), true))
        styleProfile = label("", 12f, 0xFFD5D5DD.toInt())
        body.addView(styleProfile)
        body.addView(label("उपलब्ध offline आवाज़", 13f, 0xFFFFD36A.toInt(), true))
        voiceName = label("आवाज़ें लोड हो रही हैं…", 13f)
        body.addView(voiceName)
        val next = button("Re-pick / अगली आवाज़")
        body.addView(next)
        val preview = button("Preview")
        body.addView(preview)
        val reset = button("Reset to profile")
        body.addView(reset)
        voiceCheckButton = button("Voice Check — पहली बार सेटअप")
        body.addView(voiceCheckButton)
        offlineTestButton = button("Offline test — पाँचों किरदार")
        body.addView(offlineTestButton)
        offlineTestResults = label("Offline test का परिणाम यहाँ दिखेगा।", 12f)
        body.addView(offlineTestResults)
        body.addView(label("AI chat replies के लिए Internet चाहिए; local phone commands airplane mode में भी चल सकते हैं।", 12f, 0xFFFFD36A.toInt(), true))
        body.addView(label("Pitch", 13f, 0xFFFFD36A.toInt(), true))
        pitchValue = label("1.00", 12f)
        body.addView(pitchValue)
        pitch = SeekBar(this).apply { max = 37; progress = 18 }
        body.addView(pitch)
        body.addView(label("Rate", 13f, 0xFFFFD36A.toInt(), true))
        rateValue = label("1.00", 12f)
        body.addView(rateValue)
        rate = SeekBar(this).apply { max = 20; progress = 10 }
        body.addView(rate)
        save = button("ये रखो")
        body.addView(save)
        offlineSwitch = Switch(this).apply {
            text = "Manual Offline Override: हमेशा Offline आवाज़ इस्तेमाल करें"
            setTextColor(0xFFFFFFFF.toInt())
            isEnabled = true
        }
        body.addView(offlineSwitch)
        body.addView(label("OFF = Auto: पहले Voice Studio, असफल होने पर सेव की हुई Offline आवाज़। ON = Manual Offline Override: इस किरदार के लिए हमेशा Offline आवाज़।", 11f))
        setContentView(root)

        avatarPicker.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (!updating) {
                    currentAvatar = avatars[position]
                    currentLanguage = specFor(currentAvatar).language
                    updating = true
                    languagePicker.setSelection(if (currentLanguage == "hi") 1 else 0)
                    updating = false
                    if (ready) loadAvatar(currentAvatar)
                }
            }
        }
        languagePicker.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (!updating) {
                    currentLanguage = if (position == 1) "hi" else "en"
                    if (ready) loadAvatar(currentAvatar)
                }
            }
        }
        next.setOnClickListener { previewNextVoice() }
        preview.setOnClickListener { previewSelectedVoice() }
        reset.setOnClickListener { resetProfile() }
        voiceCheckButton.setOnClickListener { runVoiceCheck() }
        offlineTestButton.setOnClickListener { runOfflineTest() }
        pitch.setOnSeekBarChangeListener(sliderListener(0.65f, 37) { value ->
            pitchValue.text = "%.2f".format(Locale.US, value)
        })
        rate.setOnSeekBarChangeListener(sliderListener(0.80f, 20) { value ->
            rateValue.text = "%.2f".format(Locale.US, value)
        })
        save.setOnClickListener { saveVoice() }
        offlineSwitch.setOnCheckedChangeListener { _, enabled ->
            if (!updating) {
                if (!hasSavedProfile(currentAvatar)) {
                    updating = true; offlineSwitch.isChecked = false; updating = false
                    toast("पहले इस किरदार की आवाज़ सेव करें।")
                } else {
                    prefs.edit().putBoolean(key("offline_enabled"), enabled).apply()
                }
            }
        }
    }

    private fun showMissingVoicePackCard() {
        if (!::bodyContainer.isInitialized || !::engine.isInitialized) return
        val installed = engine.voices.orEmpty().filter { voice ->
            !voice.isNetworkConnectionRequired && voice.features.orEmpty().none {
                it.equals("notInstalled", true) || it.equals("not_installed", true)
            }
        }
        val missing = listOf("Hindi" to "hi", "English" to "en").filter { (_, code) ->
            installed.none { it.locale.language.equals(code, true) }
        }
        if (missing.isEmpty()) return
        missingPackCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFF3A2525.toInt())
        }
        missingPackCard.addView(label("Wifi par ek baar offline awaaz download karein", 14f, 0xFFFFD36A.toInt(), true))
        missingPackCard.addView(label("Missing language packs: ${missing.joinToString(", ") { it.first }}", 12f))
        val install = button("Offline voice pack डाउनलोड करें")
        missingPackCard.addView(install)
        bodyContainer.addView(missingPackCard, 2)
        install.setOnClickListener {
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (_: Exception) {
                try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
        }
    }

    private fun runVoiceCheck() {
        if (!ready) return
        val candidates = engine.voices.orEmpty().filter { voice ->
            !voice.isNetworkConnectionRequired && voice.features.orEmpty().none {
                it.equals("notInstalled", true) || it.equals("not_installed", true)
            }
        }.sortedBy { it.name }
        if (candidates.isEmpty()) { toast("कोई installed offline voice नहीं मिली।"); return }
        var index = 0
        fun nextVoice() {
            if (index >= candidates.size) {
                prefs.edit().putBoolean("offline_voice_voice_check_done", true).apply()
                voiceCheckButton.visibility = android.view.View.GONE
                toast("Voice Check पूरा हुआ। आपके tags अब guesses से ऊपर हैं।")
                loadAvatar(currentAvatar)
                return
            }
            val voice = candidates[index]
            if (engine.setVoice(voice) == TextToSpeech.ERROR) {
                index++; nextVoice(); return
            }
            engine.setPitch(1.0f); engine.setSpeechRate(1.0f)
            val sample = if (voice.locale.language == "hi") "नमस्ते, यह आवाज़ कैसी लगती है?" else "Hello, this is a voice sample."
            engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "voice_check_${index}")
            AlertDialog.Builder(this)
                .setTitle("Voice Check ${index + 1}/${candidates.size}")
                .setMessage("${voice.name}\n${voice.locale.toLanguageTag()}\nअपनी सुनने की जाँच के अनुसार टैग चुनें।")
                .setPositiveButton("Male") { _, _ ->
                    prefs.edit().putString("offline_voice_gender_${voice.name}", "MALE").apply()
                    index++; nextVoice()
                }
                .setNegativeButton("Female") { _, _ ->
                    prefs.edit().putString("offline_voice_gender_${voice.name}", "FEMALE").apply()
                    index++; nextVoice()
                }
                .setNeutralButton("Skip") { _, _ -> index++; nextVoice() }
                .setOnCancelListener { engine.stop() }
                .show()
        }
        nextVoice()
    }

    private fun runOfflineTest() {
        if (!ready) return
        val allVoices = engine.voices.orEmpty().filter { voice ->
            !voice.isNetworkConnectionRequired && voice.features.orEmpty().none {
                it.equals("notInstalled", true) || it.equals("not_installed", true)
            }
        }
        val candidates = allVoices.map { voice ->
            val tag = when (prefs.getString("offline_voice_gender_${voice.name}", null)) {
                "MALE" -> PreferredVoiceGender.MALE
                "FEMALE" -> PreferredVoiceGender.FEMALE
                else -> null
            }
            FreeVoiceCandidate(voice.name, voice.locale.toLanguageTag(), voice.features.orEmpty(), voice.quality, voice.isNetworkConnectionRequired, tag)
        }
        if (candidates.isEmpty()) { offlineTestResults.text = "FAIL: कोई installed offline voice नहीं।"; return }
        val resultByLanguage = mutableMapOf<String, Map<Avatar, FreeVoiceAssignment>>()
        val results = mutableListOf<String>()
        val order = FreeVoiceAssignmentPlanner.priority
        offlineTestResults.text = "Offline test चल रहा है…"
        fun runAt(index: Int) {
            if (index >= order.size) {
                offlineTestResults.text = results.joinToString("\n")
                return
            }
            val avatar = order[index]
            val language = if (avatar == Avatar.RIYA || avatar == Avatar.NEXULA) "hi" else "en"
            val langKey = "${avatar.name}_${language}"
            val languageManualName = prefs.getString("offline_voice_voice_name_$langKey", null)
            val legacyManualName = prefs.getString("offline_voice_voice_name_${avatar.name}", null)
                ?.takeIf { allVoices.firstOrNull { voice -> voice.name == it }?.locale?.language.equals(language, true) }
            val manualName = languageManualName ?: legacyManualName
            val languageManualPitch = prefs.getFloat("offline_voice_pitch_$langKey", prefs.getFloat("offline_voice_pitch_${avatar.name}", FreeVoiceMatcher.profile(avatar, language).pitch))
            val manualForLanguage = FreeVoiceAssignmentPlanner.priority.mapNotNull { character ->
                val characterKey = "${character.name}_${language}"
                val selectedName = prefs.getString("offline_voice_voice_name_$characterKey", null)
                    ?: prefs.getString("offline_voice_voice_name_${character.name}", null)
                        ?.takeIf { allVoices.firstOrNull { voice -> voice.name == it }?.locale?.language.equals(language, true) }
                val isSaved = prefs.getBoolean("offline_voice_is_set_$characterKey", false) ||
                    (selectedName != null && prefs.getBoolean("offline_voice_is_set_${character.name}", false))
                if (isSaved && !selectedName.isNullOrBlank()) {
                    character to (selectedName to prefs.getFloat("offline_voice_pitch_$characterKey", prefs.getFloat("offline_voice_pitch_${character.name}", FreeVoiceMatcher.profile(character, language).pitch)))
                } else null
            }.toMap()
            val assignment = resultByLanguage.getOrPut(language) {
                FreeVoiceAssignmentPlanner.assign(candidates, manualForLanguage, language = language)
            }[avatar]
            val name = manualName ?: assignment?.voiceName
            val voice = allVoices.firstOrNull { it.name == name }
            if (voice == null || engine.setVoice(voice) == TextToSpeech.ERROR) {
                results.add("${avatar.name}: FAIL — offline voice नहीं मिली")
                runAt(index + 1)
                return
            }
            val pitchValue = if (manualName != null) languageManualPitch else (assignment?.pitch ?: FreeVoiceMatcher.profile(avatar, language).pitch)
            val rateValue = prefs.getFloat("offline_voice_rate_$langKey", prefs.getFloat("offline_voice_rate_${avatar.name}", FreeVoiceMatcher.profile(avatar, language).rate)).coerceIn(0.80f, 1.20f)
            engine.setPitch(pitchValue.coerceIn(0.65f, 1.40f))
            engine.setSpeechRate(rateValue)
            val utterance = "offline_test_${avatar.name}_${System.nanoTime()}"
            engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    runOnUiThread { results.add("${avatar.name}: PASS • ${voice.name}"); runAt(index + 1) }
                }
                @Deprecated("Deprecated by Android")
                override fun onError(id: String?) {
                    runOnUiThread { results.add("${avatar.name}: FAIL • playback error"); runAt(index + 1) }
                }
                override fun onError(id: String?, errorCode: Int) {
                    runOnUiThread { results.add("${avatar.name}: FAIL • TTS $errorCode"); runAt(index + 1) }
                }
            })
            val sample = if (language == "hi") "नमस्ते, मैं ${avatar.name.lowercase()} हूँ।" else sampleFor(avatar.name)
            val spoken = engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, utterance)
            if (spoken == TextToSpeech.ERROR) {
                results.add("${avatar.name}: FAIL • speak rejected")
                runAt(index + 1)
            }
        }
        runAt(0)
    }

    @Suppress("unused")
    private fun showMissingVoiceCard(body: LinearLayout) {
        if (prefs.getBoolean("offline_voice_missing_card_dismissed", false)) return
        val missing = avatars.filterNot { hasSavedProfile(it) }
        if (missing.isEmpty()) return
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(0xFF20202A.toInt()) }
        card.addView(label("OFFLINE VOICE SETUP NEEDED", 13f, 0xFFFFD36A.toInt(), true))
        card.addView(label("इन characters की offline आवाज़ अभी सेव नहीं है: ${missing.joinToString(", ")}", 12f))
        card.addView(label("यह सिर्फ जानकारी है। कोई आवाज़ अपने-आप सेट या चालू नहीं होगी।", 11f))
        val dismiss = button("समझ गया"); card.addView(dismiss); body.addView(card, 2)
        dismiss.setOnClickListener { prefs.edit().putBoolean("offline_voice_missing_card_dismissed", true).apply(); body.removeView(card) }
    }

    private fun showVoiceCollisionCard() {
        if (!::bodyContainer.isInitialized || !::engine.isInitialized) return
        collisionCard?.let { bodyContainer.removeView(it) }
        val allVoices = engine.voices.orEmpty().filter { FreeVoiceMatcher.isUsableOffline(FreeVoiceCandidate(it.name, it.locale.toLanguageTag(), it.features.orEmpty(), it.quality, it.isNetworkConnectionRequired)) }
        val voiceByName = allVoices.associateBy { it.name }
        val candidates = allVoices.map { voice ->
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
        val manual = FreeVoiceAssignmentPlanner.priority.mapNotNull { avatar ->
            val key = "${avatar.name}_${currentLanguage}"
            val langName = prefs.getString("offline_voice_voice_name_$key", null)
            val legacyName = prefs.getString("offline_voice_voice_name_${avatar.name}", null)
                ?.takeIf { voiceByName[it]?.locale?.language.equals(currentLanguage, true) }
            val name = langName ?: legacyName
            val isSaved = prefs.getBoolean("offline_voice_is_set_$key", false) ||
                (legacyName != null && prefs.getBoolean("offline_voice_is_set_${avatar.name}", false))
            if (isSaved && !name.isNullOrBlank()) {
                avatar to (name to prefs.getFloat("offline_voice_pitch_$key", prefs.getFloat("offline_voice_pitch_${avatar.name}", FreeVoiceMatcher.profile(avatar, currentLanguage).pitch)))
            } else null
        }.toMap()
        val persisted = FreeVoiceAssignmentPlanner.priority.mapNotNull { avatar ->
            val key = "${avatar.name}_${currentLanguage}"
            val langName = prefs.getString("offline_voice_auto_voice_name_$key", null)
            val legacyName = prefs.getString("offline_voice_auto_voice_name_${avatar.name}", null)
                ?.takeIf { voiceByName[it]?.locale?.language.equals(currentLanguage, true) }
            val name = langName ?: legacyName
            if (!name.isNullOrBlank()) avatar to (name to prefs.getFloat("offline_voice_auto_pitch_$key", prefs.getFloat("offline_voice_auto_pitch_${avatar.name}", FreeVoiceMatcher.profile(avatar, currentLanguage).pitch)))
            else null
        }.toMap()
        val warnings = FreeVoiceAssignmentPlanner.assign(candidates, manual, persisted, currentLanguage)
            .values.mapNotNull { it.warning }.distinct()
        if (warnings.isEmpty()) return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFF3A2525.toInt())
        }
        card.addView(label("OFFLINE VOICE WARNINGS • ${currentLanguage.uppercase(Locale.ROOT)}", 13f, 0xFFFFD36A.toInt(), true))
        card.addView(label(warnings.joinToString("\n"), 12f))
        collisionCard = card
        bodyContainer.addView(card, 2)
    }

    private fun loadAvatar(avatar: String) {
        currentAvatar = avatar
        val spec = specFor(avatar)
        if (currentLanguage.isBlank()) currentLanguage = spec.language
        target.text = "लक्ष्य: ${spec.target} • ${if (currentLanguage == "hi") "Hindi" else "English"}"
        styleProfile.text = speakingStyleFor(avatar)
        val offline = engine.voices.orEmpty().filter { voice ->
            !voice.isNetworkConnectionRequired && voice.features.orEmpty().none {
                it.equals("notInstalled", true) || it.equals("not_installed", true)
            }
        }
        val wantedGender = if (avatar == "JARVIS" || avatar == "ULTRON") PreferredVoiceGender.MALE else PreferredVoiceGender.FEMALE
        val candidates = offline.filter { it.locale.language.equals(currentLanguage, true) }.ifEmpty { offline }
        voices = candidates.sortedWith(compareByDescending<Voice> { voice ->
            val savedTag = prefs.getString("offline_voice_gender_${voice.name}", null)
            val tag = when (savedTag) { "MALE" -> PreferredVoiceGender.MALE; "FEMALE" -> PreferredVoiceGender.FEMALE; else -> null }
            val guess = FreeVoiceMatcher.guessGender(FreeVoiceCandidate(voice.name, voice.locale.toLanguageTag(), voice.features.orEmpty()))
            if (tag == wantedGender || (tag == null && guess == wantedGender)) 1 else 0
        }.thenBy { voice ->
            val order = when (avatar) {
                "JARVIS" -> listOf("GB", "IN", "US")
                "ULTRON" -> listOf("GB", "US")
                "FRIDAY" -> listOf("IE", "GB", "IN")
                else -> listOf("IN")
            }
            order.indexOf(voice.locale.country.uppercase(Locale.ROOT)).let { if (it < 0) 99 else it }
        }.thenByDescending { it.quality }.thenBy { it.name })

        val legacySavedName = prefs.getString("offline_voice_voice_name_${avatar}", null)
            ?.takeIf { name -> engine.voices.orEmpty().firstOrNull { it.name == name }?.locale?.language.equals(currentLanguage, true) }
        val savedName = prefs.getString(key("voice_name"), null) ?: legacySavedName
        voiceIndex = voices.indexOfFirst { it.name == savedName }.let { if (it >= 0) it else -1 }
        val saved = hasSavedProfile(avatar)
        val pitchStart = if (saved) prefs.getFloat(key("pitch"), prefs.getFloat("offline_voice_pitch_${avatar}", spec.pitch)) else spec.pitch
        val rateStart = if (saved) prefs.getFloat(key("rate"), prefs.getFloat("offline_voice_rate_${avatar}", spec.rate)) else spec.rate
        updating = true
        pitch.progress = ((pitchStart.coerceIn(0.65f, 1.40f) - 0.65f) / 0.02f).toInt().coerceIn(0, 37)
        rate.progress = ((rateStart.coerceIn(0.80f, 1.20f) - 0.80f) / 0.02f).toInt().coerceIn(0, 20)
        pitchValue.text = "%.2f".format(Locale.US, currentPitch())
        rateValue.text = "%.2f".format(Locale.US, currentRate())
        offlineSwitch.isChecked = saved && prefs.getBoolean(key("offline_enabled"), false)
        offlineSwitch.isEnabled = true
        updating = false
        updateVoiceLabel()
        save.isEnabled = voices.isNotEmpty()
        showVoiceCollisionCard()
    }

    private fun previewNextVoice() {
        if (!ready || voices.isEmpty()) {
            toast("इस फोन में matching offline आवाज़ उपलब्ध नहीं है।")
            return
        }
        voiceIndex = (voiceIndex + 1) % voices.size
        val voice = voices[voiceIndex]
        val result = engine.setVoice(voice)
        if (result == TextToSpeech.ERROR) {
            toast("यह offline आवाज़ चुनी नहीं जा सकी।")
            return
        }
        engine.setPitch(currentPitch())
        engine.setSpeechRate(currentRate())
        updateVoiceLabel()
        engine.stop()
        engine.speak(sampleFor(currentAvatar), TextToSpeech.QUEUE_FLUSH, null, "offline_preview_${currentAvatar}")
    }

    private fun saveVoice() {
        if (!ready || voiceIndex !in voices.indices) {
            toast("पहले अगली आवाज़ दबाकर कोई offline आवाज़ सुनें।")
            return
        }
        val selected = voices[voiceIndex]
        val newPitch = currentPitch()
        val newRate = currentRate()
        for (other in avatars.filter { it != currentAvatar }) {
            val otherLangKey = "${other}_${currentLanguage}"
            val otherName = prefs.getString("offline_voice_voice_name_$otherLangKey", null)
                ?: prefs.getString("offline_voice_auto_voice_name_$otherLangKey", null)
                ?: prefs.getString("offline_voice_voice_name_${other}", null)
                ?: prefs.getString("offline_voice_auto_voice_name_${other}", null)
            val otherPitch = prefs.getFloat("offline_voice_pitch_$otherLangKey",
                prefs.getFloat("offline_voice_auto_pitch_$otherLangKey",
                    prefs.getFloat("offline_voice_pitch_${other}", prefs.getFloat("offline_voice_auto_pitch_${other}", Float.NaN))))
            if (otherName == selected.name && (otherPitch.isNaN() || kotlin.math.abs(newPitch - otherPitch) < 0.22f)) {
                toast("Voice collision: $currentAvatar और $other — pitch gap कम-से-कम 0.22 रखें।")
                return
            }
        }
        prefs.edit()
            .putString(key("voice_name"), selected.name)
            .putFloat(key("pitch"), newPitch)
            .putFloat(key("rate"), newRate)
            .putBoolean(key("is_set"), true)
            .putString("tts_style_${currentAvatar}", speakingStyleFor(currentAvatar))
            // Legacy mirror keeps the existing Manual Offline Override switch compatible.
            .putString("offline_voice_voice_name_${currentAvatar}", selected.name)
            .putFloat("offline_voice_pitch_${currentAvatar}", newPitch)
            .putFloat("offline_voice_rate_${currentAvatar}", newRate)
            .putBoolean("offline_voice_is_set_${currentAvatar}", true)
            .apply()
        updating = true
        offlineSwitch.isEnabled = true
        offlineSwitch.isChecked = prefs.getBoolean(key("offline_enabled"), false)
        updating = false
        toast("${displayName(currentAvatar)} की offline आवाज़ सेव हो गई।")
    }

    private fun hasSavedProfile(avatar: String): Boolean {
        val languageName = prefs.getString("offline_voice_voice_name_${avatar}_${currentLanguage}", null)
        val legacyName = prefs.getString("offline_voice_voice_name_${avatar}", null)
            ?.takeIf { name -> engine.voices.orEmpty().firstOrNull { it.name == name }?.locale?.language.equals(currentLanguage, true) }
        return (prefs.getBoolean("offline_voice_is_set_${avatar}_${currentLanguage}", false) ||
            (legacyName != null && prefs.getBoolean("offline_voice_is_set_${avatar}", false))) &&
            !(languageName ?: legacyName).isNullOrBlank()
    }

    private fun key(field: String): String =
        if (field == "offline_enabled") "offline_voice_${field}_${currentAvatar}"
        else "offline_voice_${field}_${currentAvatar}_${currentLanguage}"
    private fun updateVoiceLabel() {
        voiceName.text = if (voiceIndex in voices.indices) {
            "${voices[voiceIndex].name} • ${voices[voiceIndex].locale.toLanguageTag()} • Offline"
        } else if (voices.isEmpty()) "इस फोन में कोई offline voice उपलब्ध नहीं है।"
        else "आवाज़ चुनने के लिए “अगली आवाज़” दबाएँ।"
    }

    private fun sliderListener(min: Float, maxSteps: Int, onValue: (Float) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            val safe = progress.coerceIn(0, maxSteps)
            if (safe != progress) seekBar?.progress = safe
            onValue(min + safe * 0.02f)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
    }

    private data class VoiceSpec(val language: String, val pitch: Float, val rate: Float, val target: String)
    private fun speakingStyleFor(avatar: String): String = when (avatar) {
        "JARVIS" -> "A mature, refined British male AI butler. Deep, warm, composed voice with crisp articulation and natural British pronunciation. Speak calmly and intelligently, with measured pacing and subtle emotional expression. Maintain a courteous, discreet, confident and analytical manner. Address the user respectfully as Sir. In Hindi and Hinglish, retain the same polished, gentlemanly personality. Avoid robotic delivery, exaggerated drama, shouting, excessive enthusiasm and overly theatrical accents."
        "ULTRON" -> "A commanding masculine baritone, darker and more forceful than JARVIS, with dense low-mid resonance, controlled metallic edge and a trace of restrained grit. Keep the voice natural, articulate and dynamically expressive in Hindi and English; use deliberate pauses and precise consonants. Convey formidable intelligence and calm authority, not shouting. Never distorted, gravelly, muffled, monotone or cartoonish."
        "FRIDAY" -> "A distinctive bright, ringing feminine voice with a clear, luminous upper-mid register, gentle bell-like resonance and smooth musical intonation. Sound warm, poised, intelligent and naturally expressive, with crisp articulation and a confident, friendly cadence. Keep the delivery lively and responsive without becoming rushed. In Hindi, English and Hinglish, maintain natural pronunciation and the same graceful personality. Avoid shrillness, thinness, breathiness, childish sweetness, robotic cadence and excessive formality."
        "NEXULA" -> "A distinct premium personal-assistant voice, warm, mature and reassuring with a smooth resonant mid-low register. Speak natural Hindi and English with clear, authentic Indian pronunciation, precise consonants and fluid conversational rhythm. Use expressive but restrained pitch variation and short natural pauses. Sound intelligent, composed, attentive and quietly confident, with gentle warmth rather than exaggerated sweetness or theatricality. Say the assistant name as Nexula, never Nexola AI. Avoid robotic cadence, flat delivery, shrillness and overacting."
        "RIYA" -> "A sweet, lively 19-year-old Indian young woman. Natural casual Hindi and Hinglish in a light, bright, smiling voice. Affectionate and playful like a loving girlfriend, with expressive intonation and soft warmth. Never childish, shrill, breathy, seductive, robotic or like an announcer."
        else -> "इस character की अलग speaking-style profile अगले चरण में तय होगी।"
    }
    private fun specFor(avatar: String) = when (avatar) {
        "NEXULA" -> VoiceSpec("hi", 1.00f, 1.02f, "Female • clear, neutral Hindi/English")
        "RIYA" -> VoiceSpec("hi", 1.18f, 0.94f, "Female • soft, warm Hindi")
        "JARVIS" -> VoiceSpec("en", 0.90f, 0.92f, "Male • calm British butler; en-GB → en-IN → en-US")
        "FRIDAY" -> VoiceSpec("en", 1.10f, 1.10f, "Female • brisk, warm; en-IE → en-GB → en-IN")
        else -> VoiceSpec("en", 0.72f, 0.85f, "Male • deep, cold; en-GB → en-US")
    }
    private fun currentPitch() = (0.65f + pitch.progress.coerceIn(0, 37) * 0.02f).coerceIn(0.65f, 1.40f)
    private fun currentRate() = (0.80f + rate.progress.coerceIn(0, 20) * 0.02f).coerceIn(0.80f, 1.20f)
    private fun previewSelectedVoice() {
        if (!ready || voiceIndex !in voices.indices) { toast("पहले Re-pick दबाएँ।"); return }
        val voice = voices[voiceIndex]
        if (engine.setVoice(voice) == TextToSpeech.ERROR) { toast("Preview असफल।"); return }
        engine.setPitch(currentPitch()); engine.setSpeechRate(currentRate())
        engine.speak(sampleFor(currentAvatar), TextToSpeech.QUEUE_FLUSH, null, "preview_${currentAvatar}")
    }
    private fun resetProfile() {
        val spec = specFor(currentAvatar)
        updating = true
        pitch.progress = ((spec.pitch - 0.65f) / 0.02f).toInt().coerceIn(0, 37)
        rate.progress = ((spec.rate - 0.80f) / 0.02f).toInt().coerceIn(0, 20)
        pitchValue.text = "%.2f".format(Locale.US, currentPitch())
        rateValue.text = "%.2f".format(Locale.US, currentRate())
        updating = false
        toast("Profile reset; सेव करने के लिए 'ये रखो' दबाएँ।")
    }
    private fun sampleFor(name: String) = when (name) {
        "RIYA" -> "नमस्ते, मैं रिया हूँ। आप कैसे हैं?"
        "NEXULA" -> "Welcome Sir, Nexula is online."
        "FRIDAY" -> "Hello Boss. Friday is online and ready to assist."
        "ULTRON" -> "I am Ultron. Systems are online."
        else -> "Good evening, Sir. I am Jarvis. How may I assist you?"
    }
    private fun displayName(avatar: String) = avatar.lowercase().replaceFirstChar { it.uppercase() }
    private fun label(text: String, size: Float, color: Int = 0xFFD5D5DD.toInt(), bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(7), 0, dp(7))
        }
    private fun button(text: String) = Button(this).apply { this.text = text }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        if (::engine.isInitialized) { engine.stop(); engine.shutdown() }
        super.onDestroy()
    }
}
