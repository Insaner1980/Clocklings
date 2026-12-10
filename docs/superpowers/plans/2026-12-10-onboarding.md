# First-run Onboarding Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show a one-time onboarding on first launch: four adult screens (promise, how it works, trust, free or full), a handoff screen, and four narrated child screens (choose, name, try the clock, first goal), ending on Home with the Learn card highlighted.

**Architecture:** Onboarding steps are `Screen.Onboarding(step)` destinations on the existing Navigation 3 back stack. A persisted `OnboardingStage` in `Settings` decides the start destination after the logo intro. Pure domain functions decide start step, step order and the first reward. UI lives in `ui/onboarding/`. The adult gate is extracted from `ParentScreen` and shared.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation 3, Preferences DataStore, Robolectric + Compose UI tests (JVM), existing Play Billing wrapper (`Purchases`).

**Spec:** `docs/superpowers/specs/2026-12-10-onboarding-design.md`. Approved mockup: `.superpowers/brainstorm/1280-1796890694/content/onboarding-flow-v2.html`. Narration texts: `docs/audio/voice-lines.md` lines 15 to 22.

## Global Constraints

- Branch `codex/onboarding`. **No commits, pushes or PRs**: the owner commits. Each task ends with its checks, not a commit.
- Run Gradle only from `C:\Dev\Clocklings` with `--no-daemon`.
- All UI copy in string resources for all seven languages: `values` (en), `values-fi`, `values-sv`, `values-de`, `values-fr`, `values-es`, `values-pt-rBR`. Put new strings in a new file `strings_onboarding.xml` in each folder. Write each language idiomatically. The Finnish A1 headline is exactly "Kello tutuksi leikkien".
- Identifiers, file names and code comments in English.
- Never use `·`, `•` or ` | ` as separators. No colored left-edge stripes on cards. Use pills, layout, color or weight instead.
- Use existing tokens (`SkColors`, `SkDimens`, `SkType`, `SkShapes`, `Motion`) and components (`ScreenScaffold`, `SkButton`, `FlatPanel`, `CompanionView`, `ClockFace`, `NameField`, `StarIcon`). No new dependencies.
- No purchase, price or adult reference anywhere in the child steps (CHOOSE, NAME, TRY, GOAL) or on Home.
- No star is awarded by onboarding. `AccessPolicy`, item star requirements and EUR 6.99 are unchanged.
- Layout must work at 320 dp width, 200 % font scale, and both together. TalkBack reaches every control. Respect reduced motion.

## Review Focus

1. **Cold restart after the handoff** must open CHOOSE, never an adult screen: test in Task 1 (`startStep`) and Task 3 (initial stack).
2. **Purchase completes, is cancelled, or is pending on OFFER** must leave the adult on OFFER with the status, or continue to HANDOFF only when `fullAccess` turns true: test in Task 6.
3. **Price unavailable** (`localizedPrice == null` or `canPurchase == false`): the unlock button is hidden and Start free still works: test in Task 6.
4. **Existing test installs with progress** must open Home, not the onboarding: test in Task 1.
5. **Back on HANDOFF and CHOOSE** must do nothing (no return to OFFER): test in Task 3.

---

### Task 1: Onboarding domain

**Files:**
- Create: `app/src/main/java/fi/clocklings/domain/Onboarding.kt`
- Modify: `app/src/main/java/fi/clocklings/domain/Wardrobe.kt` (add `firstReward`)
- Test: `app/src/test/java/fi/clocklings/domain/OnboardingTest.kt`

**Interfaces:**
- Produces:
  - `enum class OnboardingStage { NOT_STARTED, ADULT_DONE, DONE }`
  - `@Serializable enum class OnboardingStep { PROMISE, HOW, TRUST, OFFER, HANDOFF, CHOOSE, NAME, TRY, GOAL }` with `val isAdult: Boolean` (true for PROMISE..OFFER)
  - `fun startStep(stage: OnboardingStage, progress: Progress): OnboardingStep?` (null means open Home)
  - `fun OnboardingStep.next(kind: CompanionKind): OnboardingStep?` (NAME is skipped for `CompanionKind.NONE`; GOAL returns null)
  - `fun OnboardingStage.advancedTo(target: OnboardingStage): OnboardingStage` (never moves backwards: returns the later of the two)
  - `fun Wardrobe.firstReward(kind: CompanionKind, access: AccessPolicy): Item?`: the item with the smallest `star > 0` among `itemsFor(kind)` for which `access.itemContent(item)` is true; ties keep `itemsFor` order; null for kinds without items.

