package fi.clocklings.ui.onboarding

import fi.clocklings.domain.OnboardingStep

/** Where each onboarding step leads; built by the app from its navigator and saved stage. */
data class OnboardingNav(
    val push: (OnboardingStep) -> Unit,
    val toHandoff: () -> Unit,
    val toChild: () -> Unit,
    val finish: () -> Unit,
)
