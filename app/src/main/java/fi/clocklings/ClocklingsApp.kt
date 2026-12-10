package fi.clocklings

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import fi.clocklings.audio.Sound
import fi.clocklings.audio.greetingVoice
import fi.clocklings.domain.AccessPolicy
import fi.clocklings.domain.Lessons
import fi.clocklings.domain.OnboardingStage
import fi.clocklings.domain.OnboardingStep
import fi.clocklings.domain.Progress
import fi.clocklings.domain.Settings
import fi.clocklings.domain.startStep
import fi.clocklings.ui.AppViewModel
import fi.clocklings.ui.LocalAppViewModel
import fi.clocklings.ui.LocalClockTime
import fi.clocklings.ui.LocalSharedTransitionScope
import fi.clocklings.ui.appearance.AppearanceScreen
import fi.clocklings.ui.appearance.LocalCompanionOutfit
import fi.clocklings.ui.appearance.LocalPersonalization
import fi.clocklings.ui.ask.AskScreen
import fi.clocklings.ui.challenge.ChallengeRoute
import fi.clocklings.ui.companion.WardrobeScreen
import fi.clocklings.ui.components.ConfettiHost
import fi.clocklings.ui.components.LoadingScreen
import fi.clocklings.ui.freeclock.FreeClockScreen
import fi.clocklings.ui.game.GameRoute
import fi.clocklings.ui.game.ResultScreen
import fi.clocklings.ui.home.HomeDestination
import fi.clocklings.ui.home.HomeScreen
import fi.clocklings.ui.intro.IntroGreetingVoiceEffect
import fi.clocklings.ui.intro.IntroOverlay
import fi.clocklings.ui.intro.coveredByIntro
import fi.clocklings.ui.lesson.LessonListScreen
import fi.clocklings.ui.lesson.LessonRoute
import fi.clocklings.ui.levels.LevelsScreen
import fi.clocklings.ui.locale.AppLocaleProvider
import fi.clocklings.ui.locale.LocalAppLanguage
import fi.clocklings.ui.navigationTransition
import fi.clocklings.ui.onboarding.OnboardingLine
import fi.clocklings.ui.onboarding.OnboardingNav
import fi.clocklings.ui.onboarding.OnboardingRoute
import fi.clocklings.ui.onboarding.rememberLinePlayer
import fi.clocklings.ui.parent.ParentScreen
import fi.clocklings.ui.rememberReduceMotion
import fi.clocklings.ui.settings.LanguageScreen
import fi.clocklings.ui.settings.SettingsScreen
import fi.clocklings.ui.theme.ClocklingsTheme