- [ ] **Step 1: Write the failing tests** in `OnboardingTest`:

```kotlin
@Test fun freshInstallStartsAtPromise() =
    assertEquals(OnboardingStep.PROMISE, startStep(OnboardingStage.NOT_STARTED, Progress()))
@Test fun afterHandoffRestartsAtChoose() =
    assertEquals(OnboardingStep.CHOOSE, startStep(OnboardingStage.ADULT_DONE, Progress()))
@Test fun doneOpensHome() = assertNull(startStep(OnboardingStage.DONE, Progress()))
@Test fun installWithStarsOpensHome() =
    assertNull(startStep(OnboardingStage.NOT_STARTED, Progress(stars = listOf(1, 0, 0, 0, 0))))
@Test fun installWithLessonsOpensHome() =
    assertNull(startStep(OnboardingStage.NOT_STARTED, Progress(lessonsDone = setOf("viisarit"))))
@Test fun savedNameAloneDoesNotSkip() =
    assertEquals(OnboardingStep.CHOOSE,
        startStep(OnboardingStage.ADULT_DONE, Progress().withName(CompanionKind.HUMAN, "Aino")))
@Test fun stepOrder() {
    assertEquals(OnboardingStep.HANDOFF, OnboardingStep.OFFER.next(CompanionKind.HUMAN))
    assertEquals(OnboardingStep.NAME, OnboardingStep.CHOOSE.next(CompanionKind.CAT))
    assertEquals(OnboardingStep.TRY, OnboardingStep.CHOOSE.next(CompanionKind.NONE))
    assertNull(OnboardingStep.GOAL.next(CompanionKind.HUMAN))
}
@Test fun stageNeverMovesBack() =
    assertEquals(OnboardingStage.DONE, OnboardingStage.DONE.advancedTo(OnboardingStage.ADULT_DONE))
@Test fun firstRewards() {
    val free = AccessPolicy(fullAccess = false)
    assertEquals("dress-pilkku", Wardrobe.firstReward(CompanionKind.HUMAN, free)?.id)
    assertEquals("cat-head-bow", Wardrobe.firstReward(CompanionKind.CAT, free)?.id)
    assertEquals(1, Wardrobe.firstReward(CompanionKind.HUMAN, AccessPolicy(fullAccess = true))?.star)
    assertNull(Wardrobe.firstReward(CompanionKind.NONE, free))
}
```

Adjust the `Progress(...)` constructor arguments to the real parameter names in `domain/Progress.kt` if they differ; keep the assertions.

- [ ] **Step 2: Run, expect compile failure**

Run: `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.domain.OnboardingTest"`
Expected: FAIL (unresolved `OnboardingStage`).

- [ ] **Step 3: Implement** the Produces list. `startStep`: DONE → null; any stars or any completed lesson → null; ADULT_DONE → CHOOSE; NOT_STARTED → PROMISE.

- [ ] **Step 4: Run the same command.** Expected: PASS. Also run `WardrobeTest` and `AccessPolicyTest`: PASS.

---

### Task 2: Persist the stage

