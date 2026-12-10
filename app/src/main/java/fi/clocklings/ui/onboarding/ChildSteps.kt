package fi.clocklings.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import fi.clocklings.R
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.ClockTime
import fi.clocklings.domain.CompanionKind
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.domain.Wardrobe
import fi.clocklings.domain.next
import fi.clocklings.ui.LocalAppViewModel
import fi.clocklings.ui.appearance.companionName
import fi.clocklings.ui.clock.ClockCommand
import fi.clocklings.ui.clock.ClockFace
import fi.clocklings.ui.companion.CompanionCelebration
import fi.clocklings.ui.companion.CompanionView
import fi.clocklings.ui.companion.NameField
import fi.clocklings.ui.companion.rememberNameEditor
import fi.clocklings.ui.components.LocalConfetti
import fi.clocklings.ui.components.Pill
import fi.clocklings.ui.components.SkButton
import fi.clocklings.ui.components.SkIcon
import fi.clocklings.ui.components.SkIcons
import fi.clocklings.ui.components.StarTotalPill
import fi.clocklings.ui.components.TimeReadout
import fi.clocklings.ui.components.WordSafeText
import fi.clocklings.ui.components.confettiAnchor
import fi.clocklings.ui.spokenTime
import fi.clocklings.ui.theme.Section
import fi.clocklings.ui.theme.SkColors
import fi.clocklings.ui.theme.SkDimens
import fi.clocklings.ui.theme.SkShapes
import fi.clocklings.ui.theme.SkType

/** The companions shown greyed out on the choice screen, in the wardrobe's order. */
private val OtherCompanions =
    CompanionKind.entries - setOf(CompanionKind.HUMAN, CompanionKind.CAT, CompanionKind.NONE)

/** Says [line] once when the step first shows (after the intro); a recreated screen does not repeat it. */
@Composable
private fun SayOnce(
    line: OnboardingLine,
    ready: Boolean,
    say: (OnboardingLine) -> Unit,
) {
    var said by rememberSaveable(line) { mutableStateOf(false) }
    val currentSay by rememberUpdatedState(say)
    LaunchedEffect(line, ready) {
        if (ready && !said) {
            said = true
            currentSay(line)
        }
    }
}

/** L1: the child picks a friend. Locked friends are visible; tapping one only answers in its voice. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChooseStep(
    saved: CompanionKind,
    progress: Progress,
    access: AccessPolicy,
    ready: Boolean,
    say: (OnboardingLine) -> Unit,
    onChoose: (OnboardingStep) -> Unit,
) {
    val app = LocalAppViewModel.current
    SayOnce(OnboardingLine.CHOOSE, ready, say)
    var selected by rememberSaveable {
        mutableStateOf(if (access.companion(saved, progress.totalStars)) saved else CompanionKind.HUMAN)
    }
    var waving by remember { mutableStateOf<CompanionKind?>(null) }
    var waves by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    ChildStepScaffold(
        line = stringResource(OnboardingLine.CHOOSE.text),
        onListenAgain = { say(OnboardingLine.CHOOSE) },
        actions = {
            PrimaryAction(stringResource(R.string.onboarding_choose_confirm), {
                saving = true
                val choice = selected
                app.personalize({ ok ->
                    saving = false
                    if (ok) OnboardingStep.CHOOSE.next(choice)?.let(onChoose)
                }) { it.copy(companion = choice) }
            }, enabled = !saving)
        },
    ) {
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM),
        ) {
            listOf(CompanionKind.HUMAN, CompanionKind.CAT).forEach { kind ->
                FriendCard(kind, progress, kind == selected, { selected = kind }, Modifier.weight(1f))
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(SkDimens.GapM),
        ) {
            OtherCompanions.forEach { kind ->
                if (access.companion(kind, progress.totalStars)) {
                    SmallFriend(kind, progress, selected = kind == selected, onClick = { selected = kind })
                } else {
                    LockedFriend(kind, progress, access.fullAccess, waving == kind, waves) {
                        waving = kind
                        waves++
                        say(if (access.fullAccess) OnboardingLine.THREE_STARS else OnboardingLine.LATER)
                    }
                }
            }
            ClockOnlyChoice(CompanionKind.NONE == selected) { selected = CompanionKind.NONE }
        }
    }
}

@Composable
private fun FriendCard(
    kind: CompanionKind,
    progress: Progress,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(companionName(kind))
    Column(
        modifier
            .background(SkColors.Surface, SkShapes.Card)
            .border(
                if (selected) SkDimens.SelectionBorder else SkDimens.BorderThin,
                selectionColor(selected),
                SkShapes.Card,
            ).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(SkDimens.GapM),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SkDimens.GapS),
    ) {
        CompanionView(kind, progress.outfitFor(kind), Modifier.fillMaxWidth().aspectRatio(1f))
        WordSafeText(name, SkType.SectionTitle, maxLines = 2)
    }
}

private fun selectionColor(selected: Boolean) = if (selected) SkColors.Primary else SkColors.Line

@Composable
private fun SmallFriend(
    kind: CompanionKind,
    progress: Progress,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val name = stringResource(companionName(kind))
    Box(
        Modifier
            .size(SkDimens.CompanionThumbnail)
            .background(SkColors.Surface, SkShapes.Pill)
            .border(
                if (selected) SkDimens.SelectionBorder else SkDimens.BorderThin,
                selectionColor(selected),
                SkShapes.Pill,
            ).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        CompanionView(kind, progress.outfitFor(kind), Modifier.padding(SkDimens.GapXS).fillMaxWidth().aspectRatio(1f))
    }
}

/**
 * A friend the child cannot pick yet. Free version: a lock and "see you later". Full version: a
 * gold three-star badge, because three earned stars really do bring it along.
 */