@Composable
// Keep all Navigation 3 route bindings visible in one declarative graph.
@Suppress("LongMethod")
fun ClocklingsApp(
    modifier: Modifier = Modifier,
    container: AppServices = (LocalContext.current.applicationContext as ClocklingsApplication).container,
    app: AppViewModel = viewModel(factory = viewModelFactory { initializer { AppViewModel(container) } }),
    onStartupReady: () -> Unit = {},
) {
    val activity = LocalActivity.current
    AppLocaleProvider(container.repository, onStartupErrorReady = onStartupReady) {
        val language = LocalAppLanguage.current
        DisposableEffect(language) {
            app.services.setSpeechLanguage(language)
            onDispose { app.stopSpeech() }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.services.refreshSpeech() }
        ClocklingsTheme {
            Box(modifier.fillMaxSize()) {
                val progress by app.progress.collectAsStateWithLifecycle()
                val settings by app.settings.collectAsStateWithLifecycle()
                val purchase by app.purchaseState.collectAsStateWithLifecycle()
                val access = AccessPolicy(purchase.fullAccess)
                val savedProgress = progress
                val savedSettings = settings
                if (savedProgress == null || savedSettings == null || purchase.loading) {
                    LoadingScreen()
                    return@Box
                }
                // These are display values only. Ownership changes never rewrite saved choices.
                val p =
                    savedProgress.copy(
                        outfits =
                            savedProgress.outfits.mapValues { (kind, outfit) ->
                                access.displayedOutfit(kind, outfit, savedProgress.totalStars)
                            },
                    )
                val s =
                    savedSettings.copy(
                        personalization =
                            savedSettings.personalization.copy(
                                companion =
                                    access.displayedCompanion(
                                        savedSettings.personalization.companion,
                                        p.totalStars,
                                    ),
                            ),
                    )
                val speech by app.speechAvailable.collectAsStateWithLifecycle()
                CompositionLocalProvider(
                    LocalAppViewModel provides app,
                    LocalPersonalization provides s.personalization,
                    LocalCompanionOutfit provides p.outfitFor(s.personalization.companion),
                ) {
                    ConfettiHost {
                        // Aloitusnäkymä jokaisella käynnistyksellä; ei palaa näkyviin, kun näkymä luodaan uudelleen.
                        var introDone by rememberSaveable { mutableStateOf(false) }
                        // Settings, ownership and the home content are ready here; wait for the overlay too.
                        ReportDrawnWhen { introDone }
                        SideEffect(onStartupReady)
                        val backStack =
                            rememberNavBackStack(ScreenSavedState, initialScreen(savedSettings, savedProgress))
                        SettleSkippedOnboarding(savedSettings.onboarding, savedProgress)
                        val usage = container.usage
                        // Stop the old screen's speech before the next ViewModel can start its narration.
                        val nav =
                            remember(backStack, app, usage) {
                                Navigator(
                                    backStack,
                                    beforeNavigate = app::beforeNavigate,
                                    onDestinationChanged = { destination ->
                                        destination.usageMetric()?.let(usage::count)
                                    },
                                ) { app.access }
                            }
                        // Ignore repeated or delayed callbacks from a destination that has already left.
                        val go = { from: Screen, screen: Screen ->
                            nav.ifCurrent(from) {
                                app.play(Sound.POP)
                                nav.push(screen)
                            }
                        }
                        val back = { from: Screen ->
                            nav.ifCurrent(from) {
                                app.play(Sound.POP)
                                nav.pop()
                            }
                        }
                        val playLevel = { from: Screen, level: Int, replaceTop: Boolean ->
                            nav.ifCurrent(from) {
                                app.play(Sound.POP)
                                app.startLevel(level)?.let { nav.startLevel(level, it, replaceTop) }
                            }
                        }
                        // The Learn tile tip right after the onboarding; shown once, never restored on a later launch.
                        var learnHint by rememberSaveable { mutableStateOf(false) }
                        val say = rememberLinePlayer(s.sound, speech)
                        LaunchedEffect(learnHint) { if (learnHint) say(OnboardingLine.START) }
                        val onboardingNav = { from: Screen.Onboarding ->
                            // Navigation goes ahead even if saving the stage fails: at worst the onboarding repeats.
                            OnboardingNav(
                                push = { step ->
                                    nav.ifCurrent(from) {
                                        app.play(Sound.POP)
                                        nav.push(Screen.Onboarding(step))
                                    }
                                },
                                toHandoff = {
                                    nav.ifCurrent(
                                        from,
                                    ) { nav.resetTo(Screen.Onboarding(OnboardingStep.HANDOFF)) }
                                },
                                toChild = {
                                    nav.ifCurrent(from) {
                                        app.advanceOnboarding(OnboardingStage.ADULT_DONE)
                                        nav.resetTo(Screen.Onboarding(OnboardingStep.CHOOSE))
                                    }
                                },
                                finish = {
                                    nav.ifCurrent(from) {
                                        app.advanceOnboarding(OnboardingStage.DONE)
                                        learnHint = true
                                        nav.resetTo(Screen.Home)
                                    }
                                },
                            )
                        }
                        val reducedMotion = rememberReduceMotion()
                        SharedTransitionLayout {
                            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                                NavDisplay(
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    transitionSpec = { navigationTransition(reducedMotion) },
                                    popTransitionSpec = { navigationTransition(reducedMotion, back = true) },
                                    predictivePopTransitionSpec = { edge ->
                                        navigationTransition(reducedMotion, back = true, predictiveEdge = edge)
                                    },
                                    backStack = backStack,
                                    modifier = Modifier.coveredByIntro(!introDone),
                                    onBack = { nav.pop() },
                                    entryDecorators =
                                        listOf(
                                            rememberSaveableStateHolderNavEntryDecorator(),
                                            rememberViewModelStoreNavEntryDecorator(),
                                        ),
                                    entryProvider =
                                        entryProvider {
                                            entry<Screen.Home> {
                                                HomeScreen(p, s, onOpen = { destination ->
                                                    go(
                                                        Screen.Home,
                                                        when (destination) {
                                                            HomeDestination.KOULU -> {
                                                                Screen.LessonList
                                                            }

                                                            HomeDestination.VAPAA -> {
                                                                Screen.FreeClock
                                                            }

                                                            HomeDestination.PELAA -> {
                                                                Screen.Levels
                                                            }

                                                            HomeDestination.KYSY -> {
                                                                Screen.Ask
                                                            }

                                                            HomeDestination.NUKKE -> {
                                                                Screen.Personalize
                                                            }

                                                            HomeDestination.ASUT -> {
                                                                Screen.Wardrobe
                                                            }

                                                            HomeDestination.SETTINGS -> {
                                                                Screen.Settings
                                                            }
                                                        },
                                                    )
                                                }, learnHint = learnHint, onLearnHintDismiss = { learnHint = false })
                                            }
                                            entry<Screen.Settings> {
                                                SettingsScreen(
                                                    s,
                                                    speech,
                                                    { go(Screen.Settings, Screen.Language) },
                                                    { back(Screen.Settings) },
                                                    onParent = { go(Screen.Settings, Screen.Parent) },
                                                )
                                            }
                                            entry<Screen.Parent> {
                                                ParentScreen(
                                                    purchase,
                                                    onPurchase = { activity?.let(container.purchases::buy) },
                                                    onRestore = container.purchases::restore,
                                                    onRetry = container.purchases::refresh,
                                                    onBack = { back(Screen.Parent) },
                                                    usage = usage,
                                                )
                                            }
                                            entry<Screen.Language> { LanguageScreen({ back(Screen.Language) }) }
                                            entry<Screen.FreeClock> {
                                                FreeClockScreen(s.h24, s.help, speech, { back(Screen.FreeClock) })
                                            }
                                            entry<Screen.Ask> { AskScreen(s.h24, s.help, speech, { back(Screen.Ask) }) }
                                            entry<Screen.Wardrobe> {
                                                val kind = s.personalization.companion
                                                WardrobeScreen(
                                                    kind,
                                                    p,
                                                    s.personalization.styleFor(kind).color,
                                                    { back(Screen.Wardrobe) },
                                                    onParent = { go(Screen.Wardrobe, Screen.Parent) },
                                                )
                                            }
                                            entry<Screen.Personalize> {
                                                AppearanceScreen(
                                                    s.personalization,
                                                    p,
                                                    { go(Screen.Personalize, Screen.Wardrobe) },
                                                    { back(Screen.Personalize) },
                                                    onParent = { go(Screen.Personalize, Screen.Parent) },
                                                )
                                            }
                                            entry<Screen.LessonList> {
                                                LessonListScreen(
                                                    s.h24,
                                                    p,
                                                    access,
                                                    onPlayLevel = { playLevel(Screen.LessonList, it, false) },
                                                    onOpen = { go(Screen.LessonList, Screen.Lesson(listOf(it))) },
                                                    onBack = { back(Screen.LessonList) },
                                                    onParent = { go(Screen.LessonList, Screen.Parent) },
                                                )
                                            }
                                            entry<Screen.Lesson> { key ->
                                                nav.AccessibleScreen(key, access) {
                                                    LessonRoute(
                                                        key = key,
                                                        speechAvailable = speech,
                                                        onLeave = { nav.ifCurrent(key) { nav.pop() } },
                                                        onStartGame = { level ->
                                                            nav.ifCurrent(key) {
                                                                nav.replace(
                                                                    Screen.Game(level, round = System.nanoTime()),
                                                                )
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                            entry<Screen.Levels> {
                                                LevelsScreen(
                                                    progress = p,
                                                    access = access,
                                                    onPlay = { playLevel(Screen.Levels, it, false) },
                                                    onLesson = {
                                                        go(Screen.Levels, Screen.Lesson(Lessons.levelLessons[it]))
                                                    },
                                                    onChallenge = { go(Screen.Levels, Screen.Challenge) },
                                                    onBack = { back(Screen.Levels) },
                                                    onParent = { go(Screen.Levels, Screen.Parent) },
                                                )
                                            }
                                            entry<Screen.Game> { key ->
                                                nav.AccessibleScreen(key, access) {
                                                    GameRoute(
                                                        key,
                                                        s.h24,
                                                        s.help,
                                                        onBack = { back(key) },
                                                        onFinish = { result ->
                                                            nav.ifCurrent(key) { nav.replace(result) }
                                                        },
                                                    )
                                                }
                                            }
                                            entry<Screen.Result> { key ->
                                                ResultScreen(
                                                    access = access,
                                                    result = key,
                                                    outfit = p.outfitFor(s.personalization.companion),
                                                    onPlayAgain = {
                                                        nav.ifCurrent(key) {
                                                            app.play(Sound.POP)
                                                            nav.replace(
                                                                Screen.Game(key.level, round = System.nanoTime()),
                                                            )
                                                        }
                                                    },
                                                    onNextLevel = { playLevel(key, key.level + 1, true) },
                                                    onDress = {
                                                        nav.ifCurrent(key) {
                                                            app.play(Sound.POP)
                                                            nav.replace(Screen.Wardrobe)
                                                        }
                                                    },
                                                    onLevels = {
                                                        nav.ifCurrent(key) {
                                                            app.play(Sound.POP)
                                                            nav.popTo(Screen.Levels)
                                                        }
                                                    },
                                                    onSound = app::play,
                                                    canReplay = access.level(key.level),
                                                    canContinue = access.level(key.level + 1),
                                                )
                                            }
                                            entry<Screen.Onboarding> { key ->
                                                OnboardingRoute(
                                                    key.step,
                                                    purchase,
                                                    s,
                                                    p,
                                                    access,
                                                    speech,
                                                    ready = introDone,
                                                    onBuy = { activity?.let(container.purchases::buy) },
                                                    onRetry = container.purchases::refresh,
                                                    nav = onboardingNav(key),
                                                )
                                            }
                                            entry<Screen.Challenge> {
                                                nav.AccessibleScreen(Screen.Challenge, access) {
                                                    ChallengeRoute(s.h24, s.help, { back(Screen.Challenge) })
                                                }
                                            }
                                        },
                                )
                            }
                        }
                        val readClock = LocalClockTime.current
                        val introTime = rememberSaveable { readClock() }
                        CompositionLocalProvider(LocalClockTime provides { introTime }) {
                            if (!introDone) {
                                IntroOverlay(
                                    onTick = { app.play(Sound.INTRO) },
                                    onDone = { introDone = true },
                                )
                            }
                            IntroGreetingVoiceEffect(active = backStack.last() == Screen.Home) { greeting ->
                                app.play(greetingVoice(greeting))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Navigator.AccessibleScreen(
    screen: Screen,
    access: AccessPolicy,
    content: @Composable () -> Unit,
) {
    if (screen.accessibleDestination(access) == screen) {
        content()
    } else {
        LaunchedEffect(screen, access) { ifCurrent(screen) { replace(screen) } }
    }
}

/** An install with progress from before the onboarding skips it for good, also after Start over. */
@Composable
internal fun SettleSkippedOnboarding(
    stage: OnboardingStage,
    progress: Progress,
) {
    val app = LocalAppViewModel.current
    // Re-checked when the saved data changes, so a store that is read only later still gets the skip.
    val skipped = stage != OnboardingStage.DONE && startStep(stage, progress) == null
    LaunchedEffect(skipped) {
        if (skipped) app.advanceOnboarding(OnboardingStage.DONE)
    }
}

/** A fresh launch starts in the onboarding until it is done; a restored back stack still wins. */
internal fun initialScreen(
    settings: Settings,
    progress: Progress,
): Screen = startStep(settings.onboarding, progress)?.let(Screen::Onboarding) ?: Screen.Home

private fun Screen.usageMetric(): String? =
    when (this) {
        Screen.Home -> "screen.home"
        Screen.LessonList -> "screen.lessons"
        Screen.Levels -> "screen.levels"
        Screen.FreeClock -> "screen.free_clock"
        Screen.Ask -> "screen.play_together"
        Screen.Wardrobe -> "screen.wardrobe"
        Screen.Personalize -> "screen.personalize"
        Screen.Settings -> "screen.settings"
        Screen.Parent -> "screen.parent"
        Screen.Challenge -> "screen.challenge"
        is Screen.Result -> "screen.result"
        is Screen.Game, is Screen.Lesson, is Screen.Onboarding, Screen.Language -> null
    }
