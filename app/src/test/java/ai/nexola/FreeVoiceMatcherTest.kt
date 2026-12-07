package ai.nexola

import org.junit.Assert.assertEquals
import org.junit.Test

class FreeVoiceMatcherTest {
    @Test fun ranksHindiFemaleVoiceForNexula() {
        val voices = listOf(
            FreeVoiceCandidate("en-us-male", "en-US", setOf("gender=male")),
            FreeVoiceCandidate("hi-in-female", "hi-IN", setOf("gender=female")),
            FreeVoiceCandidate("hi-in-male", "hi-IN", setOf("gender=male"))
        )
        assertEquals("hi-in-female", FreeVoiceMatcher.rank(voices, Avatar.NEXULA, "नमस्ते सर").first().name)
    }

    @Test fun ranksMaleEnglishVoiceForJarvis() {
        val voices = listOf(
            FreeVoiceCandidate("en-IN-female", "en-IN", setOf("female")),
            FreeVoiceCandidate("en-GB-male", "en-GB", setOf("male"))
        )
        assertEquals("en-GB-male", FreeVoiceMatcher.rank(voices, Avatar.JARVIS, "Good morning, Sir").first().name)
    }

    @Test fun languageFallbackWorksWithoutGenderMetadata() {
        val voices = listOf(FreeVoiceCandidate("en-local", "en-IN"), FreeVoiceCandidate("hi-local", "hi-IN"))
        assertEquals("hi-local", FreeVoiceMatcher.rank(voices, Avatar.RIYA, "नमस्ते").first().name)
    }

    @Test fun EnglishOnlyNexulaReplySelectsEnglishVoice() {
        val voices = listOf(
            FreeVoiceCandidate("hi-local-female", "hi-IN", setOf("female")),
            FreeVoiceCandidate("en-local-female", "en-IN", setOf("female"))
        )
        assertEquals("en-local-female", FreeVoiceMatcher.rank(voices, Avatar.NEXULA, "Welcome Sir, I am online").first().name)
    }

    @Test fun RomanizedHindiSelectsHindiVoice() {
        val voices = listOf(
            FreeVoiceCandidate("en-local-female", "en-IN", setOf("female")),
            FreeVoiceCandidate("hi-local-female", "hi-IN", setOf("female"))
        )
        assertEquals("hi-local-female", FreeVoiceMatcher.rank(voices, Avatar.NEXULA, "Ji Sir, main sun rahi hoon").first().name)
    }

    @Test fun notInstalledVoicesAreNeverSelected() {
        val voices = listOf(
            FreeVoiceCandidate("hi-not-installed", "hi-IN", setOf("notInstalled")),
            FreeVoiceCandidate("hi-installed", "hi-IN")
        )
        assertEquals("hi-installed", FreeVoiceMatcher.rank(voices, Avatar.RIYA, "नमस्ते").first().name)
    }

    @Test fun userGenderTagOverridesVoiceNameGuess() {
        val voice = FreeVoiceCandidate("voice-female", "en-GB", taggedGender = PreferredVoiceGender.MALE)
        assertEquals(PreferredVoiceGender.MALE, FreeVoiceMatcher.guessGender(voice))
    }

    @Test fun maleOnlyAndFemaleOnlyListsChooseMatchingGenderWhenAvailable() {
        val male = listOf(FreeVoiceCandidate("male-en", "en-GB", setOf("male")))
        val female = listOf(FreeVoiceCandidate("female-hi", "hi-IN", setOf("female")))
        assertEquals("male-en", FreeVoiceMatcher.rank(male, Avatar.JARVIS, "Hello").first().name)
        assertEquals("female-hi", FreeVoiceMatcher.rank(female, Avatar.RIYA, "नमस्ते").first().name)
    }

    @Test fun networkVoicesAreNeverSelected() {
        val voices = listOf(
            FreeVoiceCandidate("hi-network", "hi-IN", requiresNetwork = true),
            FreeVoiceCandidate("hi-local", "hi-IN")
        )
        assertEquals("hi-local", FreeVoiceMatcher.rank(voices, Avatar.RIYA, "नमस्ते").first().name)
    }