**Files:**
- Modify: `app/src/main/java/fi/clocklings/domain/Progress.kt` (`Settings` gets `val onboarding: OnboardingStage = OnboardingStage.NOT_STARTED`)
- Modify: `app/src/main/java/fi/clocklings/data/ProgressRepository.kt` (key `stringPreferencesKey("onboarding_stage")`, read with fallback NOT_STARTED, write in `write(settings)`)
- Modify: `app/src/main/java/fi/clocklings/ui/AppViewModel.kt`
- Test: `app/src/test/java/fi/clocklings/data/ProgressRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 `OnboardingStage`, `advancedTo`.
- Produces: `fun AppViewModel.advanceOnboarding(stage: OnboardingStage, onResult: (Boolean) -> Unit = {})` using the existing private `updateSettings`, applying `advancedTo`.

- [ ] **Step 1: Failing tests** in `ProgressRepositoryTest` (follow its `InMemoryPreferencesStore` pattern):
  - `onboardingStageRoundTrips`: `updateSettings { it.copy(onboarding = ADULT_DONE) }` then `settings.first().onboarding == ADULT_DONE`.
  - `unknownOnboardingValueFallsBackToNotStarted`: store raw string `"BOGUS"` under `onboarding_stage`, expect `NOT_STARTED`.
  - `resetProgressKeepsOnboardingStage`: set DONE, `resetProgress()`, expect DONE.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.data.ProgressRepositoryTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** the field, key and `advanceOnboarding`.
- [ ] **Step 4: Run the same command, then the full** `:app:testDebugUnitTest`. Expected: PASS (existing tests unaffected by the new default).

---

### Task 3: Navigation and start destination

**Files:**
- Modify: `app/src/main/java/fi/clocklings/Screen.kt` (add `@Serializable data class Onboarding(val step: OnboardingStep) : Screen`, register in `ScreenSavedState`)
- Modify: `app/src/main/java/fi/clocklings/Navigator.kt` (add `resetTo`; `accessibleDestination` returns `this` for `Onboarding`)
- Modify: `app/src/main/java/fi/clocklings/ClocklingsApp.kt` (initial stack, `entry<Screen.Onboarding>`, `usageMetric` returns null for it)
- Test: `app/src/test/java/fi/clocklings/ui/NavigationStateTest.kt`

**Interfaces:**
- Consumes: Task 1 `startStep`, `next`; Task 2 `advanceOnboarding`.
- Produces:
  - `fun Navigator.resetTo(screen: Screen)`: clears the stack and leaves only `screen`, through the existing `navigate {}` wrapper.
  - `fun initialScreen(settings: Settings, progress: Progress): Screen` in `ClocklingsApp.kt` (internal): `startStep(...)?.let(Screen::Onboarding) ?: Screen.Home`, passed to `rememberNavBackStack(ScreenSavedState, initialScreen(savedSettings, savedProgress))`. Saved back stacks still win on recreation.
  - Navigation rules used by Tasks 6 and 7: adult steps PROMISE..OFFER are pushed (`nav.push`), so back returns one step. Leaving OFFER uses `resetTo(Onboarding(HANDOFF))`. The handoff button calls `advanceOnboarding(ADULT_DONE)` then `resetTo(Onboarding(CHOOSE))`. Child steps after CHOOSE are pushed. GOAL's button calls `advanceOnboarding(DONE)` then `resetTo(Screen.Home)`.
  - HANDOFF and CHOOSE install `BackHandler(enabled = true) {}` so back does nothing.

- [ ] **Step 1: Failing tests** in `NavigationStateTest`:
  - Add `Screen.Onboarding(OnboardingStep.TRY)` to the saver round-trip list in `everyDestinationAndPayloadSurvivesTheActualBackStackSaver`.
  - `resetToLeavesOnlyTheTarget`: stack `[Onboarding(PROMISE), Onboarding(HOW), Onboarding(OFFER)]`, `resetTo(Onboarding(HANDOFF))`, assert stack equals `[Onboarding(HANDOFF)]`.
  - `initialScreenFollowsStage`: `initialScreen(Settings(onboarding = ADULT_DONE), Progress())` equals `Screen.Onboarding(OnboardingStep.CHOOSE)`; with `DONE` equals `Screen.Home`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.NavigationStateTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** For now `entry<Screen.Onboarding>` calls `OnboardingRoute(key.step, ...)` from Task 6; until then a placeholder `Text(step.name)` keeps the build green and is replaced in Task 6.
- [ ] **Step 4: Run** the same test, then `NavigationFlowTest`, `AccessNavigationTest`, `LocalAppFlowTest`. Expected: PASS. If an existing flow test starts from a fresh store and now lands on PROMISE, set `onboarding = DONE` in that test's setup; do not weaken its assertions.
- [ ] **Step 5: Back-behavior test** `backOnHandoffAndChooseDoesNothing` (Robolectric Compose, `createAndroidComposeRule<ComponentActivity>`): render the onboarding route at HANDOFF, press back via `activity.onBackPressedDispatcher.onBackPressed()`, assert the HANDOFF title is still displayed; same for CHOOSE. (Add this once Task 6 and 7 screens exist; list it here because Task 3 owns the rule.)

---

### Task 4: Shared adult gate

**Files:**
- Create: `app/src/main/java/fi/clocklings/ui/parent/AdultGate.kt` (move `AdultGate`, `GateAnswerField`, `GateQuestion`, `newGateQuestion` and the `GATE_*` constants here, `internal`)
- Modify: `app/src/main/java/fi/clocklings/ui/parent/ParentScreen.kt` (use the moved gate; make `PurchaseStatus.message()` `internal`)
- Test: existing `app/src/test/java/fi/clocklings/ui/ParentScreenTest.kt`

**Interfaces:**
- Produces: `@Composable internal fun AdultGate(onContinue: () -> Unit, onCancel: () -> Unit, nextInt: (Int, Int) -> Int = Random.Default::nextInt)` and `internal fun PurchaseStatus.message(): Int`.

- [ ] **Step 1: Move the code** without behavior changes.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.ParentScreenTest"`. Expected: PASS unchanged.

