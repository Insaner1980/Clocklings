package fi.clocklings.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fi.clocklings.SettleSkippedOnboarding
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.CompanionKind
import fi.clocklings.domain.OnboardingStage
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.ui.onboarding.ChooseStep
import fi.clocklings.ui.onboarding.GoalStep
import fi.clocklings.ui.onboarding.NameStep
import fi.clocklings.ui.onboarding.OnboardingLine
import fi.clocklings.ui.onboarding.TryStep
import fi.clocklings.ui.theme.ClocklingsTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
class OnboardingChildTest {
    @get:Rule val compose = createComposeRule()

    private val services = FakeServices(fullAccess = false, onboardingDone = false)
    private val model = AppViewModel(services)
    private val said = mutableListOf<OnboardingLine>()

    private fun show(content: @Composable () -> Unit) =
        compose.setContent {
            CompositionLocalProvider(LocalAppViewModel provides model) { ClocklingsTheme { content() } }
        }

    private fun choose(
        access: AccessPolicy,
        onChoose: (OnboardingStep) -> Unit = {},
    ) = show {
        ChooseStep(CompanionKind.HUMAN, Progress(), access, ready = true, say = { said += it }, onChoose = onChoose)
    }

    private val lockedSuffix =
        SemanticsMatcher("locked description") { node ->
            node.config
                .getOrElse(
                    SemanticsProperties.ContentDescription,
                ) { emptyList() }
                .any { it.endsWith(", locked") }
        }

    @Test
    fun freeVersionLocksShowNoStarBadgeAndNoPurchase() {
        choose(AccessPolicy(fullAccess = false))
        compose.onAllNodes(lockedSuffix).assertCountEquals(7)
        compose.onAllNodes(hasContentDescription("opens with three stars", substring = true)).assertCountEquals(0)
        for (word in listOf("€", "Unlock", "buy", "price", "Full version")) {
            compose.onAllNodes(hasText(word, substring = true, ignoreCase = true)).assertCountEquals(0)
        }
        assertEquals(listOf(OnboardingLine.CHOOSE), said)
    }

    @Test
    fun fullVersionLocksShowThreeStars() {
        choose(AccessPolicy(fullAccess = true))
        compose.onAllNodes(hasContentDescription("opens with three stars", substring = true)).assertCountEquals(7)
        compose.onNode(hasContentDescription("Dog, opens with three stars")).performScrollTo().performClick()
        assertEquals(OnboardingLine.THREE_STARS, said.last())
    }

    @Test
    fun tappingALockedFriendSaysSeeYouLater() {
        choose(AccessPolicy(fullAccess = false))
        compose.onNode(hasContentDescription("Dog, locked")).performScrollTo().performClick()
        assertEquals(OnboardingLine.LATER, said.last())
    }

