package fi.clocklings.ui.onboarding

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import fi.clocklings.R
import fi.clocklings.ui.components.FlatPanel
import fi.clocklings.ui.components.Pill
import fi.clocklings.ui.components.PillKind
import fi.clocklings.ui.components.ScreenScaffold
import fi.clocklings.ui.components.SkIcon
import fi.clocklings.ui.components.SkIcons
import fi.clocklings.ui.components.SvgIcon
import fi.clocklings.ui.components.WordSafeText
import fi.clocklings.ui.intro.LogoMascot
import fi.clocklings.ui.rememberReduceMotion
import fi.clocklings.ui.theme.Section
import fi.clocklings.ui.theme.SkColors
import fi.clocklings.ui.theme.SkDimens
import fi.clocklings.ui.theme.SkType

/** A1: what the app teaches, with the learning path in the app's own level names. */
@Composable
internal fun PromiseStep(
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    AdultStepScaffold(
        stepNumber = 1,
        title = stringResource(R.string.onboarding_promise_title),
        onSkip = onSkip,
        actions = { PrimaryAction(stringResource(R.string.onboarding_continue), onContinue) },
    ) {
        Text(stringResource(R.string.onboarding_promise_body), style = SkType.Body)
        FlatPanel {
            LearningPath.forEach { (name, free) -> PathEntry(stringResource(name), free) }
        }
    }
}

/** The learning path in lesson order; whole hours and the 24-hour day are in the free version. */
private val LearningPath =
    listOf(
        R.string.level_tasatunnit to true,
        R.string.level_puolet to false,
        R.string.level_vartit to false,
        R.string.level_viisi to false,
        R.string.level_minuutit to false,
        R.string.l_vrk_title to true,
    )

/** The Free pill moves below the level name when both do not fit, so the name never breaks mid-word. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PathEntry(
    name: String,
    free: Boolean,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkIcon(SkIcons.Clock, SkDimens.ActionIcon)
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM, Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(SkDimens.GapXS),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            // Plain text takes only its own width, so the pill stays beside a name that fits.
            Text(name, style = SkType.Body)
            if (free) Pill(stringResource(R.string.onboarding_free_tag), kind = PillKind.OK)
        }
    }
}

/** A2: the learn, practise, earn stars loop in the Home section colors. */
@Composable
internal fun HowStep(
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    AdultStepScaffold(
        stepNumber = 2,
        title = stringResource(R.string.onboarding_how_title),
        onSkip = onSkip,
        actions = { PrimaryAction(stringResource(R.string.onboarding_continue), onContinue) },
    ) {
        InfoCard(
            SkIcons.Book,
            R.string.onboarding_how_learn_title,
            R.string.onboarding_how_learn_body,
            SkColors.LearnSurface,
        )
        InfoCard(
            SkIcons.Clock,
            R.string.onboarding_how_practice_title,
            R.string.onboarding_how_practice_body,
            SkColors.PlaySurface,
        )
        InfoCard(
            SkIcons.Star,
            R.string.onboarding_how_rewards_title,
            R.string.onboarding_how_rewards_body,
            SkColors.CompanionSurface,
        )
        InfoCard(
            SkIcons.Together,
            R.string.onboarding_how_together_title,
            R.string.onboarding_how_together_body,
            SkColors.TogetherSurface,
        )
    }
}

/** A3: the trust promises. */
@Composable
internal fun TrustStep(
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    AdultStepScaffold(
        stepNumber = 3,
        title = stringResource(R.string.onboarding_trust_title),
        onSkip = onSkip,
        actions = { PrimaryAction(stringResource(R.string.onboarding_continue), onContinue) },
    ) {
        InfoCard(SkIcons.NoAds, R.string.onboarding_trust_ads_title, R.string.onboarding_trust_ads_body)
        InfoCard(SkIcons.NoAccount, R.string.onboarding_trust_accounts_title, R.string.onboarding_trust_accounts_body)
        InfoCard(SkIcons.Device, R.string.onboarding_trust_device_title, R.string.onboarding_trust_device_body)
        InfoCard(SkIcons.Lock, R.string.onboarding_trust_purchases_title, R.string.onboarding_trust_purchases_body)
    }
}

@Composable
private fun InfoCard(
    icon: SvgIcon,
    title: Int,
    body: Int,
    color: Color = SkColors.Surface,
) {
    FlatPanel(color = color) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM),
            verticalAlignment = Alignment.Top,
        ) {
            SkIcon(icon, SkDimens.MenuIcon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SkDimens.GapXS)) {
                WordSafeText(stringResource(title), SkType.SectionTitle, textAlign = TextAlign.Start)
                WordSafeText(stringResource(body), SkType.Body, textAlign = TextAlign.Start)
            }
        }
    }
}

/** The handoff: the adult part is over and the device goes to the child. */
@Composable
internal fun HandoffStep(
    purchased: Boolean,
    onDone: () -> Unit,
) {
    ScreenScaffold(
        section = Section.HOME,
        centerContent = true,
        bottomBar = { PrimaryAction(stringResource(R.string.onboarding_handoff_done), onDone) },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SkDimens.GapScreen),
        ) {
            HandoffMascot()
            WordSafeText(
                stringResource(
                    if (purchased) R.string.onboarding_handoff_title_purchased else R.string.onboarding_handoff_title,
                ),
                SkType.Title,
                Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.onboarding_handoff_body),
                style = SkType.Body,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = SkDimens.ReadingWidth),
            )
        }
    }
}

@Composable
private fun HandoffMascot() {
    val reduced = rememberReduceMotion()
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        // An infinite animation frame: tests and idle checks do not wait for it.
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) time.longValue = withInfiniteAnimationFrameMillis { it - start }
    }
    LogoMascot(time = { time.longValue }, reducedMotion = reduced, modifier = Modifier.size(SkDimens.CompanionPreview))
}