---

### Task 5: Strings and narration lines

**Files:**
- Create: `app/src/main/res/values{,-fi,-sv,-de,-fr,-es,-pt-rBR}/strings_onboarding.xml`
- Create: `app/src/main/java/fi/clocklings/ui/onboarding/OnboardingLine.kt`
- Test: `app/src/test/java/fi/clocklings/ui/OnboardingStringsTest.kt`

**Interfaces:**
- Produces:
  - `enum class OnboardingLine(@StringRes val text: Int) { CHOOSE, NAME, SPIN, GOAL, GOAL_CLOCK, START, LATER, THREE_STARS }` with texts `onboarding_line_choose` and so on.
  - `fun OnboardingLine.voice(): Sound?` returning `null` for every line until Task 10.
  - `@Composable fun rememberLinePlayer(soundOn: Boolean, speechAvailable: Boolean): (OnboardingLine) -> Unit`: plays `voice()` with `app.play` when it is non-null; otherwise, if `soundOn && speechAvailable`, calls `app.speak(stringResource text)`. Resolve the strings in composition, not in the callback.

Keys (en, then fi; the other five languages written idiomatically by the implementer; child lines must match `voice-lines.md` lines 15 to 22 exactly):

| Key | en | fi |
| --- | --- | --- |
| `onboarding_skip` | Skip | Ohita |
| `onboarding_continue` | Continue | Jatka |
| `onboarding_free_tag` | Free | Ilmainen |
| `onboarding_promise_title` | Telling time, the playful way | Kello tutuksi leikkien |
| `onboarding_promise_body` | Clocklings teaches your child the analog clock in small steps, from whole hours to minutes. | Clocklings opettaa lapsellesi viisarikellon pienin askelin, tasatunneista minuutteihin. |
| `onboarding_how_title` | Learn, practise, earn stars | Opi, harjoittele, ansaitse tähtiä |
| `onboarding_how_learn_title` / `_body` | Short lessons / The Listen button reads instructions and times aloud, so little reading is needed. | Lyhyet oppitunnit / Kuuntele-painike lukee ohjeet ja kellonajat ääneen, joten lukutaitoa tarvitaan vähän. |
| `onboarding_how_practice_title` / `_body` | Practice / Read the clock, then set it yourself. A mistake brings a gentle hint. | Harjoittelu / Lue kello ja aseta se itse. Virheestä tulee lempeä vihje. |
| `onboarding_how_rewards_title` / `_body` | Rewards / Stars unlock outfits for your child’s friend. Stars are never spent. | Palkinnot / Tähdet avaavat kaverille asuja. Tähtiä ei koskaan kuluteta. |
| `onboarding_how_together_title` / `_body` | Together / One sets a time, the other guesses. A fun way to practise together. | Yhdessä / Toinen asettaa ajan, toinen arvaa. Hauska tapa harjoitella yhdessä. |
| `onboarding_trust_title` | A calm, safe place to learn | Rauhallinen ja turvallinen paikka oppia |
| `onboarding_trust_ads_title` / `_body` | No ads / Not ever. | Ei mainoksia / Ei koskaan. |
| `onboarding_trust_accounts_title` / `_body` | No accounts / No sign-up needed. | Ei tilejä / Ei rekisteröitymistä. |
| `onboarding_trust_device_title` / `_body` | Stays on this device / Progress is saved on this phone. | Tiedot laitteella / Edistyminen pysyy tässä puhelimessa. |
| `onboarding_trust_purchases_title` / `_body` | Purchases locked / Only an adult can open purchases. | Ostot lukossa / Vain aikuinen pääsee ostoihin. |
| `onboarding_offer_title` | Try it free, unlock it once | Kokeile ilmaiseksi, avaa kerran |
| `onboarding_free_note` | never expires | ei vanhene |
| `onboarding_free_item_1..3` | First lesson and practice / Explore and Play Together / All clock styles, the doll and the cat | Ensimmäinen oppitunti ja harjoitus / Tutki ja Pelaa yhdessä / Kaikki kellotyylit, nukke ja kissa |
| `onboarding_full_name` / `onboarding_full_note` | Full version / one-time purchase | Koko versio / kertaosto |
| `onboarding_full_item_1..3` | All lessons and practice levels / The Minute Challenge / All nine friends and the whole wardrobe | Kaikki oppitunnit ja harjoitukset / Minuuttihaaste / Kaikki yhdeksän kaveria ja koko vaatekaappi |
| `onboarding_start_free` | Start free | Aloita ilmaiseksi |
| `onboarding_unlock` | Unlock full version, %1$s | Avaa koko versio, %1$s |
| `onboarding_offer_note` | No subscription. You can also unlock the full version later from For parents in Settings. | Ei tilausta. Voit avata koko version myöhemmin asetusten Vanhemmille-sivulta. |
| `onboarding_handoff_title` / `_purchased` | All set! / Full version unlocked! | Kaikki valmista! / Koko versio avattu! |
| `onboarding_handoff_body` | Hand the phone to your child. Next, their new friend says hello and shows how the clock works. | Anna puhelin lapselle. Seuraavaksi hänen uusi kaverinsa tervehtii ja näyttää, miten kello toimii. |
| `onboarding_handoff_done` | Done, my child can continue | Valmis, lapsi saa jatkaa |
| `onboarding_line_*` | the eight lines from `voice-lines.md` | same |
| `onboarding_choose_confirm` | This one! | Tämä! |
| `onboarding_name_done` | Done | Valmis |
| `onboarding_try_continue` | Let’s go on! | Jatketaan! |
| `onboarding_goal_start` | Let’s start! | Aloitetaan! |
| `onboarding_listen_again` | Listen again | Kuuntele uudelleen |
| `onboarding_locked` | %1$s, locked | %1$s, lukittu |
| `onboarding_locked_stars` | %1$s, opens with three stars | %1$s, aukeaa kolmella tähdellä |
| `onboarding_gift` | A surprise for %1$d star | Yllätys %1$d tähdellä | (use `plurals` if the language needs it) |
| `onboarding_learn_hint` | Let’s start here! | Aloitetaan tästä! |

