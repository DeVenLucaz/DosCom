# DosCom Final Roadmap (`v3.9.2` → `v4.0.0`)

> *"DosCom" is not an assistant pretending to be alive.*
> *It is a tiny living creature that occasionally helps — part Shimeji screen pet, part growing toddler.*

---

## Completed Foundation (`v3.1.0` → `v3.9.1`)

- [x] **Architecture & Reactive State:** Dagger Hilt DI across core components and full Jetpack `DataStore` + `Flow` migration (removing legacy synchronous `SharedPreferences`).
- [x] **100% Offline Perception:** Removed cloud Gemini dependencies; added on-device ML Kit OCR (`LocalVisionEngine`), unbundled Play Services Smart Reply (`~200 KB`), and optional localhost `llamdrop` (`127.0.0.1:8080`) bridging.
- [x] **Spark Core Brain (`DosCombrain.kt` v5):** Asynchronous `24`-input Leaky Integrate-and-Fire SNN (`Dispatchers.Default`) split into `subCore` (`32`), `leftCore` (`56`), `rightCore` (`56`) → `consciousCore` (`80`) → `22` behaviors persisted in `brain.json`, alongside `AppPreferenceMemory` Quiet Mode and `CaretakerEngine`.
- [x] **Hybrid 2D/3D Creature Visuals:** `20` `384×384` `2x`-SSAA WebP sprite rows (`ALIVE` / `AWAKE`), `256×256` cutout ToyBox props, holographic wall-ladder climbs (`LadderOverlayView`), side-back sleeping pose, and on-demand `132`-clip `DosCom.glb` 3D mode (`AWARE`) — keeping APK size around `~8.2 MB` while avoiding constant 3D battery drain.

---

## Phase 5 (`v3.9.2`): DosCom-Vernux Intent Core & Local Self-Learning

- **Target Core APK Size:** **`~8.3–8.4 MB`** (estimated `+50–150 KB` pure Kotlin, zero external LLM bloat).
- **Privacy Rule:** Everything learned stays strictly local in private app storage (`filesDir` + `DataStore`) — zero cloud sync or tracking.

### Core Deliverables
- [x] **Pure-Kotlin Intent Matcher (`DosCom-Vernux`):**
  - Port Vernux's deterministic pattern matcher (`STOP_WORDS`, `SYNONYMS`, token + bigram fuzzy matching, slot extraction for minutes/app names/math, and *"Did you mean...?"* top-3 suggestions) covering all 4 domains:
    1. **Creature & Mood Actions (`ALIVE`+):** *"take a nap"*, *"grab your sword"*, *"go fishing"*, *"switch mode"*, *"stay quiet here"*.
    2. **Phone Mini-Tools (`AWAKE`+):** flashlight toggle, battery check, timers/alarms, app launching, offline math, and OCR screen text/OTP copying.
    3. **Screen Navigation (`AWARE`):** plain-English screen actions (*"scroll down"*, *"go back"*, *"find search"*).
    4. **DosCom Recipes:** multi-step routines triggered by one phrase (*"Focus mode"*, *"Bedtime"*, *"Dev / AI mode"*).
- [x] **4-Tier Action Safety Shield:**
  - `🟢 Auto` — safe read-only checks, creature animations, torch toggle, math, timers.
  - `🟡 Tap-to-Confirm` — `ConfirmRing` / tap prompt before launching apps, changing modes, copying screen data, or performing screen clicks.
  - `🔴 Protected / Blocked` — strictly blocks automated UI clicks inside banking/UPI/payment apps, password fields, lock screens, permission dialogs, and uninstall screens.
- [x] **100% Local Vocabulary & Talking-Style Learning:**
  - `PersonalPhraseMemory` — saves new slang, Hinglish phrasing, nicknames, and shortcuts locally whenever you confirm *"Did you mean...?"*, strengthening on repeat use.
  - `UserStyleMemory` + `Spark Core` link — adapts locally to how you talk (crisp short answers like *"Torch on ✓"* vs playful creature banter like *"Light beam ready! 🔦"*), mirrors your safe casual tone/emojis over time, and feeds command habits back into `DosCombrain` & `PersonalityGrowth`.
