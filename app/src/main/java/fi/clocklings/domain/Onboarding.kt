package fi.clocklings.domain

/** How far the first-run onboarding has come. Stored in [Settings], so "Start over" keeps it. */
enum class OnboardingStage { NOT_STARTED, ADULT_DONE, DONE }

/** Onboarding screens in order: four for the adult, the handoff, then four for the child. */
enum class OnboardingStep {
    PROMISE,
    HOW,
    TRUST,
    OFFER,
    HANDOFF,
    CHOOSE,
    NAME,
    TRY,
    GOAL,
    ;

    val isAdult: Boolean get() = ordinal <= OFFER.ordinal
}

/**
 * The step to open after the logo intro, or null for Home. An install that already has stars or
 * completed lessons predates the onboarding and goes straight Home; a saved name alone does not
 * count, because the child part saves one.
 */
fun startStep(
    stage: OnboardingStage,
    progress: Progress,
): OnboardingStep? =
    when {
        stage == OnboardingStage.DONE -> null
        progress.totalStars > 0 || progress.lessonsDone.isNotEmpty() -> null
        stage == OnboardingStage.ADULT_DONE -> OnboardingStep.CHOOSE
        else -> OnboardingStep.PROMISE
    }

/** The step after this one; naming is skipped when the child chose just the clock. */
fun OnboardingStep.next(kind: CompanionKind): OnboardingStep? {
    val following = OnboardingStep.entries.getOrNull(ordinal + 1) ?: return null
    return if (following == OnboardingStep.NAME && kind == CompanionKind.NONE) OnboardingStep.TRY else following
}

/** Stages only move forward. */
fun OnboardingStage.advancedTo(target: OnboardingStage): OnboardingStage = maxOf(this, target)
