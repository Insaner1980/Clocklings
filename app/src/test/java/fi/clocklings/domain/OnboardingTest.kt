package fi.clocklings.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingTest {
    @Test
    fun `fresh install starts at the promise`() =
        assertEquals(OnboardingStep.PROMISE, startStep(OnboardingStage.NOT_STARTED, Progress()))

    @Test
    fun `restart after the handoff opens the child part`() =
        assertEquals(OnboardingStep.CHOOSE, startStep(OnboardingStage.ADULT_DONE, Progress()))

    @Test
    fun `finished onboarding opens home`() = assertNull(startStep(OnboardingStage.DONE, Progress()))

    @Test
    fun `install with stars opens home`() =
        assertNull(startStep(OnboardingStage.NOT_STARTED, Progress(stars = listOf(1, 0, 0, 0, 0))))

    @Test
    fun `install with completed lessons opens home`() =
        assertNull(startStep(OnboardingStage.NOT_STARTED, Progress(lessonsDone = setOf("viisarit"))))

    @Test
    fun `a saved name alone does not skip the onboarding`() =
        assertEquals(
            OnboardingStep.CHOOSE,
            startStep(OnboardingStage.ADULT_DONE, Progress().withName(CompanionKind.HUMAN, "Aino")),
        )

    @Test
    fun `steps follow the approved order`() {
        assertEquals(OnboardingStep.HOW, OnboardingStep.PROMISE.next(CompanionKind.HUMAN))
        assertEquals(OnboardingStep.HANDOFF, OnboardingStep.OFFER.next(CompanionKind.HUMAN))
        assertEquals(OnboardingStep.CHOOSE, OnboardingStep.HANDOFF.next(CompanionKind.HUMAN))
        assertEquals(OnboardingStep.NAME, OnboardingStep.CHOOSE.next(CompanionKind.CAT))
        assertEquals(OnboardingStep.TRY, OnboardingStep.CHOOSE.next(CompanionKind.NONE))
        assertEquals(OnboardingStep.GOAL, OnboardingStep.TRY.next(CompanionKind.HUMAN))
        assertNull(OnboardingStep.GOAL.next(CompanionKind.HUMAN))
    }

    @Test
    fun `only the first four steps are for the adult`() =
        assertEquals(
            listOf(OnboardingStep.PROMISE, OnboardingStep.HOW, OnboardingStep.TRUST, OnboardingStep.OFFER),
            OnboardingStep.entries.filter { it.isAdult },
        )

    @Test
    fun `the stage never moves backwards`() {
        assertEquals(OnboardingStage.DONE, OnboardingStage.DONE.advancedTo(OnboardingStage.ADULT_DONE))
        assertEquals(OnboardingStage.ADULT_DONE, OnboardingStage.NOT_STARTED.advancedTo(OnboardingStage.ADULT_DONE))
    }

    @Test
    fun `first rewards are the one-star items`() {
        val free = AccessPolicy(fullAccess = false)
        assertEquals("dress-pilkku", Wardrobe.firstReward(CompanionKind.HUMAN, free)?.id)
        assertEquals("cat-head-bow", Wardrobe.firstReward(CompanionKind.CAT, free)?.id)
        assertEquals(1, Wardrobe.firstReward(CompanionKind.HUMAN, AccessPolicy(fullAccess = true))?.star)
        assertNull(Wardrobe.firstReward(CompanionKind.NONE, free))
    }
}