- [x] **Kotlin Unit Test Suite (`app/src/test`):**
  - Automated tests guarding `DosCombrain` weights/persistence, `IntentMatcher` normalization/typos/slots, `ActionSafetyShield` protection rules, and local phrase/style memory.

---

## Phase 6 (`v3.9.3`): Next-Level Shimeji + Pet & Toddler Soul + Tools

Elevating classic Shimeji screen-pet physics with genuine affection loops and a toddler mind that grows over time — zero spammy clutter or Tamagotchi chores.

### Next-Level Shimeji Physics & Screen Play
- [x] **Gravity Throw, Bounce & Wall Cling (`handleDragRelease`):** Track swipe throw velocity (`VelocityTracker`); light tosses drop with gravity and a squishy floor bounce, while side/top throws cling onto bezels or crawl upside down along the top edge.
- [x] **Real App UI Ledge Perching (`AWARE`):** Use `AccessibilityNodeInfo.getBoundsInScreen` (`DosComAccessibilityService.findPerchLedges`) so DosCom can find horizontal cards, video players, and chat bars — landing on them, dangling legs off the edge, and hopping off on scroll/app switch.
- [x] **Playful Mischief & Controlled "Twin" Easter Egg:** Interactive edge Peek-a-Boo (one glowing eye peeking off bezel until tapped), subtle fading glowing cyan footprints along the floor, and a rare ~20s temporary tiny buddy twin on peak `PLAYFUL` mood / anniversaries that high-fives and pops cleanly back into one.
- [x] **Micro-Haptics & Pure-Math Chirps:** Subtle `VibrationEffect` buzzes synced to bezel bonks, ladder rungs, and headpats, plus optional `AudioTrack` tiny chirps (`0 KB` `.mp3` bloat, auto-muted in Silent/Quiet Mode).

### Pet & Toddler Behaviors
- [x] **Tactile Headpats & Petting:** Gentle head pats or circular rubs trigger happy `Cheering` wiggles, sparkles, and `EmotionalMemory` affection warmth.
- [x] **"Look What I Found!" Show-and-Tell (`DiscoverySystem`):** When DosCom finds a fossil, coin, gem, or bug with its magnifying glass, it holds the cutout prop until you tap to praise & pocket it (or auto-pockets safely after 18s).
- [x] **Linguistic Growing-Up (`BirthdaySystem` `INSTALL_DATE` + `brain` lessons):** Day 1 starts with simple baby-toddler curiosity (*"oooh light?"*, *"teach me?"*); weeks of interactions mature its vocabulary into your personal phrases and style.
- [x] **Curious Notification Peeks (`DosComNotificationListener`):** Tilts and perks up curiously when real notifications arrive (holding back private text unless you ask).
- [x] **Shy Pout, Long-Idle Waves & "Chase My Finger":** Gentle idle waves after long gaps, brief startle pouts that forgive fast into `HomeCornerSystem`, and a bottom-bezel *"Chase My Finger"* mini-game.
- [x] **Natural Comfort Rhythms (Zero Fake Chores):** Never dies or nags if ignored — ties energy to phone charging (*"juice time!"*), late-night bedtime cues, and install/user birthday celebrations.

### Utilities & Recipes Wiring
- [x] Wire `CameraManager` flashlight, `AlarmClock` timers/alarms, `PackageManager` app launching, `ClipboardManager` OCR capture, `AccessibilityService` navigation (`Back`, `Scroll`, `Home`), multi-step **DosCom Recipes**, and an in-app *"What Can I Tell DosCom?"* cheat sheet.

---

## Phase 7 (`v4.0.0` Completion): Clean Refactor, Backup & Final Release

