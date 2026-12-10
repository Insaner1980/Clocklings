package fi.clocklings.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import fi.clocklings.billing.PurchaseUiState
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.domain.Settings

/**
 * One onboarding step. [ready] is false while the logo intro still covers the screen, so the
 * companion waits for it before speaking.
 */
@Composable
fun OnboardingRoute(
    step: OnboardingStep,
    purchase: PurchaseUiState,
    settings: Settings,
    progress: Progress,
    access: AccessPolicy,
    speechAvailable: Boolean,
    ready: Boolean,
    onBuy: () -> Unit,
    onRetry: () -> Unit,
    nav: OnboardingNav,
) {
    // The adult part is closed once the device is handed over.
    BackHandler(enabled = step == OnboardingStep.HANDOFF || step == OnboardingStep.CHOOSE) {}
    val say = rememberLinePlayer(settings.sound, speechAvailable)
    val kind = settings.personalization.companion
    val skip = { nav.push(OnboardingStep.OFFER) }
    when (step) {
        OnboardingStep.PROMISE -> {
            PromiseStep({ nav.push(OnboardingStep.HOW) }, skip)
        }

        OnboardingStep.HOW -> {
            HowStep({ nav.push(OnboardingStep.TRUST) }, skip)
        }

        OnboardingStep.TRUST -> {
            TrustStep({ nav.push(OnboardingStep.OFFER) }, skip)
        }

        OnboardingStep.OFFER -> {
            OfferStep(purchase, nav.toHandoff, onBuy, onRetry)
        }

        OnboardingStep.HANDOFF -> {
            HandoffStep(purchase.fullAccess, nav.toChild)
        }

        OnboardingStep.CHOOSE -> {
            ChooseStep(kind, progress, access, ready, say, nav.push)
        }

        OnboardingStep.NAME -> {
            NameStep(kind, progress, ready, say) { nav.push(OnboardingStep.TRY) }
        }

        OnboardingStep.TRY -> {
            TryStep(settings.h24, settings.sound, speechAvailable, ready, say) {
                nav.push(OnboardingStep.GOAL)
            }
        }

        OnboardingStep.GOAL -> {
            GoalStep(kind, progress, access, ready, say, nav.finish)
        }
    }
}
