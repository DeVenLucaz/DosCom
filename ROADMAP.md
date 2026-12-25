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

### Phase 8 (`v4.0.2` Code Fixes + `v4.0.3` 26-Prop Atlas): Critical Bug Fixes & Core Visual Polish *(Complete ✓)*
- [x] **Fix "Sleeping While Standing" & 2D Wake-Up Bug:**
  - `IdleAnimationEngine.fallAsleep()`: delays `isSleeping = true` / `Zzz` particles (`isPreparingSleep` guard) until `onBeforeSleep` actually arrives at the floor and enters `Lie_Down`.
  - `TimeReactionEngine.kt`: guards `triggerPhotobomb()` and `checkBirthdays()` with `if (engine.isSleeping) return`.
  - `CompanionOverlayService.kt`: guards `onPhysicsLanding()` and `triggerShakeReaction()` with `if (idleEngine.isSleeping) return`.
  - `CompanionRenderer.kt`: maps `Lie_StandUp` to rising `row 8` instead of sleeping `row 9`.
  - `companion.html` (3D `AWARE`): syncs `isLying` camera orbit immediately when `viewer.animationName` updates.
- [x] **Fix Movement, Nav-Bar Overlap & Screen-Edge Clipping ("Trying to Run Off-Screen"):**
  - `WanderBounds` `safeMinX` / `safeMaxX` keep spontaneous walking & running inside safe visible horizontal bounds (bezel hug reserved for resting snaps).
  - `ScreenMetrics.getBottomSystemInset()` subtracts gesture & 3-button navigation bar height from `floorY` and drag floor.
  - `CompanionOverlayService.onConfigurationChanged()` re-clamps DosCom on orientation changes, and `WanderEngine` decelerates gently over the final `18dp`.
- [x] **Recreate All Toys, Accessories & Discoveries for the New Astro-ink-drop Model (`v4.0.3`):**
  - Replaced legacy `toy_props_sheet.webp` with a script-packed `6×5` (`1536×1280`, exact `256×256` transparent cells, `290 KB` WebP) contrasting-color 3D sculpted vinyl-toy atlas (`FISHING_ROD`, `TREASURE_MAP`, `MAGNIFYING_GLASS`, `CARDBOARD_SWORD`, `BINOCULARS`, `BOOK`, `BOOMBOX`, `ABACUS`, `TINY_CAKE`, `GIFT_BOX`, `PARTY_HAT`, `PILOT_HAT`, `SUNGLASSES`, `DETECTIVE_HAT`, `PIRATE_HAT`, `OVERSIZED_GLASSES`, `PARTY_HORN`, `TINY_PHONE`, `UMBRELLA`, `FLASHLIGHT`, and all 6 `DISCOVERY_*` items — `26` unique slots).
  - Replaced the single hardcoded offset in `CompanionRenderer` with `PropGripTable.kt` (eye/crown/hand/lap/floor anchors, horizontal flips when facing left, bounce-squash lock, and `Sit_Floor` / `PickUp` overrides) and wired triggers for all `26` props.
- [x] **Replace Scary Peek-a-Boo Oval & Fix Shimeji Bounce/Cling Rendering:**
  - Replaced the generic dark oval + floating single eye in `PeekABooOverlayView.kt` with the actual cropped waving DosCom sprite (`body_r06` + mode-tinted `eyes_r06`) peeking shyly from the bezel.
  - Wired real `squashFactor` bounce squash/stretch into `AnimationState`, `IdleAnimationEngine`, and 2D/3D `CompanionRenderer`; hid upside-down ceiling/wall-cling floor shadows and mapped 3D `Climb_Ladder` wall-cling to `Interact`.

