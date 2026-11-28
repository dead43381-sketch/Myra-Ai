package com.example

import com.example.emotion.EmotionalStateManager
import com.example.emotion.UserSentiment
import com.example.model.MyraEmotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionalStateManagerTest {

    @Test
    fun hurtfulInputShiftsMyraToUpsetAndLowersAffection() {
        var fakeTime = 1_000L
        val manager = EmotionalStateManager(
            initialMood = MyraEmotion.AFFECTIONATE,
            initialAffection = 82,
            clock = { fakeTime += 500L; fakeTime }
        )

        val result = manager.applyPreResponseSentiment("Shut up Myra, tumi khub baje ar faltu kotha bolo!")
        val snap = manager.state.value

        assertEquals(UserSentiment.HURTFUL_OR_ANGRY, result.sentiment)
        assertEquals(MyraEmotion.UPSET, snap.currentMood)
        assertTrue(snap.affectionScore < 82)
        assertEquals(1, snap.hurtMomentum)
        assertTrue(snap.recentTransitions.isNotEmpty())
    }

    @Test
    fun repeatedHurtBuildsObhimanAndApologySoftensGradually() {
        val manager = EmotionalStateManager(
            initialMood = MyraEmotion.HAPPY,
            initialAffection = 80
        )

        manager.applyPreResponseSentiment("Leave me alone, bekar bakwas!")
        manager.applyPreResponseSentiment("You are so annoying, chup kor!")
        assertEquals(MyraEmotion.UPSET, manager.state.value.currentMood)
        assertEquals(2, manager.state.value.hurtMomentum)

        // First apology softens obhiman into THOUGHTFUL rather than instant HAPPY
        val firstApology = manager.applyPreResponseSentiment("Sorry jaan, bhul hoyeche")
        assertEquals(UserSentiment.APOLOGETIC, firstApology.sentiment)
        assertEquals(MyraEmotion.THOUGHTFUL, manager.state.value.currentMood)
        assertEquals(1, manager.state.value.hurtMomentum)

        // Second sincere apology transitions to CARING
        manager.applyPreResponseSentiment("Please maaf kore dao, amar dosh chilo")
        assertEquals(MyraEmotion.CARING, manager.state.value.currentMood)
        assertEquals(0, manager.state.value.hurtMomentum)
    }

    @Test
    fun sadBanglishAndNegatedPositiveAreDetectedAsSadOrStressed() {
        val manager = EmotionalStateManager()

        val banglishSad = manager.applyPreResponseSentiment("Aaj amar mon kharap, ekdom bhalo nei")
        assertEquals(UserSentiment.SAD_OR_STRESSED, banglishSad.sentiment)
        assertTrue(
            manager.state.value.currentMood == MyraEmotion.CARING ||
                manager.state.value.currentMood == MyraEmotion.SAD
        )
    }

    @Test
    fun affectionateBanglishAndHinglishIncreaseWarmthClampedAt100() {
        val manager = EmotionalStateManager(
            initialMood = MyraEmotion.HAPPY,
            initialAffection = 98
        )

        val analysis = manager.applyPreResponseSentiment("Ami tomake khub bhalobashi jaan, miss korchi!")
        assertEquals(UserSentiment.AFFECTIONATE, analysis.sentiment)
        assertEquals(MyraEmotion.AFFECTIONATE, manager.state.value.currentMood)
        assertEquals(100, manager.state.value.affectionScore)
    }

    @Test
    fun reconcileWithAiReplyPreventsAbruptHappyJumpAfterHurtfulInput() {
        val manager = EmotionalStateManager(
            initialMood = MyraEmotion.HAPPY,
            initialAffection = 75
        )

        val pre = manager.applyPreResponseSentiment("Hate you, stupid!")
        val reconciled = manager.reconcileWithAiReply(
            aiEmotion = MyraEmotion.HAPPY,
            aiAffectionDelta = 6,
            preSentiment = pre
        )

        assertEquals(MyraEmotion.UPSET, reconciled.currentMood)
        assertTrue(reconciled.affectionScore < 75)
        assertTrue(reconciled.hurtMomentum >= 1)
    }

    @Test
    fun syncFromProfileUpdatesBaselineBeforeLocalInteraction() {
        val manager = EmotionalStateManager()
        manager.syncFromProfile(MyraEmotion.CARING, 91)

        assertEquals(MyraEmotion.CARING, manager.state.value.currentMood)
        assertEquals(91, manager.state.value.affectionScore)
    }
}