The A1 path reuses the existing `level_*` strings and `l_vrk_title`.

- [ ] **Step 1: Failing test** `everyOnboardingStringExistsInEveryLanguage`: for each `AppLanguage`, build a configuration context (same pattern as `NarrationResourcesTest`) and assert every `R.string.onboarding_*` resolves to a non-blank string different from the English one for non-English languages (except proper nouns: none here). Also assert `onboarding_promise_title` in fi equals "Kello tutuksi leikkien".
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.OnboardingStringsTest"`. Expected: FAIL.
- [ ] **Step 3: Add the resources and `OnboardingLine.kt`.** Scan every new string for `·`, `•` and ` | `.
- [ ] **Step 4: Run the same command.** Expected: PASS. Run `LocalizationContentTest` (androidTest, later in Task 9) only on the emulator.

---

### Task 6: Adult screens and purchase

**Files:**
- Create: `app/src/main/java/fi/clocklings/ui/onboarding/OnboardingRoute.kt` (dispatches a step to its screen, wires navigation from Task 3)
- Create: `app/src/main/java/fi/clocklings/ui/onboarding/OnboardingScaffold.kt` (shared frame: four-dot step indicator for adult steps, optional Skip in the top bar, bottom bar for primary and secondary buttons; child variant with speech bubble and Listen-again button)
- Create: `app/src/main/java/fi/clocklings/ui/onboarding/AdultSteps.kt` (`PromiseStep`, `HowStep`, `TrustStep`, `OfferStep`, `HandoffStep`)
- Modify: `app/src/main/java/fi/clocklings/ui/components/Icons.kt` (add four icons for the trust tiles: no ads, no account, device, lock, drawn in the existing `SkIcons` path style)
- Modify: `app/src/main/java/fi/clocklings/ClocklingsApp.kt` (replace the Task 3 placeholder)
- Test: `app/src/test/java/fi/clocklings/ui/OnboardingAdultTest.kt`

