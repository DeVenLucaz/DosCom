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

### Phase 12 (`v4.3.0`): Decoupled `AWARE` 2D/3D Toggle + Foot-Locked Motion & Autonomous Shimeji Edges
- [ ] **Prune `DosCom.glb` & Wire the ~30 Unused Companion Animations *(Smaller APK + Richer 3D)*:**
  - **Strip non-companion bloat** from `DosCom.glb` (`4.7 MB`) and `animation_map.json`: remove guns/rifles/bows (`Ranged_1H_*`, `Ranged_2H_*`, `Ranged_Bow_*`), 2H/dual-wield/shield combat (`Melee_2H_*`, `Melee_Dualwield_*`, `Melee_Block*`), death/skeleton RPG clips (`Death_*`, `Skeletons_*`), `T-Pose`, and `EXPERIMENTAL_Medium_Transform` — shrinking the 3D asset and APK cleanly.
  - **Wire the ~25–30 hidden living companion clips** to real triggers & `BrainAutonomy` routines:
    - **UI Ledge Leg-Dangling (`AWARE`):** `Sit_Chair_Down` → `Sit_Chair_Idle` → `Sit_Chair_StandUp` on app cards/bars instead of `Sit_Floor_Idle`.
    - **Locomotion & Dodge Variety:** `Walking_B`, `Walking_C`, `Running_B`, `Crawling`, `Walking_Backwards`, `Dodge_Forward`, `Dodge_Left`, `Dodge_Right`, `Hit_B`.
    - **True Jump & Spawn Chains:** `Jump_Start` → `Jump_Idle` → `Jump_Land`, `Jump_Full_Short`, `Jump_Full_Long`, `Spawn_Air`, `Spawn_Ground`.
    - **Multi-Stage Fishing Drama:** `Fishing_Cast` → `Fishing_Idle` → `Fishing_Bite` → `Fishing_Tug` / `Fishing_Reeling` / `Fishing_Struggling` → `Fishing_Catch`.
    - **Held Toys & Curiosity:** `Holding_A`, `Holding_B`, `Holding_C`, `Use_Item`, `Ranged_Magic_Raise`, `Ranged_Magic_Summon`, `Lockpicking`, `Sawing`, `Chopping`, `Working_C`.
- [ ] **Choose `AWARE` Renderer (`2D Smooth Sprites` vs. `3D Model`):**
  - Decouple intelligence mode (`ALIVE` / `AWAKE` / `AWARE`) from renderer (`SPRITE_2D` vs. `MODEL_3D`) via a toggle in Settings (`AWARE_RENDER_STYLE`).
  - Run full `AWARE` features (UI ledge perching, `Screen Vision OCR`, `Accessibility`, `find`, `scroll/back/home`) on either engine — choosing crisp low-battery 2D Shimeji *or* expressive 3D acting freely.
- [ ] **Live 60–120 FPS Reactive Eyes, Blinking & Rotating Galaxy Chest (`CompanionRenderer.kt`):**
  - Upgrade front/near-front 2D poses (`Idle`, `Sit`, `Wave`, `Cheer`, `Lie`) with a live procedural `Canvas` layer rendering at full display refresh rate: smooth eye blinking, gaze tracking toward touches/bubbles/curious notifications, happy `^_^` crescent eyes on headpats, wide `O_O` eyes during throws, sleepy half-lids, glowing dash mouth expressions, and a gently rotating stardust nebula glint over his chest spiral (`astro-front.png` look!).
- [ ] **Accessibility-Optional Daily Magic & Earned Props Rule:**
  - Keep core presence (`keyboard top-edge perch`, `VIDEO`/landscape chill resting, `WORK`/reading quiet corner tuck, `Screen Vision OCR` finding) magical with **Overlay + Usage Access** alone (Accessibility stays an optional Pro bonus so ColorOS Restricted Settings never breaks the creature).
  - Reserve props/hats cleanly for **earned special moments** (headphone boombox, birthday cake/party horn, night reading book, rare discovered treasures) so they complement instead of constantly covering his glowing eyes & spiral galaxy chest.
- [ ] **Foot-Synced Motion & Natural Easing (`WanderEngine.kt` + `CompanionRenderer.kt`):**
  - Replace flat constant-speed horizontal slides with smooth acceleration/deceleration curves synced to actual sprite step cadence (no *"ice-skating"* drift).
  - Add brief anticipation, squash/lean, and settle frames (`~120–180ms`) between walking, stopping, jumping, and sitting so transitions stop snapping abruptly.