- [x] **Refactor `CompanionOverlayService.kt`:** Split into focused `TouchCoordinator`, `QueryRouter`, and `OverlayLifecycle` helpers while keeping overlay stability high.
- [x] **Local Ownership Tools:** One-tap **Export / Import Backup** (`brain.json` + learned vocabulary + preferences) alongside selective Reset.
- [x] **Final Release QA:** Full test pass, onboarding/Restricted Settings polish, GitHub `v4.0.0` release APK, and live portfolio + `Research` update.

---

## Post-`v4.0.1` Polish, Autonomy & Resource Packs Roadmap (`v4.0.2` → `v4.2.0`)

> **Goal:** Fix every visual/movement rough edge *first* so DosCom feels genuinely polished and alive on-device before handing fuller decision control over to its brain.

### Phase 8 (`v4.0.2`): Critical Bug Fixes & Core Visual Polish *(Priority — Do First)*
- [ ] **Fix "Sleeping While Standing" & 2D Wake-Up Bug:**
  - `IdleAnimationEngine.fallAsleep()`: delay `isSleeping = true` / `Zzz` particles until `onBeforeSleep` actually arrives at the floor and enters `Lie_Down` (no floating `Zzz` while climbing/standing).
  - `TimeReactionEngine.kt`: guard `triggerPhotobomb()` and `checkBirthdays()` with `if (engine.isSleeping) return`.
  - `CompanionOverlayService.kt`: guard `onPhysicsLanding()` and `triggerShakeReaction()` with `if (idleEngine.isSleeping) return` so drops/shakes never reset him upright while `Zzz` stays on.
  - `CompanionRenderer.kt`: `animName.startsWith("Lie_")` currently maps `Lie_StandUp` to sleeping `row 9` in 2D — give `Lie_StandUp` its own rising frame / transition instead of staying flat for `2.4s`.
  - `companion.html` (3D `AWARE`): sync `isLying` camera orbit cleanly *after* `viewer.animationName` updates to `Lie_Down` so the camera never snaps awkwardly mid-transition.
- [ ] **Fix Movement, Nav-Bar Overlap & Screen-Edge Clipping ("Trying to Run Off-Screen"):**
  - Give `WanderEngine.pickDestination()` safe inner horizontal padding (keep stride nose, arms & feet completely inside screen bounds instead of running straight into `-edgeOffset` / `screenWidth - viewW + edgeOffset`).
  - Only allow tight bezel hugging when intentionally resting/tucked or clinging to a wall — not during `Walking_A` / `Running_A`.
  - `ScreenMetrics.kt` / `getWanderBounds()`: subtract `navigationBarHeight` (3-button nav bars on Android 11+ currently let DosCom sink behind the nav bar).
  - Handle `onConfigurationChanged` in `CompanionOverlayService.kt` so rotating between portrait and landscape re-clamps DosCom on-screen immediately.
  - Recalibrate `Walking_A` / `Running_A` speed (`dp/sec`) with gentle deceleration before stopping so feet match `body_r02..r05` stride cadence.