### Phase 9 (`v4.0.2` – `v4.0.3`): Stability, UX, Bubble & 2D/3D Parity Audit
- [x] **Single Active `SpeechBubble` Replace & Tall-Bubble Measurement:** Dismisses active `SpeechBubble` before showing a new one and measures height dynamically so multi-line bubbles never overlap DosCom.
- [x] **`ReactionBox` Positioning & Lifecycle:** Anchored compact pill near DosCom, clamped away from status/nav bars, with detach handler cleanup.
- [x] **`RepeatDetector` False-Trigger & Memory Leak Fix:** Filtered accessibility events to real clicks/selections and pruned/capped `eventCounts` & `cooldowns` maps.
- [x] **`VoiceInputService` Safety Fix:** Checks `RECORD_AUDIO` permission before starting, cleans up on `catch`, and cancels active listening on chat dismiss.
- [x] **Main-Thread ANR Guard, Portrait/Landscape Corner Fix & Dead-Code Removal (`v4.0.3`):** Removed `runBlocking(Dispatchers.IO)` stalls in `ModeManager`, `BirthdaySystem`, and `EmotionalMemory`; normalized `HomeCornerSystem` to fractional `(0..1)` coordinates; removed empty `ACTION_BATTERY_CHANGED` wakeups; and deleted `TouchModeManager.kt`, `CoordinateMapper.kt`, `ClimbEngine.startClimb()`, `EMOTION_MEMORY`, `NEW_INSTALL`, and 13 unused `AnimationState` fields.
- [x] **Onboarding Step 1 Speed (`v4.0.2`):** Switched `OnboardingActivity` Step 1 from heavy `MODEL_3D` WebView to instant `SPRITE_2D`.
- [x] **Expose Hidden Features & Fix `find` / Safety Gaps (`v4.0.2`):** Notification Peeks, Battery Keep-Alive, refreshable Screen Vision, voice-listen cue, Show-and-Tell discovery flow, `AWAKE` `screen_find`, scored OCR/Accessibility matching, and OCR `ActionSafetyShield` checks.
- [x] **2D / 3D Parity Audit (Static Clip & Sprite Audit Complete; On-Device Check at Final Release):** Verified all active animation names against `DosCom.glb` (`132` clips) and 2D sprite facing angles (`Walk`, `Run`, `Jump`, `Sit`, `Lie_Down`, `Lie_StandUp`, `Climb_Ladder -> Interact`, `Sword`, `Fishing`, `Digging`, `Hammering`, `Sneaking`).
- [ ] **Final Roadmap Completion QA:** User installs and tests final APK across real apps, sleep, wander, props, bubbles & Brain Autonomy once all phases are complete.

### Phase 10 (`v4.1.0`): Brain Autonomy Layer ("Body Skills + Brain Chooses") *(Complete ✓)*
> Built **after** Phases 8 & 9 make every animation, prop, and movement feel rock-solid.

- [x] **Fix `DosCombrain.kt` Learning Rule *(Smarter, Not Just Bigger)*:**
  - Replaced the flat `epochs = 16` addition loop with rate-coded (`conRates`/`inRates`), running-baseline advantage (`rewardBaseline`), softmax prediction-error modulation, L2 weight decay (`0.996f`/`0.9985f`), eligibility traces, `MAX_EPISODES = 96` episodic experience replay, `LIFCore` membrane clamping, `getTopCategory()`, and `getCategoryLabel()`.
  - Stopped blind auto-rewarding in `RoutineEngine.kt`: changed 8s `+0.35f` self-reward to gentle 14s `+0.08f` exploration (skipped in quiet apps), lowered `useBrain` unlock (`confidence > 4.0f || learnedSteps >= 5`), and guarded manual praise behind `hasRecentExecutedRoutine(30s)`.
  - Added debounced flash persistence (`BrainManager.saveDebounced` 30s interval + `flushNow` in `onDestroy` and backup export) while preserving `brain.json` v5 compatibility.
