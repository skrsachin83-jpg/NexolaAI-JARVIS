package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceIntentRouterTest {
    @Test fun explicitCharacterNameSummonsOnlyThatCharacter() {
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("Jarvis") as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.RIYA, (VoiceIntentRouter.route("Riya") as VoiceIntent.SwitchAvatar).avatar)
        assertTrue(VoiceIntentRouter.route("meri jaan") is VoiceIntent.Chat)
    }

    @Test fun riyaRequiresHerExplicitName() {
        assertEquals(Avatar.RIYA, (VoiceIntentRouter.route("Riya", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertTrue(VoiceIntentRouter.route("meri jaan", sessionActive = true) is VoiceIntent.Chat)
    }

    @Test fun switchesToUltronFromHindiVoiceCommand() {
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("अल्ट्रॉन से बात करना है मुझे", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun fridayMustBeExplicitlyNamed() {
        assertEquals(Avatar.FRIDAY, (VoiceIntentRouter.route("Friday से बात करो", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertTrue(VoiceIntentRouter.route("प्राइड से बात करो", sessionActive = true) is VoiceIntent.Chat)
    }

    @Test fun nexulaSelectsCoreAvatar() {
        assertEquals(Avatar.NEXULA, (VoiceIntentRouter.route("Nexula", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun eachMainCharacterHasDistinctPersonalityAndVoiceProfile() {
        assertTrue(Avatar.JARVIS.personalityPrompt.contains("British butler"))
        assertTrue(Avatar.JARVIS.personalityPrompt.contains("quietly loyal"))
        assertTrue(Avatar.FRIDAY.personalityPrompt.contains("lightly sassy"))
        assertTrue(Avatar.FRIDAY.personalityPrompt.contains("playful energy"))
        assertTrue(Avatar.ULTRON.personalityPrompt.contains("philosophically sarcastic"))
        assertTrue(Avatar.ULTRON.personalityPrompt.contains("never threatening or hostile"))
        assertEquals("सर", Avatar.ULTRON.address)
        assertTrue(Avatar.ULTRON.wakeLines.first().contains("सर"))
        assertTrue(Avatar.ULTRON.speechPitch > 0.7f)
        assertTrue(Avatar.ULTRON.speechRate >= 0.85f)
        assertTrue(Avatar.FRIDAY.personalityPrompt.contains("playful"))
        assertTrue(Avatar.JARVIS.personalityPrompt != Avatar.ULTRON.personalityPrompt)
        assertTrue(Avatar.JARVIS.personalityPrompt != Avatar.FRIDAY.personalityPrompt)
        assertTrue(Avatar.ULTRON.personalityPrompt != Avatar.FRIDAY.personalityPrompt)
        assertTrue(Avatar.JARVIS.speechRate != Avatar.ULTRON.speechRate)
        assertTrue(Avatar.FRIDAY.speechPitch != Avatar.JARVIS.speechPitch)
    }

    @Test fun spokenNamesActivateImmediately() {
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("Jarvis", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("Ultron", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.FRIDAY, (VoiceIntentRouter.route("Friday", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.NEXULA, (VoiceIntentRouter.route("नेक्सुला", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.FRIDAY, (VoiceIntentRouter.route("फ्राइडे", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun bareNameAliasesDoNotNeedExtraCommandWords() {
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("जार्विस", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("अल्ट्रॉन", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.FRIDAY, (VoiceIntentRouter.route("Friday", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.NEXULA, (VoiceIntentRouter.route("Nexula", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun naturalHindiAndEnglishPhrasesActivateAvatars() {
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("Ultron से बात करनी है", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("Jarvis बोलो", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.FRIDAY, (VoiceIntentRouter.route("मैं Friday बोल रही हूँ", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("I am Ultron", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun falseFridayAliasIsNotAccepted() {
        assertTrue(VoiceIntentRouter.route("एडिट", sessionActive = true) is VoiceIntent.Chat)
    }

    @Test fun unrelatedWordsDoNotActivateAnAvatar() {
        assertTrue(VoiceIntentRouter.route("आज का दिन अच्छा है", sessionActive = true) is VoiceIntent.Chat)
        assertTrue(VoiceIntentRouter.route("I need a jar", sessionActive = true) is VoiceIntent.Chat)
    }

    @Test fun silenceCommandStopsSpeechWithoutEndingSession() {
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("चुप हो जाओ", sessionActive = true))
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("stop talking", sessionActive = true))
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("बोलना बंद करो", sessionActive = true))
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("रुक जा", sessionActive = true))
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("stop now", sessionActive = true))
        assertEquals(VoiceIntent.EndSession, VoiceIntentRouter.route("बंद हो जा", sessionActive = true))
        assertEquals(VoiceIntent.Silence, VoiceIntentRouter.route("Friday stop", sessionActive = true))
    }

    @Test fun endSessionCommandStopsLiveVoice() {
        assertEquals(VoiceIntent.EndSession, VoiceIntentRouter.route("Live Voice बंद करो", sessionActive = true))
        assertEquals(VoiceIntent.EndSession, VoiceIntentRouter.route("बंद हो जाओ", sessionActive = true))
        assertEquals(VoiceIntent.EndSession, VoiceIntentRouter.route("end session", sessionActive = true))
    }

    @Test fun youtubeVoiceCommandsExtractOnlyTheSearchQuery() {
        assertEquals("Arijit Singh songs", (VoiceIntentRouter.route("YouTube pe Arijit Singh songs chalao") as VoiceIntent.YouTubeSearch).query)
        assertEquals("Bhojpuri hits", (VoiceIntentRouter.route("यूट्यूब पर Bhojpuri hits दिखाओ") as VoiceIntent.YouTubeSearch).query)
        assertEquals("lofi mix", (VoiceIntentRouter.route("play lofi mix on YouTube") as VoiceIntent.YouTubeSearch).query)
        assertEquals("Friday hits", (VoiceIntentRouter.route("YouTube pe Friday hits chalao", sessionActive = true) as VoiceIntent.YouTubeSearch).query)
    }

    @Test fun observedTranscriptionEvidenceMapsToItsCharacter() {
        val cases = listOf(
            "Altron." to Avatar.ULTRON, "అల్ట్రాన్" to Avatar.ULTRON, "పల్ట్రాన్" to Avatar.ULTRON,
            "ప్రైడే" to Avatar.FRIDAY,
            "రియా" to Avatar.RIYA, "ریا" to Avatar.RIYA,
            "جاروید" to Avatar.JARVIS, "ای جاربت" to Avatar.JARVIS, "جاربیس" to Avatar.JARVIS,
            "Jarvez" to Avatar.JARVIS, "ఏ జార్బీస్" to Avatar.JARVIS,
            "ای نکلاه" to Avatar.NEXULA, "Nexilla" to Avatar.NEXULA, "مکثولا" to Avatar.NEXULA
        )
        cases.forEach { (spoken, expected) ->
            assertEquals(spoken, expected, (VoiceIntentRouter.route(spoken, sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        }
    }

    @Test fun fuzzyLatinNamesAndHindiSentencesSwitchOnlyInsideSession() {
        assertEquals(Avatar.ULTRON, (VoiceIntentRouter.route("oltron से बात करो", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("Jarvix बोलो", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.JARVIS, (VoiceIntentRouter.route("Jarvix", sessionActive = false) as VoiceIntent.SwitchAvatar).avatar)
    }

    @Test fun everyObservedMisrecognitionMapsToItsCharacter() {
        val cases = listOf(
            "Neckla." to Avatar.NEXULA, "Nexilla" to Avatar.NEXULA, "Nexola" to Avatar.NEXULA,
            "ای نکلاه" to Avatar.NEXULA,
            "Altron." to Avatar.ULTRON, "oltron" to Avatar.ULTRON, "ultran" to Avatar.ULTRON,
            "అల్ట్రాన్" to Avatar.ULTRON, "పల్ట్రాన్" to Avatar.ULTRON,
            "ప్రైడే" to Avatar.FRIDAY, "fryday" to Avatar.FRIDAY,
            "ریا" to Avatar.RIYA, "రియా" to Avatar.RIYA,
            "Jarvez" to Avatar.JARVIS, "jarviz" to Avatar.JARVIS, "jarbis" to Avatar.JARVIS,
            "جاروید" to Avatar.JARVIS, "ای جاربت" to Avatar.JARVIS
        )
        cases.forEach { (heard, expected) ->
            assertEquals(heard, expected, (VoiceIntentRouter.route(heard, sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        }
    }

    @Test fun learnedAliasesAreExplicitlyConfirmedBoundedAndRemovable() {
        VoiceIntentRouter.setLearnedAliases(emptyMap())
        assertFalse(VoiceIntentRouter.addLearnedAlias(Avatar.NEXULA, "hello"))
        assertFalse(VoiceIntentRouter.addLearnedAlias(Avatar.NEXULA, "Friday"))
        assertFalse(VoiceIntentRouter.addLearnedAlias(Avatar.NEXULA, "ای نکلاه"))
        for (index in 0 until 20) {
            val alias = "qzxalias" + ('a' + index)
            assertTrue(VoiceIntentRouter.addLearnedAlias(Avatar.NEXULA, alias))
        }
        assertFalse(VoiceIntentRouter.addLearnedAlias(Avatar.ULTRON, "qzxaliasz"))
        assertEquals(20, VoiceIntentRouter.learnedAliases().values.sumOf { it.size })
        assertTrue(VoiceIntentRouter.removeLearnedAlias(Avatar.NEXULA, "qzxaliasa"))
        VoiceIntentRouter.setLearnedAliases(emptyMap())
    }

    @Test fun learnedAliasesCanSummonFromAnExplicitSpeechTranscript() {
        VoiceIntentRouter.setLearnedAliases(emptyMap())
        assertTrue(VoiceIntentRouter.addLearnedAlias(Avatar.RIYA, "riyanew"))
        assertEquals(Avatar.RIYA, (VoiceIntentRouter.route("riyanew", sessionActive = false) as VoiceIntent.SwitchAvatar).avatar)
        assertEquals(Avatar.RIYA, (VoiceIntentRouter.route("riyanew", sessionActive = true) as VoiceIntent.SwitchAvatar).avatar)
        VoiceIntentRouter.setLearnedAliases(emptyMap())
    }

    @Test fun longTaskThatMentionsAvatarNameDoesNotSwitchByAccident() {
        assertTrue(VoiceIntentRouter.route("Jarvis please set an alarm for seven").let { it is VoiceIntent.Chat })
    }

    @Test fun fuzzyTieAndOrdinaryWordsNeverSwitch() {
        assertTrue(VoiceIntentRouter.route("jarvix fridaz", sessionActive = true) is VoiceIntent.Chat)
        assertTrue(VoiceIntentRouter.route("Jarvis fridaz", sessionActive = true) is VoiceIntent.Chat)
        assertFalse(VoiceIntentRouter.isLearnableCandidate("today"))
        assertTrue(VoiceIntentRouter.route("please open the settings today", sessionActive = true) is VoiceIntent.Chat)
        assertTrue(VoiceIntentRouter.route("I need a jar", sessionActive = true) is VoiceIntent.Chat)
    }

    @Test fun calendarVoiceCommandsSelectTheRequestedWindow() {
        assertEquals(CalendarReadRange.TODAY, (VoiceIntentRouter.route("aaj meri meetings") as VoiceIntent.CalendarRead).range)
        assertEquals(CalendarReadRange.TOMORROW, (VoiceIntentRouter.route("kal ka schedule") as VoiceIntent.CalendarRead).range)
        assertEquals(CalendarReadRange.NEXT_EVENT, (VoiceIntentRouter.route("next event") as VoiceIntent.CalendarRead).range)
    }
}