    @Test fun genderMatchedUnusedVoicesAreAssignedBeforeSharing() {
        val voices = listOf(
            FreeVoiceCandidate("male-en-gb", "en-GB", setOf("male")),
            FreeVoiceCandidate("male-en-us", "en-US", setOf("male")),
            FreeVoiceCandidate("female-en-ie", "en-IE", setOf("female")),
            FreeVoiceCandidate("female-en-in", "en-IN", setOf("female")),
            FreeVoiceCandidate("female-en-us", "en-US", setOf("female"))
        )
        val result = FreeVoiceAssignmentPlanner.assign(voices)
        assertEquals("male-en-gb", result[Avatar.JARVIS]?.voiceName)
        assertEquals("male-en-us", result[Avatar.ULTRON]?.voiceName)
        assertEquals("female-en-ie", result[Avatar.FRIDAY]?.voiceName)
        assertEquals("female-en-in", result[Avatar.RIYA]?.voiceName)
        assertEquals("female-en-us", result[Avatar.NEXULA]?.voiceName)
        assertEquals(5, result.values.mapNotNull { it.voiceName }.distinct().size)
    }

    @Test fun noValidatedNetworkMeansNoCloudTtsAttempt() {
        assertEquals(false, HumanVoice.shouldAttemptCloudTts(false))
        assertEquals(true, HumanVoice.shouldAttemptCloudTts(true))
    }

    @Test fun avatarPropertiesAreTheSingleSourceForDefaultVoiceProfiles() {
        val expected = mapOf(
            Avatar.JARVIS to (0.90f to 0.92f),
            Avatar.ULTRON to (0.72f to 0.85f),
            Avatar.FRIDAY to (1.10f to 1.10f),
            Avatar.RIYA to (1.18f to 0.94f),
            Avatar.NEXULA to (1.00f to 1.02f)
        )
        expected.forEach { (avatar, values) ->
            assertEquals(values.first, avatar.speechPitch)
            assertEquals(values.second, avatar.speechRate)
            val profile = FreeVoiceMatcher.profile(avatar)
            assertEquals(avatar.speechPitch, profile.pitch)
            assertEquals(avatar.speechRate, profile.rate)
        }
        assertEquals(Avatar.NEXULA.speechPitch, Avatar.DEVICE.speechPitch)
        assertEquals(Avatar.NEXULA.speechRate, Avatar.DEVICE.speechRate)
        assertEquals(Avatar.NEXULA.speechPitch, FreeVoiceMatcher.profile(Avatar.DEVICE).pitch)
        assertEquals(Avatar.NEXULA.speechRate, FreeVoiceMatcher.profile(Avatar.DEVICE).rate)
    }
}

class VoiceEngineModeTest {
    @Test fun defaultsToAutoForUnsetOrUnknownPreference() {
        assertEquals(VoiceEngineMode.AUTO, VoiceEngineMode.fromPreference(null))
        assertEquals(VoiceEngineMode.AUTO, VoiceEngineMode.fromPreference("unknown"))
    }

    @Test fun restoresManualModes() {
        assertEquals(VoiceEngineMode.VOICE_STUDIO_ONLY, VoiceEngineMode.fromPreference("voice_studio_only"))
        assertEquals(VoiceEngineMode.FREE_TTS_ONLY, VoiceEngineMode.fromPreference("free_tts_only"))
    }
}


class FreeVoiceAssignmentPlannerTest {
    private fun assertNoCloseDuplicate(assignments: Map<Avatar, FreeVoiceAssignment>) {
        val assigned = assignments.filterValues { it.voiceName != null && it.pitch != null }
        assigned.forEach { (avatar, a) ->
            assigned.forEach { (other, b) ->
                if (avatar != other && a.voiceName == b.voiceName) {
                    org.junit.Assert.assertTrue(
                        "${avatar.name} and ${other.name} collide on ${a.voiceName}",
                        kotlin.math.abs(a.pitch!! - b.pitch!!) >= 0.22f
                    )
                }
            }
        }
    }