- [x] **Connect the Brain to the Whole Creature (`BrainAutonomy.kt` + Engine Wiring):**
  - Created persisted `BrainAutonomy` (`AUTONOMY_STATE` in `DataStore` + `DosComBackupManager`) tracking bounded `trust`, `energy`, `curiosity`, `shyness`, and last-3 choices — feeding **`WanderEngine`** (`planWander`, `nextWanderDelayMs`), **`IdleAnimationEngine`** (`sleepThresholdProvider`, `SLEEP_RESTED`), **`CompanionOverlayService`** (tap dispositions, `evaluatePlayfulEvent` twin/peek-a-boo choices, `HEADPAT`/`DISCOVERY_PRAISED`/`CHARGING_BOOST`/`SHOO_DISMISS`/`HARD_BONK`/`VERNUX_COMMAND`), **`ReactionBox`**/`ChatInputOverlay`, and **`LocalSpeechEngine`** (greetings, `"how are you"`, and idle chatter flavor).
- [x] **Non-Negotiable Safety Guardrails:**
  - `ActionSafetyShield` (banking/UPI/password protection), Quiet Mode, and direct `DosCom-Vernux` commands always obey immediately regardless of mood/grooming; soft bounds prevent permanently angry/broken states (*zero fake chores*).
- [x] **Transparent Mind Inspector & Tests:**
  - Exposed live `Autonomy` stats + last-3 choices inside Settings (`tvBrainStatus`) & Selective/All Resets, and added JVM unit tests (`BrainAutonomyTest`, updated `DosComBrainTest` & `DosComBackupManagerTest`).

### Phase 11 (`v4.2.0`): Modular Resource Packs *(Complete ✓)*
> Built after Phase 10 (`v4.1.0`). Downloaded on demand from Settings so phones that skip them keep the core APK lightweight with zero extra RAM or background draw.

- [x] **"Smart Meaning Pack" (`~14.2 MB` Download / `~22.4 MB` Unpacked Unbundled `play-services-tflite-java` `INT8` Sentence Encoder, zero `llama.cpp` or bundled `.so` bloat):**
  - Uses Google Play Services **`play-services-tflite-java`** (`FROM_SYSTEM_ONLY` runtime, 2-thread XNNPACK CPU) + pure-Kotlin **`WordPieceTokenizer`** (`30,522` tokens, fixed `seqLen = 32`) + precomputed **34-intent** `all-MiniLM-L6-v2-quant` (`384`-dim) anchor vectors (`MeaningVectorMatcher`), triggered **only** when the `< 1 ms` `DosCom-Vernux` matcher returns `NoMatch`.
  - **Midrange-safe runtime & graceful fallback:** `0%` background CPU & `0 MB` idle RAM; **auto-unloads after ~2 min idle** and on service destroy; falls back cleanly to `DosCom-Vernux` / `LocalSpeechEngine` on de-Googled / MicroG phones without Play Services TFLite.
  - **Verified Distribution (`meaning-pack-v1` GitHub Release):** `smart-meaning-pack-v1.zip` (`14,918,728` bytes, `sha256: 09ee4b418d7a20b58d5cc8f4e589b4d778f0b9b1088dbfc95a6a42a3e246dfe8`) with Settings controls to **Download Pack**, **Verify SHA-256 / TFL3 integrity**, and **Delete Pack**.
