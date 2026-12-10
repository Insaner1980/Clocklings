package fi.clocklings

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import fi.clocklings.billing.PurchaseStatus
import fi.clocklings.billing.PurchaseUiState
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.AppLanguage
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.domain.Settings
import fi.clocklings.ui.home.HomeScreen
import fi.clocklings.ui.onboarding.OnboardingNav
import fi.clocklings.ui.onboarding.OnboardingRoute
import org.junit.Test

/**
 * Device evidence for the first-run onboarding: every step and the Home hint, as the screen shows them
 * and scrolled to the end. Run with `-e cell <name>`; nothing is saved to the app's storage.
 */
class OnboardingCaptureTest : ScreenshotReview6Host() {
    @Test
    fun onboardingSteps() {
        launchHost()
        for (lang in listOf(AppLanguage.ENGLISH, AppLanguage.FINNISH, AppLanguage.GERMAN)) {
            for (step in OnboardingStep.entries) {
                capture(
                    "${lang.tag}-${step.ordinal}-${step.name.lowercase()}",
                    lang,
                ) { route(step, fullAccess = false) }
            }
            capture("${lang.tag}-5b-choose-full", lang) { route(OnboardingStep.CHOOSE, fullAccess = true) }
            capture("${lang.tag}-9-home-hint", lang) { HomeScreen(Progress(), Settings(), {}, learnHint = true) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun route(
        step: OnboardingStep,
        fullAccess: Boolean,
    ) = OnboardingRoute(
        step,
        PurchaseUiState(
            fullAccess = fullAccess,
            localizedPrice = "6,99 €",
            status = PurchaseStatus.READY,
            canPurchase = true,
        ),
        Settings(sound = false),
        Progress(),
        AccessPolicy(fullAccess = fullAccess),
        speechAvailable = true,
        // Not ready: the lines are not spoken during the capture.
        ready = false,
        onBuy = {},
        onRetry = {},
        nav = OnboardingNav({}, {}, {}, {}),
    )

    private fun capture(
        name: String,
        lang: AppLanguage,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        show(lang, content = content)
        // The device screenshot reads the display, which lags the composition by a few frames.
        Thread.sleep(SETTLE_MS)
        shot("onboarding-$name")
        val scrollers = compose.onAllNodes(hasScrollAction())
        if (scrollers.fetchSemanticsNodes().isNotEmpty()) {
            repeat(SWIPES) { scrollers.onFirst().performTouchInput { swipeUp() } }
            compose.waitForIdle()
            Thread.sleep(SETTLE_MS)
            shot("onboarding-$name-end")
        }
    }

    private companion object {
        const val SWIPES = 4
        const val SETTLE_MS = 700L
    }
}