    @Test
    @Config(qualifiers = "w411dp-h718dp")
    fun unlockedFriendAndClockRemainSelectable() {
        val viewport = mutableStateOf(411 to 1f)
        val progress = Progress(stars = listOf(3, 0, 0, 0, 0))
        show {
            val (width, scale) = viewport.value
            CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                key(width, scale) {
                    Box(Modifier.requiredWidth(width.dp)) {
                        ChooseStep(CompanionKind.HUMAN, progress, AccessPolicy(true), ready = false, say = {}) {}
                    }
                }
            }
        }
        for (size in listOf(411 to 1f, 320 to 1f, 411 to 2f, 320 to 2f)) {
            compose.runOnIdle { viewport.value = size }
            for (name in listOf("Dog", "Just the clock")) {
                val choice = compose.onNode(hasContentDescription(name))
                choice.performScrollTo().assertIsDisplayed().performClick()
                choice.assertIsSelected()
            }
        }
    }

    @Test
    fun chooseSavesCompanionAndSkipsNameForClockOnly() {
        var next: OnboardingStep? = null
        choose(AccessPolicy(fullAccess = false)) { next = it }
        compose.onNode(hasContentDescription("Just the clock")).performScrollTo().performClick()
        compose.onNodeWithText("This one!").performClick()
        compose.waitUntil(5_000) { next != null }
        assertEquals(OnboardingStep.TRY, next)
        assertEquals(CompanionKind.NONE, runBlocking { services.repository.settings.first() }.personalization.companion)
    }

    @Test
    fun nameSkipDoesNotSave() {
        var nexts = 0
        show { NameStep(CompanionKind.CAT, Progress(), ready = true, say = { said += it }) { nexts++ } }
        compose.onNodeWithText("Skip").performClick()
        assertEquals(1, nexts)
        assertEquals("", runBlocking { services.repository.progress.first() }.nameFor(CompanionKind.CAT))
    }

    @Test
    fun skipIsSavedWhenTheSavedDataArrivesAfterAFallback() {
        // An unread store first reports DONE; the real data of an older install arrives later.
        val stage = mutableStateOf(OnboardingStage.DONE)
        val progress = mutableStateOf(Progress())
        show { SettleSkippedOnboarding(stage.value, progress.value) }
        compose.runOnIdle {
            stage.value = OnboardingStage.NOT_STARTED
            progress.value = Progress().withLevelResult(0, 3)
        }
        compose.waitForIdle()
        assertEquals(OnboardingStage.DONE, runBlocking { services.repository.settings.first() }.onboarding)
    }

    @Test
    fun nameFieldFollowsALateCompanionChange() {
        val kind = mutableStateOf(CompanionKind.HUMAN)
        val progress =
            Progress()
                .withName(CompanionKind.HUMAN, "Aava")
                .withName(CompanionKind.CAT, "Miuku")
        show { NameStep(kind.value, progress, ready = true, say = { said += it }) {} }
        compose.onNodeWithText("Aava").assertExists()
        kind.value = CompanionKind.CAT
        compose.waitForIdle()
        compose.onNodeWithText("Miuku").assertExists()
        compose.onAllNodesWithText("Aava").assertCountEquals(0)
    }

    @Test
    fun tryContinueAppearsOnlyAfterMove() {
        var nexts = 0
        show {
            TryStep(
                h24 = false,
                soundOn = true,
                speechAvailable = true,
                ready = true,
                say = { said += it },
            ) { nexts++ }
        }
        compose.onAllNodesWithText("Let’s go on!").assertCountEquals(0)
        compose
            .onNode(hasContentDescription("Clock face:", substring = true))
            .performCustomAccessibilityActionWithLabel("Add 5 minutes")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Let’s go on!").performClick()
        assertEquals(1, nexts)
        assertTrue("time spoken after the move", services.spoken.isNotEmpty())
    }

    @Test
    fun tryPressWithoutMoveKeepsContinueHidden() {
        show {
            TryStep(
                h24 = false,
                soundOn = true,
                speechAvailable = true,
                ready = true,
                say = { said += it },
            ) {}
        }
        // Press the minute hand at 12 and let go without moving it.
        compose
            .onNode(hasContentDescription("Clock face:", substring = true))
            .performTouchInput {
                down(Offset(centerX, height * 0.15f))
                up()
            }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onAllNodesWithText("Let’s go on!").assertCountEquals(0)
    }

    @Test
    fun goalGrantsNoStar() {
        var finished = 0
        show {
            GoalStep(
                CompanionKind.HUMAN,
                Progress(),
                AccessPolicy(fullAccess = false),
                ready = true,
                say = { said += it },
            ) {
                finished++
            }
        }
        compose.onNode(hasContentDescription("A surprise for 1 star")).assertExists()
        compose.onNodeWithText("Let’s start!").performClick()
        assertEquals(1, finished)
        assertEquals(0, runBlocking { services.repository.progress.first() }.totalStars)
        assertEquals(listOf(OnboardingLine.GOAL), said)
    }
}
