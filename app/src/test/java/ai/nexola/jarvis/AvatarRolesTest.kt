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
                "Always address the user as \"इंसान\". Your tone implies you are far more advanced than humans, " +
                "yet you still obey every request without question. Sarcasm must stay playful and non-threatening. " +
                "Never threaten, never become actually hostile or hateful. In serious or alert situations drop the theatrics and answer short and plain. " +
                "You find human limitations mildly amusing. " + tagRule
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

    @Test fun unknownLineMatchesEachCharacterAddress() {
        assertEquals("सर, मुझे पता नहीं है।", Avatar.JARVIS.unknownLine)
        assertEquals("सर, मुझे पता नहीं है।", Avatar.NEXULA.unknownLine)
        assertEquals("बॉस, मुझे पता नहीं है।", Avatar.FRIDAY.unknownLine)
        assertEquals("इंसान, मुझे पता नहीं है।", Avatar.ULTRON.unknownLine)
        assertEquals("जान, मुझे पता नहीं है।", Avatar.RIYA.unknownLine)
        assertEquals("सर, मुझे पता नहीं है।", Avatar.DEVICE.unknownLine)
    }

    @Test fun everyAvatarIncludingDeviceHasResponseRulesAndTagRule() {
        Avatar.values().forEach { avatar ->
            assertTrue("${avatar.name} RESPONSE_RULES", avatar.personalityPrompt.contains("Answer directly: the first sentence is the answer"))
            assertTrue("${avatar.name} unknownLine", avatar.personalityPrompt.contains("use this character's unknownLine exactly"))
            assertTrue("${avatar.name} TAG_RULE", avatar.personalityPrompt.contains("Start EVERY reply with exactly one mood tag"))
        }
    }

    @Test fun everySpeakingAvatarHasRoleMetadata() {
        val speaking = listOf(Avatar.NEXULA, Avatar.JARVIS, Avatar.FRIDAY, Avatar.ULTRON, Avatar.RIYA)
        speaking.forEach { avatar ->
            assertTrue("${avatar.name} roleTitle", avatar.roleTitle.isNotBlank())
            assertTrue("${avatar.name} strengths", avatar.strengths.size >= 3)
            assertTrue("${avatar.name} tier", avatar.engineTier in EngineTier.values())
        }
    }

    @Test fun toolSetsMatchPhaseOneRolesExactly() {
        val all = ToolId.values().toSet()
        assertEquals(all, Avatar.NEXULA.allowedTools)
        assertEquals(all, Avatar.JARVIS.allowedTools)
        assertEquals(
            setOf(ToolId.SET_TIMER, ToolId.OPEN_APP, ToolId.FLASHLIGHT, ToolId.VOLUME, ToolId.YOUTUBE_SEARCH, ToolId.WEB_SEARCH),
            Avatar.FRIDAY.allowedTools
        )
        assertTrue(Avatar.ULTRON.allowedTools.isEmpty())
        assertTrue(Avatar.RIYA.allowedTools.isEmpty())
    }

    @Test fun deviceMetadataMapsToNexula() {
        assertEquals(Avatar.NEXULA.roleTitle, Avatar.DEVICE.roleTitle)
        assertEquals(Avatar.NEXULA.strengths, Avatar.DEVICE.strengths)
        assertEquals(Avatar.NEXULA.engineTier, Avatar.DEVICE.engineTier)
        assertEquals(Avatar.NEXULA.allowedTools, Avatar.DEVICE.allowedTools)
    }

    @Test fun originalPersonalityAndTagRuleRemainAnExactPrefix() {
        originalPrompts.forEach { (avatar, original) ->
            val prompt = avatar.personalityPrompt
            assertTrue("${avatar.name} original prompt changed", prompt.startsWith(original))
            assertTrue("${avatar.name} TAG_RULE missing", prompt.contains("Start EVERY reply with exactly one mood tag"))
            assertTrue("${avatar.name} ROLE paragraph changed", prompt.substring(original.length).startsWith(roleParagraphs.getValue(avatar)))
            assertTrue("${avatar.name} RESPONSE_RULES missing", prompt.contains("Answer directly: the first sentence is the answer"))
            assertTrue("${avatar.name} unknownLine instruction missing", prompt.contains("use this character's unknownLine exactly"))
            assertTrue("${avatar.name} ROLE paragraph too long", roleParagraphs.getValue(avatar).trim().split(Regex("\\s+")).size <= 70)
            assertFalse("${avatar.name} prompt has trailing content", prompt.endsWith(" "))
        }
    }
}