- [ ] **Recreate All Toys, Accessories & Discoveries for the New Astro-ink-drop Model:**
  - Replace the legacy flat vector `toy_props_sheet.webp` (originally made for the old model) with a **brand-new cohesive prop & accessory atlas** matching the *overall* 3D glossy sculpted toy/buddy theme (proportions, smooth shading, polished finish) — **NOT DosCom's dark-navy color** — using **distinct, contrasting colors** (warm reds, amber/gold, teals, crisp whites, coral, emerald, wood tones, etc. with subtle dark outlines) so every prop reads instantly against both DosCom's dark-navy body and light/dark app backgrounds (fixing old invisible items like pale fossil bone & bug legs).
  - Give **every single `PropType` its own unique artwork** (zero shared/duplicate slots): `FISHING_ROD`, `TREASURE_MAP`, `MAGNIFYING_GLASS`, `CARDBOARD_SWORD`, `BINOCULARS`, `BOOK`, `BOOMBOX`, `ABACUS`, `TINY_CAKE`, `GIFT_BOX`, `PARTY_HAT`, `PILOT_HAT`, `SUNGLASSES`, `DETECTIVE_HAT`, `PIRATE_HAT`, `OVERSIZED_GLASSES`, `PARTY_HORN`, `TINY_PHONE`, `UMBRELLA`, `FLASHLIGHT`, plus all 6 `DISCOVERY_*` items (`26` unique props total!).
  - Replace the single hardcoded offset (`cx ± 0.28f * dim * scale, cy - 0.02f`) in `CompanionRenderer.drawActiveProp()` with a **per-prop Grip Table** (`anchorX`, `anchorY`, `rotationDeg`, `scaleMult`, `flipWithFacing`, `drawBehindBody`, `handSocketByRow`) calibrated directly against the new model's hands, eyes, head, and feet.
  - Horizontally flip directional props (`FISHING_ROD`, `CARDBOARD_SWORD`, `MAGNIFYING_GLASS`, `FLASHLIGHT`, `UMBRELLA`) when facing left; seat `BOOMBOX` on the floor beside feet, `PILOT_HAT` / `SUNGLASSES` / `OVERSIZED_GLASSES` properly **over the eyes**, hats on the teardrop crown, and discovery show-and-tell directly in front of chest.
- [ ] **Replace Scary Peek-a-Boo Oval:**
  - Remove the generic dark oval + floating single eye in `PeekABooOverlayView.kt`.
  - Render the **actual cropped DosCom sprite/head** (matching active antenna color & real shape) peeking shyly from behind the left/right screen bezel, blinking gently until tapped, then hopping cleanly out onto the floor.