**Interfaces:**
- Consumes: Task 3 navigation rules, Task 4 `AdultGate` and `PurchaseStatus.message()`, Task 5 strings, `PurchaseUiState`, `Purchases.buy(activity)`.
- Produces: `@Composable fun OnboardingRoute(step: OnboardingStep, purchase: PurchaseUiState, settings: Settings, progress: Progress, speechAvailable: Boolean, onBuy: () -> Unit, nav: OnboardingNav)` where `data class OnboardingNav(val push: (OnboardingStep) -> Unit, val toHandoff: () -> Unit, val toChild: () -> Unit, val finish: () -> Unit)`. `ClocklingsApp` builds `OnboardingNav` from `nav`, `app.advanceOnboarding` and the rules in Task 3.

Screen behavior (copy and layout per the mockup):
- PROMISE, HOW, TRUST: Skip pushes OFFER. Continue pushes the next step.
- OFFER: two tier cards (full card uses `CompanionSurface` background and a `Primary` outline, no left stripe). Primary button Start free calls `toHandoff`. Secondary button `onboarding_unlock` with `purchase.localizedPrice` is shown only when `!purchase.fullAccess && purchase.canPurchase && purchase.localizedPrice != null`; tapping it shows `AdultGate` in place of the buttons; Continue on the gate calls `onBuy`, Cancel returns to the buttons. While `purchase.busy` the secondary button is disabled. Pending, cancelled and failed statuses show `PurchaseStatus.message()` text in a `FlatPanel`. When `purchase.fullAccess` is true, the tier cards are replaced by `purchase_owned` text and a single Continue that calls `toHandoff`. A `LaunchedEffect(purchase.fullAccess)` that sees false turn true while on OFFER calls `toHandoff`.
- HANDOFF: mascot (`LogoMascot`), title `onboarding_handoff_title_purchased` when `purchase.fullAccess` else `onboarding_handoff_title`, body, button calls `toChild`. Back does nothing.

- [ ] **Step 1: Failing tests** in `OnboardingAdultTest` (`createComposeRule`, render `OfferStep` / `HandoffStep` directly with fakes):
  - `unlockHiddenWithoutPrice`: `PurchaseUiState(localizedPrice = null, canPurchase = false)` → no node with text starting "Unlock full version"; "Start free" displayed and clickable, click invokes `toHandoff` once.
  - `unlockRequiresGate`: price "6,99 €", `canPurchase = true`; click unlock → gate instruction shown, `onBuy` not called; enter the correct product (inject `nextInt` returning fixed values) and continue → `onBuy` called once.
  - `cancelledPurchaseStaysOnOffer`: status CANCELLED → `purchase_cancelled` text displayed, `toHandoff` not called.
  - `fullAccessArrivalContinues`: recompose from `fullAccess = false` to `true` → `toHandoff` called once.
  - `ownedShowsUnlockedAndContinue`: `fullAccess = true` from the start → `purchase_owned` shown, no tier cards.
  - `skipGoesToOffer`: PROMISE Skip → `push(OFFER)`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.OnboardingAdultTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** the files above. Use `AdaptiveContent` or the scaffold's scroll so 320 dp at 200 % scrolls rather than clips; bottom buttons stay visible.
