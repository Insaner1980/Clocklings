# First-run onboarding: design

Date: 10 December 2026
Status: approved by the owner in chat on 10 December 2026; implementation may start before the recordings exist. Approved mockup: `.superpowers/brainstorm/1280-1796890694/content/onboarding-flow-v2.html` (local, not committed).

## 1. Intent

Clocklings has no onboarding. After the logo intro ("Hello!") the app opens straight onto Home with the doll preselected. Nobody is told what the app teaches, how it works, what is free, or that a one-time full version exists.

The owner's picture of first launch: **an adult installs the app, then hands the phone to the child.** The onboarding therefore has two audiences in sequence:

1. **The adult**, who decides whether the app is worth the child's time and whether to pay. The adult needs to understand what the child will learn, how the app works, why it is safe, and what the free and full versions contain.
2. **The child**, who must feel that this is *their* app and *their* friend, and must understand by doing, not by reading, how a clock, a companion and stars fit together.

It must be psychologically appealing to both, in all seven release languages.

## 2. Goals, non-goals, anti-goals

**Goals**

- The adult understands the learning path, the learn, practise, earn stars loop, the trust promises and the free and full split in under a minute.
- The adult can buy the full version at the moment they are holding the phone and motivated, without being pushed.
- The child chooses and names a companion, touches a clock, and sees the first reward goal within about a minute.
- The child ends on Home with the first lesson one tap away.

**Non-goals**

- No settings in the onboarding (language, 12/24-hour clock, sound). The app already follows the device language; everything stays in Settings.
- No analytics opt-in in the onboarding. Usage sharing stays opt-in in the parent area, default off.
- No change to free and full boundaries, star requirements, item requirements or the EUR 6.99 price.

**Anti-goals (a failure even if it works)**