@Composable
private fun LockedFriend(
    kind: CompanionKind,
    progress: Progress,
    starsUnlock: Boolean,
    waving: Boolean,
    waves: Int,
    onClick: () -> Unit,
) {
    val name = stringResource(companionName(kind))
    val description =
        stringResource(if (starsUnlock) R.string.onboarding_locked_stars else R.string.onboarding_locked, name)
    Box(
        Modifier
            .size(SkDimens.CompanionThumbnail)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            },
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).background(SkColors.ItemLockedBg, SkShapes.Pill),
            contentAlignment = Alignment.Center,
        ) {
            CompanionView(
                kind,
                progress.outfitFor(kind),
                Modifier
                    .padding(SkDimens.GapXS)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .alpha(LOCKED_ALPHA),
                celebration =
                    if (waving) {
                        remember(
                            waves,
                        ) { CompanionCelebration(newOutfit = null, jump = true) }
                    } else {
                        null
                    },
            )
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            if (starsUnlock) {
                Pill("3", icon = SkIcons.StarOn)
            } else {
                Box(
                    Modifier.background(SkColors.Surface, SkShapes.Pill).padding(SkDimens.GapXS),
                ) { SkIcon(SkIcons.Lock, SkDimens.SmallIcon) }
            }
        }
    }
}

@Composable
private fun ClockOnlyChoice(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val name = stringResource(companionName(CompanionKind.NONE))
    Box(
        Modifier
            .size(SkDimens.CompanionThumbnail)
            .background(SkColors.Surface, SkShapes.Pill)
            .border(
                if (selected) SkDimens.SelectionBorder else SkDimens.BorderThin,
                selectionColor(selected),
                SkShapes.Pill,
            ).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        SkIcon(SkIcons.Clock, SkDimens.MenuIcon * 2)
    }
}

/** L2: the friend asks for a name. Skip keeps the friend's default name. */
@Composable
internal fun NameStep(
    kind: CompanionKind,
    progress: Progress,
    ready: Boolean,
    say: (OnboardingLine) -> Unit,
    onNext: () -> Unit,
) {
    val app = LocalAppViewModel.current
    SayOnce(OnboardingLine.NAME, ready, say)
    // A companion that arrives after the first frame gets its own field, never the previous name.
    val editor = key(kind) { rememberNameEditor(progress.nameFor(kind)) }
    var saving by remember { mutableStateOf(false) }
    ChildStepScaffold(
        line = stringResource(OnboardingLine.NAME.text),
        onListenAgain = { say(OnboardingLine.NAME) },
        actions = {
            PrimaryAction(stringResource(R.string.onboarding_name_done), {
                saving = true
                app.setName(kind, editor.text.toString().trim()) { ok ->
                    saving = false
                    if (ok) onNext()
                }
            }, enabled = !saving)
            SkButton(stringResource(R.string.onboarding_skip), onNext, Modifier.fillMaxWidth(), enabled = !saving)
        },
    ) {
        CompanionView(kind, progress.outfitFor(kind), Modifier.widthIn(max = SkDimens.CompanionPreview).fillMaxWidth())
        NameField(editor)
    }
}

