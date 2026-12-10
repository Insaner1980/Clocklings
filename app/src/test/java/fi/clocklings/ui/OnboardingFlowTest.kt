package fi.clocklings.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.unit.dp
import fi.clocklings.ClocklingsApp
import fi.clocklings.domain.OnboardingStage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The whole first run through the real app graph, with in-memory storage. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
class OnboardingFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val services = FakeServices(fullAccess = false, onboardingDone = false)

    private fun start() {
        compose.setContent {
            Box(Modifier.requiredSize(412.dp, 914.dp)) { ClocklingsApp(container = services) }
        }
        compose.waitUntil(10_000) {
            if (compose.onAllNodesWithText("Skip intro").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithText("Skip intro").performClick()
            }
            compose.onAllNodesWithText("Skip intro").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun waitText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) {
        waitText(text)
        compose.onNode(hasText(text) and hasClickAction()).performClick()
    }

    @Test
    fun freshInstallRunsWholeFlowToHome() {
        start()
        waitText("Telling time, the playful way")
        tap("Skip")
        waitText("Try it free, unlock it once")
        tap("Start free")
        waitText("All set!")
        tap("Done, my child can continue")
        waitText("Who will come on an adventure with you?")
        compose.onAllNodesWithText("Try it free, unlock it once").assertCountEqualsZero()
        tap("This one!")
        waitText("What’s my name?")
        tap("Skip")
        waitText("Spin the hand with your finger!")
        compose
            .onNode(hasContentDescription("Clock face:", substring = true))
            .performCustomAccessibilityActionWithLabel("Add 5 minutes")
        tap("Let’s go on!")
        waitText("Earn a star, and I’ll get something new to wear!")
        tap("Let’s start!")
        waitText("Let’s start here!")
        compose.waitUntil(5_000) {
            runBlocking { services.repository.settings.first() }.onboarding == OnboardingStage.DONE
        }
        assertEquals(0, runBlocking { services.repository.progress.first() }.totalStars)
    }

    @Test
    fun restartAfterHandoffOpensChoose() {
        runBlocking { services.repository.updateSettings { it.copy(onboarding = OnboardingStage.ADULT_DONE) } }
        start()
        waitText("Who will come on an adventure with you?")
        for (adult in listOf("Telling time, the playful way", "Try it free, unlock it once", "All set!")) {
            compose.onAllNodesWithText(adult).assertCountEqualsZero()
        }
    }

    @Test
    fun installWithProgressSavesTheOnboardingAsDone() {
        runBlocking { services.repository.updateProgress { it.withLevelResult(0, 3) } }
        start()
        compose.waitUntil(5_000) {
            runBlocking { services.repository.settings.first() }.onboarding == OnboardingStage.DONE
        }
        // Starting over later must not replay the onboarding with the price.
        runBlocking { services.repository.resetProgress() }
        assertEquals(OnboardingStage.DONE, runBlocking { services.repository.settings.first() }.onboarding)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEqualsZero() =
        assertEquals(0, fetchSemanticsNodes().size)
}