- Any purchase prompt, price or mention of buying shown to the child. The child part never mentions purchasing or asking an adult.
- Urgency, countdowns, repeated prompts, or making the free path feel second-class.
- Giving away stars. The 15-star economy and the existing 0 to 15-star item requirements stay exactly as they are.
- Promises the app does not keep, for example implying that stars alone unlock companions in the free version.
- Middle-dot or vertical-bar separators, or colored left-edge stripes on cards (owner's UI rules).

## 3. Constraints

- Release languages: English, Finnish, shared Swedish, German, French, Spain Spanish, Brazilian Portuguese. All copy goes into Android string resources for all seven. Each language is written idiomatically, not translated word for word (the Finnish A1 headline is "Kello tutuksi leikkien"; English could be "Telling time, the playful way").
- The child may not read. Child screens rely on recorded narrator lines, pictures and touch. The adult part is text only and needs no recordings.
- Recorded lines follow `docs/audio/voice-lines.md` (same model, instructions, processing and folder layout: `res/raw` for English and `res/raw-<lang>` for the others). New lines are listed in section 6.
- Purchase goes through the existing adult gate and Play Billing flow (`ParentScreen`, `AdultGate`, `PurchaseContent`). The displayed price comes from Play, localized. There is never a fallback price.
- `AccessPolicy`: in the free version only the doll (`HUMAN`), the cat and "Just the clock" are selectable. Other companions need the full version **and** 3 earned stars. So at first launch the child can only pick doll, cat or Just the clock, even right after a purchase.
- Layout must work at 320 dp width, 200 % font scale, and both together. TalkBack must reach every control. Reduced motion is respected as elsewhere in the app.
- Use the existing theme tokens (`SkColors`, `SkDimens`, `SkType`, shapes) and components (`Buttons`, `Panels`, `CompanionView`, `ClockFace`, `NameField`).

## 4. Approaches considered

- **A. Onboarding as its own Navigation 3 destinations (chosen by the owner).** Each step is a `Screen` key on the normal back stack. On first launch the back stack starts at the onboarding instead of Home. System back and predictive back, process-death restoration, accessibility and the existing purchase destination come with the navigation framework. The cost is a change in how the start destination is chosen.
- **B. One overlay over Home, like `IntroOverlay`.** Navigation stays untouched and the overlay can slide off Home at the end, but back handling, restoration, TalkBack and the jump to the purchase flow would all be hand-built inside one large component.
- **C. Child part built on the lesson framework.** Rejected: choosing and naming a companion do not fit lesson pages and quizzes.

## 5. The flow (approved mockup)

Order on first launch: existing logo intro, then A1 to A4, then the handoff, then L1 to L4, then Home.

### Adult part (text, no narration)

A pager-style dot indicator shows four steps. A **Skip** action on A1 to A3 jumps straight to A4 (not past it), so every adult sees the free and full choice once.

| Step | Content |
| --- | --- |
| **A1 Promise** | Headline "Kello tutuksi leikkien". One sentence: the app teaches the analog clock in small steps, from whole hours to minutes. The learning path as a list in the app's own level names (`level_*` strings and the 24-hour lesson title), with the free items marked "Free" (whole hours and the 24-hour day). Button: Continue. |
| **A2 How it works** | Headline "Learn, practise, earn stars". Four cards in the Home section colors: short lesson (a Listen button reads instructions and times aloud, so little reading is needed; the wording must match what lessons actually do), practice (read the clock, set it yourself, a gentle hint after a mistake), rewards (stars unlock outfits, stars are never spent), together (one sets a time, the other guesses). |
| **A3 Trust** | Headline "A calm, safe place to learn". Four tiles: no ads, ever; no accounts; progress stays on this device; purchases are behind an adult check. |
| **A4 Try free or unlock once** | Headline "Try it free, unlock it once". Two tier cards. Free: first lesson and practice, Explore and Play Together, all clock styles, doll and cat, never expires. Full version (highlighted): all lessons and practice, Minute Challenge, all nine companions and the whole wardrobe, one-time purchase with the Play price. Primary button **Start free**. Secondary button **Unlock full version, {price}** opens the existing adult gate, then the Play purchase. Small print: no subscription, the full version can also be unlocked later from For parents in Settings. |

Purchase details on A4:

- If the price is not available (offline, Billing not configured, product missing), the secondary button is hidden or disabled with the existing unavailable state. Start free always works.
- A cancelled, failed or pending purchase returns to A4 with the existing status messages. A completed purchase continues to the handoff.
- If the full version is already owned (reinstall plus restore), A4 shows "Full version unlocked" instead of the buttons and a single Continue.

### Handoff

A full screen with the logo mascot: "All set! Hand the phone to your child. Next, their new friend says hello and shows how the clock works." Button: "Done, my child can continue". After a purchase the headline becomes "Full version unlocked!". No adult text appears on later screens.

### Child part (narrated)

Every child screen has a speech bubble, a speaker button that replays the line, large touch targets, and minimal text. The recorded narrator line plays when the screen appears, through the existing `play` path, which already respects `Settings.sound`. (`Settings.help` is the clock-guides switch and is not involved.)

| Step | Content |
| --- | --- |
| **L1 Choose a friend** | Line: "Who will come on an adventure with you?" Doll and cat as two large cards, the doll preselected. Below them, the seven other companions as small greyed-out circles, plus Just the clock as a selectable small circle. **Free version:** a lock badge on each locked companion. Tapping one makes it wave and the narrator says "See you later!" No mention of buying or adults. **Full version:** instead of the lock, a gold "3 ★" badge, because stars really do unlock them; tapping says "Earn three stars and I can join you!". Button: "This one!" saves the choice through the existing personalization save. |
| **L2 Name your friend** | Line: "What is my name?" The chosen companion large, the existing `NameField` below, Done and Skip. Skipped for Just the clock. Saves through the existing name storage. |
| **L3 Try the clock** | Line: "Spin the hand with your finger!" A free-moving clock as in Explore (existing `ClockFace` drag) with the time shown large in words. When the child lets go of a hand, the time is spoken automatically with the device text-to-speech (`app.speak`) if speech is available and sound is on; otherwise only the text shows. This automatic speech is new: Explore speaks only from its Listen button. Continue appears after the child has moved a hand, with confetti. It cannot be failed and is not scored. |
| **L4 First goal** | Line: "Earn a star and I'll get something new to wear!" The next reward for the chosen companion as a wrapped gift with a "1 ★" pill (doll: `dress-pilkku`; cat: `cat-head-bow`), and a 0 of 15 stars progress bar. For Just the clock, a neutral line about collecting stars. Button: "Let's start!". No star is awarded. |

### Ending on Home

Home appears with the chosen companion. The Learn card is highlighted once with a short tip "Let's start here!", and the narrator says it. The highlight clears on the first tap anywhere or after a few seconds and never returns.

## 6. New content

**Recorded narrator lines (new `Sound` entries, `voice = true, narration = true`), 7 languages each:**

1. Who will come on an adventure with you?
2. What is my name?
3. Spin the hand with your finger!
4. Earn a star and I'll get something new to wear! (companion with outfits) and a variant for Just the clock, if the builder keeps that path narrated
5. Let's start here!
6. See you later! (locked companion, free version)
7. Earn three stars and I can join you! (locked companion, full version)

Final texts and file names (`voice_onboard_*`, 8 lines, 56 recordings) are in `docs/audio/voice-lines.md`, lines 15 to 22. **The owner makes the recordings**: the six non-Finnish languages with the same model and preset voice as the existing lines, before the model's shutdown on 6 January 2027; Finnish by recording their own voice. The builder does not generate audio. Until the files are delivered, the build can proceed with the `Sound` entries and resource checks prepared; the extended `NarrationResourcesTest` lands together with the files.

**Strings:** all adult copy, handoff copy, child bubbles (the bubble text equals the narrated line), button labels and accessibility descriptions, in all seven languages.

## 7. Behavior decided in the conversation or by me

Owner decisions:

- Adult installs, then hands over: two parts with a handoff screen.
- A4 has a purchase button (option B in the conversation), with Start free as the primary action.
- Locked companions are visible to the child.
- Built as navigation destinations (approach A).
- Finnish A1 headline: "Kello tutuksi leikkien".

My calls, open to correction:

- **Persisted stage.** A persisted onboarding stage in `Settings` (Preferences DataStore) with three values: not started, adult part done, done. "Adult part done" is written when the adult taps the handoff button; "done" when the child reaches Home. "Start over" (`resetProgress`) keeps settings, so it does not replay the onboarding.
- **Resume after interruption.** Within a running process the flow resumes at the step it was on (back-stack restoration). After a cold start: stage "not started" restarts at A1; stage "adult part done" restarts at L1, so the child never sees the adult screens or the price again. Choices already saved (companion, name) stay saved.
- **Back.** Back moves to the previous step inside each part. On the handoff screen and on L1, back does nothing (the adult part is closed once the phone is handed over; leaving the app there would let a restart resume at L1 anyway). Back on A1 to A4 behaves normally and on A1 leaves the app.
- **No replay in this version.** There is no "Show introduction again" row. A replay would show the price outside the adult gate, and the child part assumes a fresh install (fixed rewards, 0 of 15 stars, name entry). Everything A4 says is already on the gated For parents page.
- **Existing installs.** The app is unreleased. When the stage is "not started" but the install already has progress (any stars or completed lessons), the stage is set to "done" and Home opens, so test devices are not interrupted. A saved name alone does not count, because L2 saves one during an interrupted first run.
- **A4 purchase path.** `AdultGate` and the purchase logic are extracted from `ParentScreen.kt` into shared pieces rather than duplicated. On A4 the secondary button opens the gate inline and, once passed, launches the Play purchase directly, with no second Buy tap and without the usage-sharing switch. A4 has no Restore button: ownership is already queried at startup, and an already-owned install shows "Full version unlocked".
- **Logo intro.** Unchanged and still shown first on every launch.
- **Narration off.** If read-aloud is off, the child screens still work from pictures and the bubble text.

## 8. Left to the builder

- Exact `Screen` keys for the steps (one key with a step enum, or one key per step), and how the start destination is chosen from the loaded settings in `ClocklingsApp`.
- Reusing `AdultGate` and the purchase content outside `ParentScreen` (making them shareable rather than duplicating them).
- Layout details at 320 dp, 200 % font scale and in landscape and foldable widths (`AdaptiveContent`).
- The lock and star badge artwork, the gift box visual, the Home highlight implementation, timings and motion within the existing `Motion` tokens.
- Tests: the start-destination decision, the done flag, skip-to-A4, purchase-state variants on A4, back behavior across the handoff, free and full badges on L1, no star awarded, all strings present in all seven languages, and every new narration line resolving in every language (extend `NarrationResourcesTest`).
- Validation per `AGENTS.md`: `:app:testDebugUnitTest`, `:app:assembleDebug`, and device evidence on the dedicated test emulator at 320 dp, 200 % and combined.