/** L3: a free clock. Letting go of a hand says the time; Continue appears after the first move. */
@Composable
internal fun TryStep(
    h24: Boolean,
    soundOn: Boolean,
    speechAvailable: Boolean,
    ready: Boolean,
    say: (OnboardingLine) -> Unit,
    onNext: () -> Unit,
) {
    val app = LocalAppViewModel.current
    val res = LocalResources.current
    val confetti = LocalConfetti.current
    SayOnce(OnboardingLine.SPIN, ready, say)
    var time by rememberSaveable { mutableIntStateOf(ClockTime.start(h24)) }
    val command = remember { ClockCommand(time) }
    var moved by rememberSaveable { mutableStateOf(false) }
    val anchor = remember { mutableStateOf(Offset.Zero) }
    ChildStepScaffold(
        line = stringResource(OnboardingLine.SPIN.text),
        onListenAgain = { say(OnboardingLine.SPIN) },
        section = Section.EXPLORE,
        actions = {
            if (moved) {
                Box(Modifier.fillMaxWidth().confettiAnchor { anchor.value = it }) {
                    PrimaryAction(stringResource(R.string.onboarding_try_continue), {
                        confetti?.burst(anchor.value)
                        onNext()
                    })
                }
            }
        },
    ) {
        ClockFace(
            command = command,
            modifier = Modifier.widthIn(max = SkDimens.ClockMax).fillMaxWidth(),
            period = ClockTime.period(h24),
            step = TRY_STEP,
            interactive = true,
            onChange = {
                // A press and release on a hand reports the same time; only a real change opens Continue.
                if (it != time) moved = true
                time = it
            },
            onSettle = { if (soundOn && speechAvailable) app.speak(spokenTime(res, time, h24)) },
        )
        TimeReadout(time, h24, speechAvailable, app::speak, Modifier.fillMaxWidth())
    }
}

/** L4: the first goal. Nothing is granted here; the gift shows what the first star will bring. */
@Composable
internal fun GoalStep(
    kind: CompanionKind,
    progress: Progress,
    access: AccessPolicy,
    ready: Boolean,
    say: (OnboardingLine) -> Unit,
    onFinish: () -> Unit,
) {
    val line = if (kind == CompanionKind.NONE) OnboardingLine.GOAL_CLOCK else OnboardingLine.GOAL
    SayOnce(line, ready, say)
    val reward = Wardrobe.firstReward(kind, access)
    ChildStepScaffold(
        line = stringResource(line.text),
        onListenAgain = { say(line) },
        actions = { PrimaryAction(stringResource(R.string.onboarding_goal_start), onFinish) },
    ) {
        if (kind != CompanionKind.NONE) {
            CompanionView(
                kind,
                progress.outfitFor(kind),
                Modifier.widthIn(max = SkDimens.CompanionPreview).fillMaxWidth(),
            )
        }
        if (reward != null) {
            val description = pluralStringResource(R.plurals.onboarding_gift, reward.star, reward.star)
            Row(
                Modifier
                    .background(SkColors.CompanionSurface, SkShapes.Card)
                    .padding(SkDimens.GapM)
                    .clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(SkDimens.GapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkIcon(SkIcons.Gift, SkDimens.RewardArt)
                Pill(reward.star.toString(), icon = SkIcons.StarOn, large = true)
            }
        }
        StarTotalPill(progress.totalStars)
    }
}

private const val LOCKED_ALPHA = 0.45f
private const val TRY_STEP = 5