- [x] **Native `BiometricPrompt` Lock (`0 KB`, Zero Camera Permission):**
  - Added optional AndroidX `BiometricPrompt` (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL` / `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` on API < 30) lock (`BiometricGuard`) in Settings guarding Backup Export, Backup Import, Selective Mind Reset, and Reset All Settings.

---

## Next-Gen Living Body & Simulation Roadmap (`v4.3.0` → `v5.0.0`)

> **Why this next arc exists:** Phases 1–11 built a strong offline brain (`DosCombrain` + `BrainAutonomy`), `DosCom-Vernux`, Smart Meaning Pack, Safety Shield, and privacy lock (`v4.2.3`).
>
> **Core Principle — Shared Mind, Medium-Native Bodies:** `DosCombrain`, `BrainAutonomy`, memory, and tools stay 100% shared across 2D and 3D, **without forcing 2D sprites and the 3D `DosCom.glb` rig to mimic each other 1:1**:
> - **2D Mode (`Sprites`)** specializes in snappy bezel-gripping Shimeji physics, instant frame swaps, ceiling crawls, and crisp flat-screen silhouettes.
> - **3D Mode (`DosCom.glb` + Simulation)** specializes in full smooth skeletal clip chains (curated companion clips: `Down → Idle → StandUp`, `Jump_Start → Idle → Land`, multi-stage `Fishing`), crossfade pacing, and simulation-learned 3D animation transitions.

### Phase 12 (`v4.3.0`): Decoupled `AWARE` 2D/3D Toggle + Foot-Locked Motion & Autonomous Shimeji Edges *(Complete ✓)*
- [x] **Ultra-Minimal Bezel Wall Track (`LadderOverlayView.kt`, `OverlayLifecycle.kt`):**
  - Replaced the bulky `38dp`-wide bright cyan dual-rail ladder scaffold with a whisper-thin `10dp` translucent bezel light-rail (`4.2dp` micro-rungs flush on the screen edge with vertical fade-in/out gradient) so climbs never cover app content or dwarf tiny DosCom.
- [x] **Prune `DosCom.glb` & Wire the Curated Companion Animations *(Smaller APK + Richer 3D)*:**
  - **Stripped `56` non-companion clips** (`132 -> 76`, **`4.61 MB -> 3.01 MB`** via `scripts/prune_doscom_glb.py` + regenerated `animation_map.json`): removed guns/rifles/bows (`Ranged_1H_*`, `Ranged_2H_*`, `Ranged_Bow_*`), 2H/dual-wield/shield combat (`Melee_2H_*`, `Melee_Dualwield_*`, `Melee_Block*`), death/skeleton RPG clips (`Death_*`, `Skeletons_*`), `T-Pose`, and `EXPERIMENTAL_Medium_Transform`.
  - **Wired hidden living companion clips** to real triggers & `BrainAutonomy` routines (`Sit_Chair_Down -> Sit_Chair_Idle -> Sit_Chair_StandUp` on `AWARE` UI ledges, `Walking_B`/`Walking_C`/`Running_B`/`Crawling`, `Jump_Start -> Jump_Idle -> Jump_Land`, `Jump_Full_Short`, `Fishing_Cast -> Fishing_Idle -> Fishing_Bite -> Fishing_Tug -> Fishing_Reeling -> Fishing_Catch`, `Dodge_Forward/Left/Right`, `Holding_A/B`, `Use_Item`, `Ranged_Magic_Raise/Summon/Spellcasting_Long/Shoot`, `Lockpicking`, `Sawing`, `Chopping`, `Working_C`).
- [x] **Choose `AWARE` Renderer (`2D Smooth Sprites` vs. `3D Model`):**
  - Decoupled intelligence mode (`ALIVE` / `AWAKE` / `AWARE`) from renderer (`SPRITE_2D` vs. `MODEL_3D`) via **"Use 3D Model in AWARE Mode"** in Settings (`AWARE_USE_3D`, synced via `DosComBackupManager`).
  - Full `AWARE` features (UI ledge perching, `Screen Vision OCR`, `Accessibility`, keyboard perch, `find`, `scroll/back/home`) work identically on both renderers.
- [x] **Live 60–120 FPS Reactive Eyes, Blinking & Rotating Galaxy Chest (`CompanionRenderer.kt`):**
  - Added `Choreographer`-paced live procedural overlay locked per sprite frame (`getFrameAnchor`) for natural eye blinking (`2.8–5.6s`), subtle eye gaze & specular glint, joyful `^_^` crescent eyes on cheers/waves/headpats, glowing mouth expressions, and a gently swirling chest stardust spiral.
- [x] **Accessibility-Optional Daily Magic, Keyboard Top-Edge Perch & Earned Props Rule:**
  - Added keyboard/IME top-edge bounds detection (`DosComAccessibilityService.getImeOverlapPx` + `ScreenMetrics.getEffectiveBottomInset` + `checkKeyboardPerchAdjustment`) while keeping daily `UsageAccess` + `Screen Vision OCR` rich without Accessibility.
  - Tuned `ToyBoxSystem` & `RoutineEngine` so random play uses active interactive toys while keeping decorative sticker props earned/command-triggered (`PROPS_ENABLED` toggle honored).
- [x] **Foot-Synced Motion Easing & True Autonomous Screen Play (`WanderEngine.kt` + `BrainAutonomy.kt`):**
  - Added smoothstep acceleration & deceleration curves (`computeStrideEaseFactor`) across floor strides and bezel climbs so starts and stops feel weighted instead of flat sliding.
  - Upgraded `WanderEngine` + `BrainAutonomy` so energetic/curious DosCom can **climb up** side bezels (`ClimbState.CLIMBING_UP`), **crawl upside down** along the top edge (`Crawling`, `180°` roll), and descend smoothly back to the floor.

### Phase 13 (`v4.4.0`): `24-FPS` Sprite Sheets, Missing Action Rows & Bone-Tracked Held Props *(Complete ✓)*
- [x] **Upgrade Core Sprite Sheets (`12` → `24` Frames / Expanded Row Atlas):**
  - Built reproducible CI Three.js + Playwright rendering pipeline (`scripts/render_doscom_sprites.mjs` + `.github/workflows/render-sprites.yml`) outputting calibrated `2x`-SSAA WebP sheets (`24` frames `6x4` for idle/walk/run/wave/cheer/climb/sneak/crawl; `12–16` frames for sit/lie/jump/fishing/work, total `3.8 MB` across all `33` rows) with dynamic grid decoding & ~`24 FPS` cadence in `CompanionRenderer.kt`.
- [x] **Add Missing Poses & Screen-Aligned Camera Angles (`20` → `33` Rows):**
  - Rendered and wired rows `r20..r32`: `Sit_Chair_Idle` / `Sit_Chair_Down`, `Sit_Floor_Down` / `Sit_Floor_StandUp`, `Lie_Down` / `Lie_StandUp`, `Jump_Start` / `Jump_Land`, `Crawling` (L/R), and `Fishing_Cast` / `Fishing_Reeling` / `Fishing_Catch`.
- [x] **Skeleton Bone-Tracked Props (Fix "Floating Sticker Props"):**
  - Exported exact glTF Forward-Kinematics projections of `handslot.r`, `handslot.l`, and `head` plus wrist swing angles into `app/src/main/assets/prop_motion_tracks.json` (`scripts/extract_glb_bone_tracks.py`, loaded by `PropMotionTracks.kt`) and anchored held tool rotation directly at handle/hilt grip pivots (`gripPivotX`, `gripPivotY` in `PropGripTable.kt`), guarded by `PropMotionTracksTest`.

### Phase 14 (`v4.5.0`): Virtual Phone Simulator (`DosComSim`), 3D Clip-Chain Grammar & Pre-Trained Instincts *(Complete ✓)*
- [x] **Offline Multi-Screen Phone Simulator (`DosComSim`):**
  - Built `scripts/doscom_sim.py` simulating `4,000` episodes across Home, Video, Messaging, Reading, Music, Gaming, Late-Night, Charging, Low-Battery, and Quiet Focus across portrait & landscape configurations, reaching `77.5%` held-out scenario accuracy with calibrated LIF excitability (`vThresh = -59.5f`, `inputGain = 1.4f / 3.4f`).
- [x] **Simulation-Trained "Day-1 Instincts" (`base_brain.json`) & 3D Transition Graph:**
  - Exported pre-trained weights to `app/src/main/assets/base_brain.json` (auto-loaded by `DosCombrain.load()` when no user save exists yet) alongside `ClipChainGrammar.kt` (`Sit_Chair_Down -> Idle -> StandUp`, `Jump_Start -> Idle`, `Fishing_*`, seated/lying exit bridges) and smooth `companion.html` crossfades (`180ms`).
- [x] **Automated Spatial & Naturalness Regression Tests (`SpatialAndLifeLoopTest.kt`):**
  - Verified zero standing/arm edge clipping across `720x1280`, `1080x2400`, `1440x3120`, and `2400x1080` at all scales (`0.50..1.00`), valid `base_brain.json` SNN confidence, `ClipChainGrammar`, and `LifeLoop` persistence.
- [x] **`LifeLoop` 10–25 Min Continuity Arcs & Memory Callbacks (`LifeLoopEngine.kt`, `LocalSpeechEngine.kt`):**
  - Added cohesive 10–25 minute arcs (*Cozy Evening*, *Curious Explorer*, *Quiet Focus*, *Playful Bezel*) shaping `RoutineEngine` continuity plus warm callbacks to learned custom phrases, install-day milestones, and active mood arcs in `LocalSpeechEngine`.

### Phase 15 (`v5.0.0`): Decluttered UX, Pace Presets & Final Polish Release *(Complete ✓)*
- [x] **Simple vs. Advanced Settings Reorganization (`activity_settings.xml`, `SettingsActivity.kt`):**
  - Kept daily settings focused at the top (**Mode**, **3D in AWARE Toggle**, **Pace Preset**, **Size**, **Speed**, **Props**, **Sleep**, **Ghost Mode**, **Permissions**), while tucking Spark Core telemetry, birthdays, toggles, backups, Smart Meaning Pack, and Custom AI neatly behind the expandable **"Advanced Mind, Packs & Backups ▾"** card.
- [x] **Companion Pace Presets (`CompanionPacePreset`, `BrainAutonomy.kt`, `SettingsRepository.kt`, `DosComBackupManager.kt`):** Added `Balanced`, `Shimeji Playful`, and `Calm Desk Pet` presets persisted in DataStore + backups and wired live into wander cadence, ceiling/dash activity, and sleep readiness.

### Phase 16 (`v5.1.0` → `v5.2.0-rc1` Final Test Version): Settings & Sleep Timer Audit, Dark-Cosmic UI & Security/Repo Hardening *(Complete ✓ · Final Test Release)*
- [x] **Sleep Timer & Settings Reliability Audit (`SleepTimerPolicy.kt`, `IdleAnimationEngine.kt`, `WanderEngine.kt`, `RoutineEngine.kt`, `CompanionOverlayService.kt`, `PhoneEventReceiver.kt`, `MoodEngine.kt`):** Fixed `isPreparingSleep` deadlocks on interrupted bezel walks (`onSleepNavigationCancelled` + `12s` failsafe), enforced `"Never"` across spontaneous Book/Routine naps while preserving Vernux nap commands, replaced 60 Hz main-thread battery IPC with cached threshold checks, preserved Animation Speed across mood shifts, and guarded async `Spinner` init selections.
- [x] **Dark-Cosmic Obsidian App UI Overhaul (`themes.xml`, `colors.xml`, `activity_settings.xml`, `activity_main.xml`, `MainActivity.kt`, `SettingsActivity.kt`, `OnboardingActivity.kt`):** Replaced stock Material Purple `DarkActionBar` with `NoActionBar` Obsidian & Cyan Glow styling, dark-safe custom spinners (`spinner_item_cosmic`, `spinner_dropdown_cosmic`), live Size/Speed pill values, green/secondary permission status buttons, Hero preview Hub, and sleek Onboarding step pills.
- [x] **Repo Quality, Security & Compliance Audit (`v5.2.0-rc1`):** Disabled Android cloud Auto Backup (`android:allowBackup="false"`), added `SECURITY.md`, `PRIVACY.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue/PR templates, Dependabot config, CI `lintDebug` + `SHA256SUMS.txt` checksums, unified `GPL-3.0` licensing, and linked website/research/wiki resources.