- [ ] **Step 4: Run the same command.** Expected: PASS. Then add Task 3 Step 5 `backOnHandoffAndChooseDoesNothing` for HANDOFF and run it.

---

### Task 7: Child screens

**Files:**
- Create: `app/src/main/java/fi/clocklings/ui/onboarding/ChildSteps.kt` (`ChooseStep`, `NameStep`, `TryStep`, `GoalStep`)
- Test: `app/src/test/java/fi/clocklings/ui/OnboardingChildTest.kt`

**Interfaces:**
- Consumes: Task 1 `next`, `Wardrobe.firstReward`; Task 5 `OnboardingLine`, `rememberLinePlayer`; `AppViewModel.personalize`, `AppViewModel.setName`, `AccessPolicy.companion`, `rememberNameEditor`, `NameField`, `CompanionView`, `ClockFace(onSettle)`, `TimeReadout`.

Screen behavior:
- Each child step plays its line once on first composition (`LaunchedEffect(Unit)`, not again on recreation: guard with `rememberSaveable`) and has a Listen-again icon button (`SkIcons.Listen`, label `onboarding_listen_again`).
- CHOOSE: line CHOOSE. Doll and cat as two large selectable cards (doll preselected unless the saved companion is CAT or NONE). Below, the seven other kinds as small greyed circles and NONE as a selectable small circle. For each locked kind: free version shows a lock badge, content description `onboarding_locked`, tap plays LATER and a short wave (`CompanionCelebration`; none under reduced motion); full version shows a gold `3` plus `StarIcon` badge, description `onboarding_locked_stars`, tap plays THREE_STARS. "This one!" saves via `app.personalize { it.copy(companion = selected) }` and on success pushes `next(selected)`. Back does nothing.
- NAME: line NAME. Large `CompanionView` of the chosen kind, `NameField` with `rememberNameEditor(savedName)`. Done saves via `app.setName(kind, text)` then pushes TRY; Skip pushes TRY without saving.
- TRY: line SPIN. `ClockFace(interactive = true, onChange = { time = it }, onSettle = { moved = true; speakTime() })` starting at `ClockTime.start(settings.h24)`. `speakTime` calls `app.speak(words)` only when `settings.sound && speechAvailable`. `TimeReadout` shows the time in words. "Let's go on!" appears once `moved` is true; tapping it fires the existing confetti host and pushes GOAL.
- GOAL: line GOAL, or GOAL_CLOCK when the companion is NONE. A gift card (`CompanionSurface`, rounded) with a gold pill showing `StarIcon` and `firstReward(kind, access)?.star`; content description `onboarding_gift`. A progress bar of `progress.totalStars` out of 15 (reuse `ProgressSegments` if it fits, otherwise a simple track in `Gold`). No star or item is granted. "Let's start!" calls `finish`.

- [ ] **Step 1: Failing tests** in `OnboardingChildTest` (render steps with a fake `AppViewModel` from `FakeServices`):
  - `freeVersionLocksShowNoStarBadge`: free access → seven nodes with description ending ", locked"; none with "opens with three stars"; no text containing "€", "price", "buy" or the localized unlock string.
  - `fullVersionLocksShowThreeStars`: full access, 0 stars → seven "opens with three stars" descriptions.
  - `chooseSavesCompanionAndSkipsNameForClockOnly`: select NONE, confirm → saved companion NONE, pushed step TRY.
  - `nameSkipDoesNotSave`: Skip → saved name unchanged, pushed TRY.
  - `tryContinueAppearsOnlyAfterMove`: "Let's go on!" absent; perform a drag on the clock (or the accessibility nudge action) and wait for idle → present.
  - `goalGrantsNoStar`: after tapping "Let's start!", `progress.totalStars` unchanged and `finish` called once.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.OnboardingChildTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** `ChildSteps.kt`.
- [ ] **Step 4: Run the same command.** Expected: PASS. Then add the CHOOSE case of `backOnHandoffAndChooseDoesNothing` and run it.

---

### Task 8: Home hint and full flow

