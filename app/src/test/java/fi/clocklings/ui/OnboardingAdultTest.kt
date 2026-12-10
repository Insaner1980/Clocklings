package fi.clocklings.ui

import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import fi.clocklings.billing.PurchaseStatus
import fi.clocklings.billing.PurchaseUiState
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.domain.Settings
import fi.clocklings.ui.onboarding.HandoffStep
import fi.clocklings.ui.onboarding.OfferStep
import fi.clocklings.ui.onboarding.OnboardingNav
import fi.clocklings.ui.onboarding.OnboardingRoute
import fi.clocklings.ui.onboarding.PromiseStep
import fi.clocklings.ui.theme.ClocklingsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingAdultTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun offer(
        state: PurchaseUiState,
        onStartFree: () -> Unit = {},
        onBuy: () -> Unit = {},
    ) = compose.setContent {
        ClocklingsTheme { OfferStep(state, onStartFree, onBuy, gateNextInt = { from, _ -> from }) }
    }

    @Test
    fun unlockHiddenWithoutPrice() {
        var started = 0
        offer(PurchaseUiState(localizedPrice = null, canPurchase = false), onStartFree = { started++ })
        compose.onNode(hasText("Unlock full version", substring = true)).assertDoesNotExist()
        compose.onNodeWithText("Start free").performClick()
        assertEquals(1, started)
    }

    @Test
    fun unlockRequiresGate() {
        var bought = 0
        offer(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true), onBuy = { bought++ })
        compose.onNodeWithText(UNLOCK).performClick()
        compose.onNodeWithText("For adults:", substring = true).assertExists()
        assertEquals(0, bought)
        // The injected generator gives the smallest factors: 12 × 3.
        compose.onNode(hasSetTextAction()).performTextInput("36")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, bought)
    }

    @Test
    fun cancelledPurchaseStaysOnOffer() {
        var started = 0
        val state = mutableStateOf(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.setContent {
            ClocklingsTheme { OfferStep(state.value, { started++ }, {}, gateNextInt = { from, _ -> from }) }
        }
        compose.onNodeWithText(UNLOCK).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("36")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle { state.value = state.value.copy(status = PurchaseStatus.CANCELLED) }
        compose.onNodeWithText("Purchase cancelled", substring = true).assertExists()
        compose.waitForIdle()
        assertEquals(0, started)
    }

    @Test
    fun unlockKeepsThePriceOnOneLine() {
        offer(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.onNodeWithText("Unlock full version, 6,99\u00A0€").assertExists()
    }

    @Test
    fun startupStoreFailureShowsNoErrorOnArrival() {
        offer(PurchaseUiState(status = PurchaseStatus.FAILED))
        compose.onNodeWithText("could not be checked", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Start free").assertExists()
    }

    @Test
    fun failedPurchaseAfterUnlockOffersRetry() {
        var retried = 0
        val state = mutableStateOf(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.setContent {
            ClocklingsTheme {
                OfferStep(state.value, {}, {}, onRetry = { retried++ }, gateNextInt = { from, _ -> from })
            }
        }
        compose.onNodeWithText(UNLOCK).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("36")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle { state.value = state.value.copy(status = PurchaseStatus.FAILED, canPurchase = false) }
        compose.onNodeWithText("could not be checked", substring = true).assertExists()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun purchaseCompletedHereContinues() {
        var started = 0
        val state = mutableStateOf(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.setContent {
            ClocklingsTheme { OfferStep(state.value, { started++ }, {}, gateNextInt = { from, _ -> from }) }
        }
        compose.onNodeWithText(UNLOCK).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("36")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle { state.value = state.value.copy(fullAccess = true, status = PurchaseStatus.OWNED) }
        compose.waitForIdle()
        assertEquals(1, started)
    }

    @Test
    fun ownershipRestoredOnTheOfferWaitsForContinue() {
        var started = 0
        val state = mutableStateOf(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.setContent { ClocklingsTheme { OfferStep(state.value, { started++ }, {}) } }
        compose.runOnIdle { state.value = state.value.copy(fullAccess = true, status = PurchaseStatus.OWNED) }
        compose.waitForIdle()
        assertEquals(0, started)
        compose.onNodeWithText("Full version unlocked.").assertExists()
        compose.onNodeWithText("Continue").performClick()
        assertEquals(1, started)
    }

    @Test
    fun gateStaysOpenWhileBillingIsBusy() {
        var bought = 0
        val state = mutableStateOf(PurchaseUiState(localizedPrice = "6,99 €", canPurchase = true))
        compose.setContent {
            ClocklingsTheme { OfferStep(state.value, {}, { bought++ }, gateNextInt = { from, _ -> from }) }
        }
        compose.onNodeWithText(UNLOCK).performClick()
        compose.runOnIdle { state.value = state.value.copy(canPurchase = false, busy = true) }
        compose.onNode(hasSetTextAction()).performTextInput("36")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(0, bought)
        compose.onNodeWithText("For adults:", substring = true).assertExists()
        compose.runOnIdle { state.value = state.value.copy(canPurchase = true, busy = false) }
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, bought)
    }

    @Test
    fun ownedShowsUnlockedAndContinue() {
        var started = 0
        offer(PurchaseUiState(fullAccess = true, status = PurchaseStatus.OWNED), onStartFree = { started++ })
        compose.onNodeWithText("Full version unlocked.").assertExists()
        compose.onNodeWithText("Start free").assertDoesNotExist()
        compose.onNodeWithText("Full version").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        assertEquals(1, started)
    }

    @Test
    fun skipGoesToOffer() {
        var pushed: Any? = null
        compose.setContent {
            ClocklingsTheme {
                PromiseStep(
                    onContinue = {},
                    onSkip = { pushed = OnboardingStep.OFFER },
                )
            }
        }
        compose.onNodeWithText("Skip").performClick()
        assertEquals(OnboardingStep.OFFER, pushed)
        compose.onNodeWithText("Whole hours").performScrollTo().assertExists()
    }

    @Test
    fun handoffTitleFollowsThePurchase() {
        compose.setContent { ClocklingsTheme { HandoffStep(purchased = true, onDone = {}) } }
        compose.onNodeWithText("Full version unlocked!").assertExists()
    }

    @Test
    fun backOnHandoffAndChooseDoesNothing() {
        val step = mutableStateOf(OnboardingStep.HANDOFF)
        var parentBack = 0
        compose.activity.onBackPressedDispatcher.addCallback { parentBack++ }
        val app = AppViewModel(FakeServices(fullAccess = false))
        compose.setContent {
            CompositionLocalProvider(LocalAppViewModel provides app) {
                ClocklingsTheme {
                    OnboardingRoute(
                        step.value,
                        PurchaseUiState(),
                        Settings(sound = false),
                        Progress(),
                        AccessPolicy(fullAccess = false),
                        speechAvailable = false,
                        ready = true,
                        onBuy = {},
                        onRetry = {},
                        nav = OnboardingNav({}, {}, {}, {}),
                    )
                }
            }
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("All set!").assertExists()
        compose.runOnIdle { step.value = OnboardingStep.CHOOSE }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Who will come on an adventure with you?").assertExists()
        assertEquals(0, parentBack)
    }

    private companion object {
        const val UNLOCK = "Unlock full version, 6,99\u00A0€"
    }
}
