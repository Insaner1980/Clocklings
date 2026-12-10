package fi.clocklings.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fi.clocklings.R
import fi.clocklings.ui.components.ButtonKind
import fi.clocklings.ui.components.RoundIconButton
import fi.clocklings.ui.components.ScreenScaffold
import fi.clocklings.ui.components.SkButton
import fi.clocklings.ui.components.SkIcons
import fi.clocklings.ui.components.SpeechBubble
import fi.clocklings.ui.components.WordSafeText
import fi.clocklings.ui.theme.Section
import fi.clocklings.ui.theme.SkColors
import fi.clocklings.ui.theme.SkDimens
import fi.clocklings.ui.theme.SkShapes
import fi.clocklings.ui.theme.SkType

/** Number of adult steps shown in the step indicator. */
internal const val ADULT_STEP_COUNT = 4

/**
 * Frame for an adult step: the step indicator and optional Skip at the top, the title, the
 * scrolling content, and the actions pinned at the bottom so they stay reachable with large text.
 */
@Composable
internal fun AdultStepScaffold(
    stepNumber: Int,
    title: String,
    onSkip: (() -> Unit)?,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ScreenScaffold(
        modifier,
        section = Section.HOME,
        topBar = {
            Row(
                Modifier.fillMaxWidth().heightIn(min = SkDimens.IconButton),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepDots(stepNumber)
                if (onSkip != null) {
                    SkButton(stringResource(R.string.onboarding_skip), onSkip, small = true)
                }
            }
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SkDimens.GapS),
                content = actions,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SkDimens.GapScreen)) {
            StepTitle(title)
            content()
        }
    }
}

@Composable
internal fun StepTitle(title: String) {
    WordSafeText(
        title,
        SkType.Title,
        Modifier.fillMaxWidth().semantics { heading() },
        textAlign = TextAlign.Start,
    )
}

/** Four dots; the current one is wider and filled with the primary color. */
@Composable
private fun StepDots(stepNumber: Int) {
    val description = stringResource(R.string.onboarding_step, stepNumber, ADULT_STEP_COUNT)
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(SkDimens.GapXS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(ADULT_STEP_COUNT) { index ->
            val current = index + 1 == stepNumber
            Box(
                Modifier
                    .size(
                        width = if (current) SkDimens.GapL else SkDimens.GapS,
                        height = SkDimens.GapS,
                    ).background(if (current) SkColors.Primary else SkColors.DotEmpty, SkShapes.Pill),
            )
        }
    }
}

/** A primary action that fills the bottom bar's width. */
@Composable
internal fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = SkButton(text, onClick, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY, enabled = enabled)

/**
 * Frame for a child step: the companion's line in a speech bubble with a replay button, the
 * step's picture or control, and one large action at the bottom.
 */
@Composable
internal fun ChildStepScaffold(
    line: String,
    onListenAgain: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    section: Section = Section.COMPANION,
    content: @Composable ColumnScope.() -> Unit,
) {
    ScreenScaffold(
        modifier,
        section = section,
        topBar = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM),
                verticalAlignment = Alignment.Bottom,
            ) {
                SpeechBubble(line, Modifier.weight(1f).semantics { heading() }, style = SkType.TaskTitleLarge)
                RoundIconButton(
                    SkIcons.Listen,
                    stringResource(R.string.onboarding_listen_again),
                    onListenAgain,
                    large = true,
                )
            }
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SkDimens.GapS),
                content = actions,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SkDimens.GapScreen),
            content = content,
        )
    }
}