**Files:**
- Modify: `app/src/main/java/fi/clocklings/ui/home/HomeScreen.kt` (new parameter `learnHint: Boolean = false`, `onLearnHintDone: () -> Unit = {}`)
- Modify: `app/src/main/java/fi/clocklings/ClocklingsApp.kt` (`var learnHint by rememberSaveable { mutableStateOf(false) }`, set true in `OnboardingNav.finish`)
- Test: `app/src/test/java/fi/clocklings/ui/OnboardingFlowTest.kt`

**Interfaces:**
- Consumes: Task 3 `finish` rule, Task 5 `onboarding_learn_hint`, `OnboardingLine.START`.

Behavior: when `learnHint` is true, the Learn card (`HomeDestination.KOULU`) gets a `Primary` outline ring (full border, not an edge stripe) and a small ink tooltip with `onboarding_learn_hint` above it; line START plays once. The hint clears on any tap on Home or after 6 seconds, then calls `onLearnHintDone`. It never shows again.

- [ ] **Step 1: Failing test** `freshInstallRunsWholeFlowToHome` (Robolectric, full `ClocklingsApp` with fake services as in `LocalAppFlowTest`, empty store, `fullAccess = false`): wait for the intro to finish, then: PROMISE title visible; Skip, OFFER visible; Start free, HANDOFF visible; Done, CHOOSE visible; This one!, NAME; Skip, TRY; perform the clock nudge, Let's go on!, GOAL; Let's start!, Home visible with "Let's start here!" text; saved stage DONE; total stars 0.
- [ ] **Step 2: Failing test** `restartAfterHandoffOpensChoose`: store prefilled with stage ADULT_DONE → after the intro, CHOOSE is visible and no adult title exists in the tree.
- [ ] **Step 3: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.ui.OnboardingFlowTest"`. Expected: FAIL.
- [ ] **Step 4: Implement** the hint and wiring.
- [ ] **Step 5: Run the same command, then the whole suite** `.\gradlew.bat :app:testDebugUnitTest --no-daemon`. Expected: all PASS.

---

### Task 9: Build, lint and device evidence

- [ ] **Step 1:** `.\gradlew.bat :app:assembleDebug --no-daemon`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 2:** `.\gradlew.bat ktlintCheck detekt :app:stabilityCheck --no-daemon` if those tasks exist in this build (check `.\gradlew.bat tasks --all --no-daemon`). Regenerate the stability baseline only for the new onboarding signatures and inspect the diff.
- [ ] **Step 3: Device evidence** on `emulator-5590` only (see memory note "Clocklings validation setup"; never a physical device or another emulator): install the debug APK, clear the app's data, and capture every onboarding step at default size, 320 dp width, 200 % font scale, and both combined, in English and Finnish. Save screenshots under `reports/onboarding/`. Check: nothing clipped, bottom buttons visible, TalkBack labels present (`uiautomator dump`).
- [ ] **Step 4:** Record the work and the evidence in `docs/implementation/STATUS.md` (new section, decisions and checks actually run) and add the onboarding to `AGENTS.md` only if the owner asks.

---

### Task 10 (deferred): Recorded narration

Starts only when the owner delivers the 56 files (`fi/`, `en/`, `sv/`, `de/`, `fr/`, `es/`, `pt-BR/` folders of `voice_onboard_*.ogg`).

**Files:**
- Add: `app/src/main/res/raw/voice_onboard_*.ogg` (en) and `raw-fi`, `raw-sv`, `raw-de`, `raw-fr`, `raw-es`, `raw-pt-rBR`
- Modify: `app/src/main/java/fi/clocklings/audio/Sound.kt` (eight entries `ONBOARD_CHOOSE(R.raw.voice_onboard_choose, voice = true, narration = true)` and so on)
- Modify: `app/src/main/java/fi/clocklings/ui/onboarding/OnboardingLine.kt` (`voice()` returns the matching `Sound`)

- [ ] **Step 1:** Copy the files, add the `Sound` entries, map `voice()`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --no-daemon --tests "fi.clocklings.audio.*"`. Expected: `NarrationResourcesTest` PASS for the new entries (each language its own recording) and `SoundTest` PASS.
- [ ] **Step 3:** Listen on the emulator to each line in each language once, per the checklist in `voice-lines.md`.