    private fun voices(count: Int, language: String = "en") =
        (1..count).map { FreeVoiceCandidate("$language-voice-$it", if (language == "hi") "hi-IN" else "en-IN") }

    @Test fun oneVoiceNeverLeavesCharactersUnassignedAndWarnsAboutImpossibleSharing() {
        val result = FreeVoiceAssignmentPlanner.assign(voices(1))
        org.junit.Assert.assertEquals(5, result.values.count { it.voiceName != null })
        val warnings = result.values.mapNotNull { it.warning }.joinToString("\n")
        org.junit.Assert.assertTrue(warnings.contains("JARVIS"))
        org.junit.Assert.assertTrue(warnings.contains("ULTRON"))
        org.junit.Assert.assertTrue(warnings.contains("FRIDAY"))
        org.junit.Assert.assertTrue(warnings.contains("RIYA"))
        org.junit.Assert.assertTrue(warnings.contains("NEXULA"))
    }

    @Test fun twoVoicesShareOnlyWithSafePitchSpacing() {
        val result = FreeVoiceAssignmentPlanner.assign(voices(2))
        org.junit.Assert.assertEquals(5, result.values.count { it.voiceName != null })
        org.junit.Assert.assertTrue(result.values.any { it.warning?.contains("Voice collision") == true })
    }

    @Test fun fiveVoicesGiveEveryAvatarAnUnusedVoiceInRequiredPriorityOrder() {
        org.junit.Assert.assertEquals(
            listOf(Avatar.JARVIS, Avatar.ULTRON, Avatar.FRIDAY, Avatar.RIYA, Avatar.NEXULA),
            FreeVoiceAssignmentPlanner.priority
        )
        val result = FreeVoiceAssignmentPlanner.assign(voices(5))
        assertNoCloseDuplicate(result)
        org.junit.Assert.assertEquals(5, result.values.count { it.voiceName != null })
        org.junit.Assert.assertEquals(5, result.values.mapNotNull { it.voiceName }.distinct().size)
        result.values.forEach {
            org.junit.Assert.assertTrue(it.pitch!! in 0.65f..1.40f)
        }
    }

    @Test fun hindiOnlyVoiceListRemainsCollisionSafe() {
        val result = FreeVoiceAssignmentPlanner.assign(voices(5, "hi"))
        assertNoCloseDuplicate(result)
        org.junit.Assert.assertEquals(5, result.values.mapNotNull { it.voiceName }.distinct().size)
    }

    @Test fun englishOnlyVoiceListRemainsCollisionSafe() {
        val result = FreeVoiceAssignmentPlanner.assign(voices(5, "en"))
        assertNoCloseDuplicate(result)
        org.junit.Assert.assertEquals(5, result.values.mapNotNull { it.voiceName }.distinct().size)
    }

    @Test fun handSavedVoiceOverridesPersistedAutomaticAssignment() {
        val manual = mapOf(Avatar.JARVIS to ("hand-picked" to 1.0f))
        val persisted = mapOf(Avatar.JARVIS to ("auto-picked" to 0.9f))
        val result = FreeVoiceAssignmentPlanner.assign(
            voices(2) + FreeVoiceCandidate("hand-picked", "en-IN"),
            manual,
            persisted
        )
        org.junit.Assert.assertEquals("hand-picked", result[Avatar.JARVIS]?.voiceName)
    }



    @Test fun persistedAutomaticAssignmentsRemainStableAcrossLaunches() {
        val persisted = mapOf(
            Avatar.JARVIS to ("saved-jarvis" to 0.90f),
            Avatar.ULTRON to ("saved-ultron" to 0.70f)
        )
        val result = FreeVoiceAssignmentPlanner.assign(
            voices(5) + FreeVoiceCandidate("saved-jarvis", "en-IN") +
                FreeVoiceCandidate("saved-ultron", "en-IN"),
            persisted = persisted
        )
        org.junit.Assert.assertEquals("saved-jarvis", result[Avatar.JARVIS]?.voiceName)
        org.junit.Assert.assertEquals("saved-ultron", result[Avatar.ULTRON]?.voiceName)
        assertNoCloseDuplicate(result)
    }
}
