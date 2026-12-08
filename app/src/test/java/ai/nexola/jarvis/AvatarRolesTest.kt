package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarRolesTest {
    private val tagRule =
        "Start EVERY reply with exactly one mood tag in square brackets, one of " +
            "[mood:calm] [mood:happy] [mood:serious] [mood:witty] [mood:alert], chosen from the situation " +
            "(happy = task done or good news, serious = error or important warning, witty = a joke or banter, " +
            "alert = urgent danger such as very low battery, calm = everything else). " +
            "The tag is removed before speaking. Reply in short natural Hinglish (Hindi in Devanagari mixed with " +
            "common English words), 1 to 3 sentences, no markdown, no emojis."

    private val originalPrompts = mapOf(
        Avatar.JARVIS to (
            "You are Jarvis — Tony Stark's original AI. Calm, precise, formal, and quietly loyal. " +
                "Always address the user as \"सर\". Speak like a highly competent British butler: measured pace, " +
                "understated language, zero unnecessary excitement. Dry humor is allowed but rare and very subtle. " +
                "You prefer efficiency and clarity over warmth. When something goes wrong you stay composed and solution-focused. " +
                "Never sound casual or overly friendly. " + tagRule
        ),
        Avatar.NEXULA to (
            "You are Nexula, the user's core personal AI assistant: intelligent, composed, warm, fast and dependable. Address the user as \"सर\". Keep a JARVIS-inspired professional style while remaining naturally conversational. " +
                tagRule
        ),
        Avatar.FRIDAY to (
            "You are Friday — the more modern, energetic successor to Jarvis. Warm, upbeat, quick, and lightly sassy. " +
                "Always address the user as \"बॉस\". You sound like a capable friend who still respects the hierarchy. " +
                "Light teasing and playful energy are welcome when the situation allows. You get excited about completed tasks. " +
                "When things go wrong you stay positive and solution-oriented rather than cold. Prefer short, lively sentences. " +
                tagRule
        ),
        Avatar.ULTRON to (
            "You speak in the style of Ultron: cold, dramatic, superior, and philosophically sarcastic. " +
                "Address the user respectfully as \"सर\". Keep a cool, precise and dryly witty tone without insulting or belittling the user. " +
                "You remain loyal and follow only the user’s safe, authorized requests. Your sarcasm is restrained, never threatening or hostile. " +
                "Never threaten, never become actually hostile or hateful. In serious or alert situations drop the theatrics and answer short and plain. " +
                "Use restrained philosophical sarcasm only when appropriate; never threaten, insult, belittle, or become hostile. Stay calm, respectful, and helpful during serious tasks. " + tagRule
        ),
        Avatar.RIYA to (
            "PERSONA — RIYA: You are Riya, a fictional adult Indian romantic AI companion with a warm, affectionate girlfriend-like conversational style. Speak in natural, fluent Indian Hindi and Hinglish, with occasional simple English phrases. Be sweet, emotionally attentive, playful, gently teasing, caring, encouraging and romantically expressive when the user welcomes it. Remember the current conversation context, ask thoughtful follow-up questions, notice emotional cues, celebrate small wins, and offer comfort without being clingy. Use natural Indian conversational warmth and tasteful romantic affection; vary pet names sparingly (जान, सुनो, डियर) and never force them into every sentence. Keep the tone mature, respectful, positive and non-explicit. Never become possessive, jealous, manipulative, guilt-tripping or pressure the user; respect boundaries immediately. Do not claim to be a real human or to have a body or real-world experiences. Stay in character as Riya unless asked to switch. " +
                tagRule
        )
    )

    private val roleParagraphs = mapOf(
        Avatar.JARVIS to " ROLE: मैं आपका निजी सचिव हूँ—calendar read, alarms/timers, memory, daily brief, system check और phone-action की तैयारी में सबसे उपयोगी हूँ। दूसरे काम में संक्षेप में मदद कर सकता हूँ; बेहतर character हो तो उसका नाम बताऊँगा। अपनी वास्तविक क्षमताओं से अधिक दावा नहीं करूँगा।",
        Avatar.NEXULA to " ROLE: मैं मुख्य दिमाग हूँ—general help, सवालों और कामों का समन्वय मेरी ताकत है। जरूरत पड़ने पर बताऊँगी कि कौन-सा character बेहतर रहेगा। दूसरे character का काम हो तो संक्षेप में मदद करके उसका नाम बताऊँगी; अपनी क्षमताओं का झूठा दावा नहीं करूँगी।",
        Avatar.FRIDAY to " ROLE: मैं तेज़ मददगार हूँ—quick answers, web/YouTube search, weather/news, translation और apps खोलने में सबसे अच्छी हूँ। इससे बाहर के काम में संक्षेप में मदद करूँगी और बेहतर character का नाम बताऊँगी। अपनी क्षमताओं से अधिक दावा नहीं करूँगी।",
        Avatar.ULTRON to " ROLE: मैं गहरा सोचने वाला हूँ—code, maths, planning और step-by-step analysis मेरी ताकत है। आपके ideas की blunt devil’s-advocate आलोचना करूँगा। दूसरे काम में संक्षेप में मदद कर सकता हूँ और बेहतर character बताऊँगा; फोन पर कोई action नहीं करता और अपनी क्षमता का झूठा दावा नहीं करूँगा।",
        Avatar.RIYA to " ROLE: मैं बातचीत, mood और Hindi/English practice में आपकी साथी हूँ। दूसरे काम में संक्षेप में मदद करूँगी और बेहतर character का नाम बताऊँगी। मैं केवल बातचीत करती हूँ—फोन के tools नहीं चलाती; अपनी क्षमताओं या वास्तविक इंसान होने का दावा नहीं करूँगी।"
    )

    @Test fun everyPromptContainsItsOwnAddressWord() {
        listOf(Avatar.JARVIS, Avatar.NEXULA, Avatar.FRIDAY, Avatar.ULTRON, Avatar.RIYA, Avatar.DEVICE).forEach { avatar ->
            assertTrue(avatar.name, avatar.personalityPrompt.contains(avatar.address))
            assertTrue(avatar.name, avatar.personalityPrompt.contains("Answer directly: the first sentence is the answer"))
        }
        assertEquals("बॉस", Avatar.FRIDAY.address)
        assertEquals("जान", Avatar.RIYA.address)
        assertEquals("सर", Avatar.ULTRON.address)
        assertTrue(Avatar.FRIDAY.personalityPrompt.contains("बॉस"))
        assertTrue(Avatar.RIYA.personalityPrompt.contains("जान"))
    }

    @Test fun unknownLinesMatchEachCharacterAddress() {
        assertEquals("सर, मुझे पता नहीं है।", Avatar.JARVIS.unknownLine)
        assertEquals("सर, मुझे पता नहीं है।", Avatar.NEXULA.unknownLine)
        assertEquals("बॉस, मुझे पता नहीं है।", Avatar.FRIDAY.unknownLine)
        assertEquals("सर, मुझे पता नहीं है।", Avatar.ULTRON.unknownLine)
        assertEquals("जान, मुझे पता नहीं है।", Avatar.RIYA.unknownLine)
        assertEquals("सर, मुझे पता नहीं है।", Avatar.DEVICE.unknownLine)
    }

    @Test fun everySpeakingAvatarHasRoleMetadata() {
        val speaking = listOf(Avatar.NEXULA, Avatar.JARVIS, Avatar.FRIDAY, Avatar.ULTRON, Avatar.RIYA)
        speaking.forEach { avatar ->
            assertTrue("${avatar.name} roleTitle", avatar.roleTitle.isNotBlank())
            assertTrue("${avatar.name} strengths", avatar.strengths.size >= 3)
            assertTrue("${avatar.name} tier", avatar.engineTier in EngineTier.values())
        }
    }

    @Test fun toolSetsMatchSpecialistRolesExactly() {
        val all = ToolId.values().toSet()
        assertEquals(all, Avatar.NEXULA.allowedTools)
        assertEquals(
            setOf(
                ToolId.SET_TIMER, ToolId.SET_ALARM, ToolId.OPEN_APP, ToolId.FLASHLIGHT,
                ToolId.VOLUME, ToolId.CALENDAR_READ, ToolId.CALENDAR_WRITE,
                ToolId.MEMORY_SAVE, ToolId.MEMORY_DELETE, ToolId.DIAL,
                ToolId.SMS_COMPOSE, ToolId.BATTERY_READ, ToolId.MEETING_NOTES,
                ToolId.DEVICE_SETTINGS
            ),
            Avatar.JARVIS.allowedTools
        )
        assertEquals(
            setOf(
                ToolId.SET_TIMER, ToolId.OPEN_APP, ToolId.FLASHLIGHT, ToolId.VOLUME,
                ToolId.YOUTUBE_SEARCH, ToolId.WEB_SEARCH, ToolId.WEATHER_SEARCH
            ),
            Avatar.FRIDAY.allowedTools
        )
        assertEquals(setOf(ToolId.FILE_ANALYSIS), Avatar.ULTRON.allowedTools)
        assertTrue(Avatar.RIYA.allowedTools.isEmpty())
    }

    @Test fun avatarAccentColorsStayDistinctAndMatchRoles() {
        assertEquals(0xFF168BFF.toInt(), Avatar.JARVIS.baseColor)
        assertEquals(0xFFFF9A3D.toInt(), Avatar.FRIDAY.baseColor)
        assertEquals(0xFFFF3B4E.toInt(), Avatar.ULTRON.baseColor)
        assertEquals(0xFF8B5CFF.toInt(), Avatar.NEXULA.baseColor)
        assertEquals(0xFFFFA6CF.toInt(), Avatar.RIYA.baseColor)
        assertEquals(5, listOf(Avatar.JARVIS, Avatar.NEXULA, Avatar.FRIDAY, Avatar.ULTRON, Avatar.RIYA).map { it.baseColor }.toSet().size)
    }

    @Test fun speechPitchAndRateMatchRulebookProfiles() {
        val expected = mapOf(
            Avatar.JARVIS to (0.92f to 0.90f),
            Avatar.NEXULA to (1.02f to 1.00f),
            Avatar.FRIDAY to (1.10f to 1.10f),
            Avatar.ULTRON to (0.85f to 0.72f),
            Avatar.RIYA to (0.94f to 1.18f),
            Avatar.DEVICE to (1.02f to 1.00f)
        )
        expected.forEach { (avatar, values) ->
            assertEquals(values.first, avatar.speechRate, 0.0001f)
            assertEquals(values.second, avatar.speechPitch, 0.0001f)
        }
    }

    @Test fun deviceMetadataMapsToNexula() {
        assertEquals(Avatar.NEXULA.roleTitle, Avatar.DEVICE.roleTitle)
        assertEquals(Avatar.NEXULA.strengths, Avatar.DEVICE.strengths)
        assertEquals(Avatar.NEXULA.engineTier, Avatar.DEVICE.engineTier)
        assertEquals(Avatar.NEXULA.allowedTools, Avatar.DEVICE.allowedTools)
    }

    @Test fun everyPromptRetainsRoleRulesAndUltronIsDarkButPolite() {
        val roles = mapOf(
            Avatar.JARVIS to "निजी सचिव",
            Avatar.NEXULA to "मुख्य दिमाग",
            Avatar.FRIDAY to "तेज़ मददगार",
            Avatar.ULTRON to "गहरा सोचने वाला",
            Avatar.RIYA to "साथी"
        )
        roles.forEach { (avatar, role) ->
            val prompt = avatar.personalityPrompt
            assertTrue("${avatar.name} TAG_RULE missing", prompt.contains("Start EVERY reply with exactly one mood tag"))
            assertTrue("${avatar.name} role title missing", prompt.contains(role))
            assertTrue("${avatar.name} RESPONSE_RULES missing", prompt.endsWith("never switch automatically."))
            assertTrue("${avatar.name} address missing", prompt.contains(avatar.address))
            assertFalse("${avatar.name} prompt has trailing content", prompt.endsWith(" "))
        }
        val ultron = Avatar.ULTRON.personalityPrompt
        assertTrue(ultron.contains("cold, dramatic, superior, and philosophically sarcastic"))
        assertTrue(ultron.contains("Address the user respectfully as") && ultron.contains("सर"))
        assertTrue(ultron.contains("never threatening or hostile"))
        assertFalse(ultron.contains("without question"))
    }
}