- [ ] **True Autonomous Screen Play *(Not Only Bottom-Floor Patrolling)*:**
  - Upgrade `WanderEngine` + `BrainAutonomy` so energetic/curious DosCom can **climb up** side bezels on its own, **crawl upside down** along the top status bezel, hop spontaneously between screen cards/ledges (`AWARE`), and hang legs playfully over UI edges.

### Phase 13 (`v4.4.0`): `24-FPS` Sprite Sheets, Missing Action Rows & Bone-Tracked Held Props
- [ ] **Upgrade Core Sprite Sheets (`12` → `24` Frames / Expanded Row Atlas):**
  - Build a reproducible rendering pipeline (headless Blender / Three.js over `DosCom.glb` in CI) rendering smooth `24-frame` (`~24–30 FPS`) `2x`-SSAA WebP sheets for core locomotion and Shimeji poses (or optional downloadable HD 24-FPS Sprite Pack if size exceeds core target).
- [ ] **Add Missing Poses & Screen-Aligned Camera Angles (`20` → `30+` Rows):**
  - Render true 2D screen-aligned Shimeji rows from the pruned `DosCom.glb` companion clip set: front-friendly **Sit (`Down` / `Idle` / `StandUp`)**, smooth rising **`Lie_Down` & `Lie_StandUp`**, **`Jump_Start` / `Jump_Idle` / `Jump_Land`**, **`Crawling` (top-edge / floor crawl)**, **wall-gripping climbs**, **`Fishing_Cast` / `Fishing_Reeling` / `Fishing_Catch`**, and **blinking / glancing micro-idles** so DosCom feels alive even when standing still.
- [ ] **Skeleton Bone-Tracked Props (Fix "Floating Sticker Props"):**
  - Export frame-by-frame `(x, y, rotationDeg)` tracks directly from `DosCom.glb` bones (`handslot.r`, `handslot.l`, `head`) into `prop_motion_tracks.json` so held tools follow wrist swings per frame, plus bake dedicated hand-in-grip hero variants for flagship toys (`Sword`, `Fishing Rod`, `Umbrella`).

### Phase 14 (`v4.5.0`): Virtual Phone Simulator (`DosComSim`), 3D Clip-Chain Grammar & Pre-Trained Instincts
- [ ] **Offline Multi-Screen Phone Simulator (`DosComSim`):**
  - Build a fast JVM/Python environment simulating `10,000+` phone episodes across Home, Video/YouTube, Messaging, Reading, Music, Gaming, Late-Night, Charging, and Banking contexts across portrait/landscape resolutions (`720p`, `1080p`, `1440p`).
- [ ] **Simulation-Trained "Day-1 Instincts" (`base_brain.json`) & 3D Transition Graph:**
  - Train `DosCombrain` SNN inside `DosComSim` for timing, resting vs. playful pacing, and natural **3D clip-chain grammar** (unlocking smooth multi-clip `DosCom.glb` sequences like `Sit_Floor_Down → Sit_Floor_Idle → Sit_Floor_StandUp`, `Jump_Start → Jump_Idle → Jump_Land`, `Fishing_Cast → Bite → Reeling → Catch`) tailored specifically to 3D movement without locking 2D to the same timing — while continuing to learn uniquely from *your* real grooming.
- [ ] **Automated Spatial & Naturalness Regression Tests:**
  - Verify zero bezel/edge cutoffs across all poses (stand, wave, sit, lie, ceiling crawl, UI ledge perch) and smooth pacing recovery in CI before APK release.
- [ ] **`LifeLoop` 10–30 Min Continuity Arcs & Memory Callbacks:**
  - Replace isolated 5-second random timer interrupts with cohesive **mood arcs** (*Cozy Evening*, *Curious Explorer*, *Quiet Focus*, *Playful Bezel*) across `RoutineEngine` & `BrainAutonomy`, plus warm memory callbacks in `LocalSpeechEngine` (*remembering learned slang, late-night pace, and shared milestones*).

### Phase 15 (`v5.0.0`): Decluttered UX, Pace Presets & Final Polish Release
- [ ] **Simple vs. Advanced Settings Reorganization:**
  - Keep main Settings focused on clean daily choices (**Mode**, **2D/3D Renderer**, **Pace Preset**, **Size**, **Sleep**), tucking telemetry/Weights Inspector/Biometrics/Meaning Pack/Custom AI behind an expandable **"Advanced Mind & Packs"** card.
- [ ] **Companion Pace Presets:** Add `Shimeji Playful` / `Balanced` / `Calm Desk Pet` pacing presets on top of `BrainAutonomy`, then run full on-device side-by-side Shimeji & 3D/2D `AWARE` polish QA.