### Phase 9 (`v4.0.3`): Stability, UX, Bubble & 2D/3D Parity Audit
- [ ] **Single Active `SpeechBubble` Queue / Replace:** Track the active `SpeechBubble` in `OverlayLifecycle` and dismiss it cleanly before showing a new one so rapid events never stack unreadable overlapping bubbles.
- [ ] **`ReactionBox` Positioning & Lifecycle:** Anchor `ReactionBox` near DosCom (compact floating pill instead of full-width `MATCH_PARENT`), clamp away from status/nav bars, and cancel its handler/view in `onDetachedFromWindow()`.
- [ ] **`RepeatDetector` False-Trigger & Memory Leak Fix:** Stop firing on noisy `typeWindowContentChanged` scroll/typing events (filter to real repeated clicks/state changes) and cap/prune `eventCounts` & `cooldowns` maps.
- [ ] **`VoiceInputService` Safety Fix:** Check `RECORD_AUDIO` permission before starting (show clear message if denied), destroy `SpeechRecognizer` on `catch` errors, and cancel active listening when `ChatInputOverlay` is dismissed.
- [ ] **Main-Thread ANR Guard & Single State Cache:** Remove cold-start `runBlocking(Dispatchers.IO)` calls from `ModeManager`, `BirthdaySystem`, and `EmotionalMemory` where called on Main thread; unify `TouchModeManager` vs `settingsRepo.ghostMode` cache.
- [ ] **Onboarding Speed & Cleanup:** Switch `OnboardingActivity` Step 1 from heavy 3D WebView (`MODEL_3D`) to instant `SPRITE_2D` (zero blank flash on budget phones); delete dead `ClimbEngine.startClimb()`, `CoordinateMapper.kt`, and orphaned `SettingsRepository.EMOTION_MEMORY` key.
- [ ] **Expose Hidden / Unwired Existing Features *(From Full Audit)*:**
  - **Add Notification Access Button (`DosComNotificationListener`):** Service + curious peek tilts are already built, **but there is zero UI button** to open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` in `MainActivity`, `SettingsActivity`, or `OnboardingActivity` — so notification peeks never activate unless found manually in Android Settings!
  - **Add Battery / Auto-Launch Settings Shortcut:** Expose `BatteryOptimizationHelper` in `SettingsActivity` for users who skipped Step 7 (especially ColorOS / OnePlus).
  - **Allow Re-enabling Screen Vision (`MediaProjection`):** Keep the Screen Vision button clickable/refreshable when Android 14 invalidates a one-shot capture instead of locking `isEnabled = !hasCapture`.
  - **Hook Voice-Listen Visual Feedback:** `ChatInputOverlay` sets `mouthExpression = 1` / `leftArmAngle = 0f` when listening, but `CompanionRenderer` ignores 11 of 13 legacy `AnimationState` fields — switch voice-listen cue to a visible animation/glow (`antennaGlow` pulse / `"Idle_B"` curious tilt) and remove dead unused fields.
  - **Wire Show-and-Tell + Unused Props:** Call `showDiscoveryShowAndTell()` on manual Vernux `"go exploring"` and birthday gift-box discoveries (currently plain `showSpeechBubble`); equip `PropType.FLASHLIGHT` on `"torch on"` and clean up or wire the other 7 unused `PropType` entries (`SUNGLASSES`, `DETECTIVE_HAT`, `PIRATE_HAT`, `OVERSIZED_GLASSES`, `PARTY_HORN`, `TINY_PHONE`, `UMBRELLA`).
  - **Fix Shadowed Queries & Stale Timers:** Add a Vernux `creature_treasures` intent so `"show me treasures"` doesn't get hijacked by `screen_find`; re-run `TimeReactionEngine.checkTime()` periodically instead of once at `onCreate()`; warn clearly in Settings that banking-app shield works best with Usage Access / Accessibility active; remove or implement dead `AppCategory.NEW_INSTALL` and empty `ACTION_BATTERY_CHANGED` stub.
- [ ] **2D / 3D Parity & Real-Device QA:** Audit `Walk`, `Run`, `Jump` (`body_r10` airborne pose polish + floor shadow scaling), `Sit`, `Lie_Down`, `Climb_Ladder`, `Sword`, `Fishing`, `Digging`, `Hammering`, and `Sneaking` side-by-side in 2D vs `AWARE` 3D; test `"find X"` across real apps + Android 14+ `MediaProjection` re-prompt flow + `ToyBox` show-and-tell alignment.
- [ ] *(Reserved for additional items from user on-device testing)*

### Phase 10 (`v4.1.0`): Brain Autonomy Layer ("Body Skills + Brain Chooses")
> Built **after** Phases 8 & 9 make every animation, prop, and movement feel rock-solid.

- [ ] **Fix `DosCombrain.kt` Learning Rule *(Smarter, Not Just Bigger)*:**
  - Replace the fake `epochs = 16` loop (currently just `weight += 16 * lr`) with real **rate-coded + reward-gated / error-modulated updates** (scale credit by normalized firing rate `spikeCounts[h] / duration`, apply `reward - baseline` advantage so already-expected outcomes don't saturate weights toward `±5f`/`±6f`).
  - Add **eligibility traces / short-term credit assignment** + gentle **weight decay (homeostasis)** so unused habits soften naturally instead of locking in forever.
  - Stop **blind self-reinforcement** in `RoutineEngine.kt`: lower/remove the automatic `+0.35f` 8-second self-reward and early `learnedSteps >= 3` lock-in; learn primarily from *real* user reactions (headpats, praise, tap-play, shoo/dismiss, quiet-mode toggles, tosses, Vernux commands) plus mild curiosity/context exploration.
  - Give `subCore`, `leftCore`, and `rightCore` proper **fixed sparse reservoir dynamics** (spectral-radius scaling + refractory/leak tuning) *or* light local plasticity so sensory streams stay rich and distinct instead of flatly saturating `consciousCore.weightsIn`.
- [ ] **Connect the Brain to the Whole Creature *(Unlock the Unused ~85%)*:**
  - Wire `BrainManager.brain` + `BrainAutonomy` (currently only calling `.think()` in `RoutineEngine.kt:163` for idle animation selection) into **`WanderEngine`** (approach user vs explore vs shy bezel rest), **`IdleAnimationEngine`** (rest/sleep tendency from energy & grooming), **`TouchCoordinator`** (trust/caution-shaped tap/drag/toss reactions), **Peek-a-Boo / notification peeks / twin triggers** (instead of hardcoded random rolls), and **`LocalSpeechEngine`** (tone/mood influenced by real leaned habits, not just `totalLearnSteps`).
  - Fix **misplaced reward credits**: stop `CompanionOverlayService.kt:135` (caretaker nudge tap) and `:648` (birthday tap) from rewarding whatever *unrelated previous routine* ran.
- [ ] **Autonomy Policy Layer over Existing Skills (`BrainAutonomy.kt`):**
  - Keep **skills** built-in (walk, run, climb, jump, cling, wave, cheer, sleep, play toy, peek-a-boo, shy pout, approach user).
  - Hand **choices & temperament** to `DosCombrain` + **Grooming State** (`trust`, `energy`, `curiosity`, `playfulness`, `caution`):
    - **Warm / gentle grooming** (headpats, praises, kind chats, praising discoveries) → walks closer, waves eagerly, jumps happily, brings toys, rests near favorite corner.
    - **Rough / dismissive grooming** (shooing, repeated hard tosses, long neglect) → grows shyer/independent: keeps distance, rests tucked by the bezel, sleeps more, peeks carefully before approaching — and warms back up gently over time.
- [ ] **Non-Negotiable Safety Guardrails:**
  - Banking/UPI/password safety shield, explicit Quiet Mode, and direct `DosCom-Vernux` tool commands (`"torch on"`, `"timer 5m"`) **always obey immediately** regardless of mood/grooming.
  - Soft personality bounds so poor grooming creates a *shy/quirky* creature — never permanently broken, angry, or dead (*zero fake chores*).
- [ ] **Transparent Mind Inspector (Settings):** Optional compact card showing DosCom's current autonomy traits (`Trust`, `Energy`, `Curiosity`, `Shyness`) and last 3 brain-chosen actions so you can literally watch grooming change his behavior.
- [ ] **Unit Test Coverage:** JVM tests covering `SleepState` locks, safe wander-bounds math, per-prop grip table lookups, `DosCombrain` reward-baseline/decay/rate-coded learning (no saturation), and `BrainAutonomy` grooming drift/bounds.

### Phase 11 (`v4.2.0`): Modular Resource Packs *(Planned — Keep Core `~8.3 MB`)*
> Planned **after** Phase 10 (`v4.1.0`). Downloaded on demand from Settings so phones that skip them keep the `~8.3 MB` core with zero extra RAM or background draw.

- [ ] **"Smart Meaning Pack" (`~15–25 MB` `LiteRT` `INT8` Sentence Encoder, no `llama.cpp`):**
  - Semantic fallback triggered **only** when the `< 1 ms` `DosCom-Vernux` matcher returns `NoMatch` — turns one short sentence into a compact embedding and matches unseen slang/phrasings against verified command vectors offline (e.g., *"my room is pitch dark bro"* → `tool_torch_on`).
  - **Midrange-safe runtime:** `0%` background CPU & `0%` idle RAM; runs ~`15–45 ms` on 2-thread CPU (`XNNPACK`) or ~`5–15 ms` on NPU/NNAPI delegate, uses ~`35–70 MB` RAM only while loaded, and **auto-unloads after ~2 min idle** (safe even on 3–4 GB phones).
  - Settings UI: Download / Verify SHA-256 / Delete Pack controls + fallback cleanly to `DosCom-Vernux` if removed.
- [ ] **Glance Camera Expressions (`~200 KB` unbundled Play Services ML Kit Face Detection + `0 KB` Android `BiometricPrompt`):**
  - Strictly glance-only (never `24/7` background camera drain) for smile reactions, head-tilt 3D mirroring, nod/shake hands-free confirmation, late-night sleepy-eye bedtime prompts, and native biometric lock around brain backup/reset.
