# Changelog

## [5.4.0] - 2026-12-28 *(Custom Bespoke Dance Clips & Clean Prop-Free Visuals)*
### Added & Improved
- **`5` Bespoke Keyframed Musical Dance Clips (`DosCom.glb`: `86 → 91` clips, `47 → 52` 2D Sprite Rows):**
  - Authored `Dance_SideSlide` (forward-facing horizontal moonwalk glide), `Dance_BounceGroove` (upbeat double knee-bounce & head-bob), `Dance_WaveRhythm` (alternating raised-arm disco wave), `Dance_SpinPop` (happy 360° pirouette + bounce finish), and `Dance_PopLock` (crisp 4-beat isolation pops) directly onto `DosCom.glb`'s `23`-bone rig (`scripts/build_custom_dance_clips.py`), rendered at `2x`-SSAA WebP (`r47..r51`) with updated FK tracks (`prop_motion_tracks.json`).
  - Removed gym exercises (`Push_Ups`, `Sit_Ups`), zombie walks (`Skeletons_Walking`), tilted dodge freezes, and combat weapon spins from the music dance pool (`DanceChoreographyEngine.kt`).
  - Added a live beat-rhythm driver (`computeBeatMotion`) syncing smooth horizontal screen slides (`±24dp`), rhythmic `squashY` knee bounces, gentle shoulder leans, and pulsing cyan chest glow to both 2D sprites and 3D `DosCom.glb`.
- **Props Hidden by Default & Prop-Free Reactive FX (`SettingsRepository.kt`, `CompanionRenderer.kt`, `CompanionOverlayService.kt`):**
  - Set `props_enabled_v2` default to `false` and hid the cluttered props toggle in Settings so DosCom renders cleanly with zero floating/mismatched prop overlays.
  - Updated **Darkness Flashlight**, **Live Music Dance**, **Party Time**, and idle glass peeks to rely cleanly on expressive body poses, glowing chest/eye aura, and `ScreenFxOverlayView` particle/spotlight FX.

## [5.3.0] - 2026-12-28 *(3D-Matched Props, Music Dance Floor & Living Presence)*
### Added & Improved
- **Re-Created All `26` Props in Matching 3D Cosmic PBR Vinyl Style (`render_doscom_props.mjs`, `toy_props_sheet.webp`, `PropGripTable.kt`):**
  - Replaced flat cartoon-outlined 2D illustrations with `2x`-SSAA Three.js (`RoomEnvironment + ACESFilmic`) satin-vinyl/titanium/gold/cyan-LED 3D models sharing DosCom's exact cosmic lighting rig while popping clearly against his obsidian body.
  - Recalibrated eyewear (`SUNGLASSES`, `OVERSIZED_GLASSES`, `BINOCULARS`) to sit squarely over DosCom's wide-set eyes and raised hats (`PARTY_HAT`, `PILOT_HAT`, `DETECTIVE_HAT`, `PIRATE_HAT`) to perch cleanly on his pointed hood.
- **Resurrected `10` Curated Clips (`DosCom.glb`: `76 -> 86` clips) + `14` New `2x`-SSAA 2D Sprite Rows (`r33..r46`, `47` total):**
  - Restored `Running_Strafe_Left/Right`, `Melee_2H_Attack_Spin/Spinning`, `Melee_1H_Attack_Jump_Chop`, `Melee_1H_Attack_Slice_Horizontal`, `Melee_Unarmed_Attack_Kick`, `Skeletons_Taunt`, `Skeletons_Walking`, and `Death_A` from pre-prune archive while keeping guns/bows/combat-bloat excluded.
  - Rendered dedicated `2x`-SSAA 2D sprite sheets & `prop_motion_tracks.json` trajectories for strafes, 360° spin, dodges (`Dodge_Left/Right`), magic steps (`Raise/Spellcasting/Shoot`), robot dance, martial kick, `Sit_Ups`, `Sit_Chair_StandUp`, and `Death_A`.
- **Live Music Dance Floor (`DanceChoreographyEngine.kt`, `TimeReactionEngine.kt`, `ScreenFxOverlayView.kt`):**
  - Zero-permission `AudioManager.isMusicActive` detection launches non-repeating dance mixes (boombox, hops, side shuffles, 360° spins, floor breakdance, chill night sways) with floating neon music notes (`♪`/`♫`) and beat pulse rings, plus user-taught combos (*"teach dance spin shuffle wave"*).
- **Room Darkness Flashlight, Tilt-Gravity Surfing, Charger Sparks & Showstoppers:**
  - `Sensor.TYPE_LIGHT` darkness detection pulls out `FLASHLIGHT` with a soft translucent cyan spotlight cone on `ScreenFxOverlayView` in dark rooms.
  - `Sensor.TYPE_ACCELEROMETER` low-pass tilt causes DosCom to lean into steep side tilts (`Dodge_Left/Right`) and surf leaving glowing cyan footprints.
  - Electric charger sparks (`ACTION_POWER_CONNECTED`), movie-corner dimmed watching in `VIDEO` apps, randomized camera photobombs, extended-idle glass ripple knocks, and **7 new `DosCom-Vernux` commands** (`dance`, `stop dancing`, `teach dance`, `do a magic trick`, `knight mode`, `party time`, `play dead` — `41` total intents).

## [5.2.0-rc2] - 2026-12-28 *(Ghost & Telemetry Hardening)*
### Fixed & Improved (Real-World Multi-Day Usage Audit)
- **Smart Auto-Yield `Semi-Ghost`, Silent `Full Ghost` & Compact Interactive Hit-Box (`GhostModePolicy.kt`, `OverlayLifecycle.kt`, `TouchCoordinator.kt`, `CompanionOverlayService.kt`):**
  - Replaced the `160dp × 160dp` touch-blocking square with a body-fitted touch proxy (~65% less blocked background air at default scale) while keeping props, 2D sprites, and 3D GLB unclipped on a non-touchable canvas.
  - Upgraded **Semi-Ghost (`65%`)** to **Smart Auto-Yield** (true zero-block pass-through inside active apps, games & open IME keyboards, auto-restoring `Interactive` on calm Launchers or via **Wake `25s`** in the ongoing notification).
  - Made **Full Ghost (`30%`)** truly locked and silent pass-through everywhere, muting autonomous speech/chirps until disabled via notification, Quick Tile, or Settings.
  - Added Android Quick Settings tile (**`DosComTileService`**, `Interactive → Semi-Ghost → Full Ghost`) plus 1-tap notification controls across all modes.
- **Ghost-Isolated SNN & Fixed Brain Telemetry Starvation (`RoutineEngine.kt`, `BrainManager.kt`, `BrainAutonomy.kt`, `AppPreferenceMemory.kt`):**
  - Froze SNN rewards, idle penalties, and `quietStrikes` while in Ghost pass-through (`RoutineEngine.isBrainFrozenForGhost`), tracking per-app Ghost usage separately via non-punitive `AppPreferenceMemory.recordGhostPreference()`.
  - Prevented app switches (`APP_CONTEXT_CHANGED`), shakes, friendly single taps, and gentle repositioning drags (`< 900 dp/s` fling threshold) from firing false `-0.45f` / `SHOO_DISMISS` penalties that tanked `trust` and locked `OTHER` apps into permanent Quiet Mode.
  - Fixed `BrainManager.saveDebounced()` dropping dirty `learn()` updates inside the `30s` window (added scheduled coroutine flush) and added gentle `+0.015` `trust` comfort recovery during `SLEEP_RESTED`.
  - Added unit tests in `GhostModePolicyTest.kt` and `BrainAutonomyTest.kt`.

## [5.2.0-rc1] - 2026-12-26 *(Final Test Version)*
### Security, Quality & Repository Hardening
- **Zero Cloud Auto-Backup (`AndroidManifest.xml`):** Disabled Android OS automatic cloud backup (`android:allowBackup="false"`) so private `brain.json`, habits, and optional Custom AI keys never sync to Google Drive (all backups stay explicit user-triggered SAF exports via `DosComBackupManager`).
- **Dual-License Boundary (`LICENSE`, `LICENSE-AI-CORE.md`):** Separated App Shell licensing (**GNU GPL-3.0**) from the Experimental AI Core (**PolyForm Noncommercial 1.0.0** across **Spark Core `v3.2.0`** SNN + `base_brain.json` + `doscom_sim.py`, **DosCom-Vernux `v1.0.0`**, and `ai/` Meaning Pack tooling with Apache-2.0 attribution for upstream `all-MiniLM-L6-v2`).
- **GitHub Community, Privacy & Security Standards:** Added [`SECURITY.md`](SECURITY.md), [`PRIVACY.md`](PRIVACY.md), [`CONTRIBUTING.md`](CONTRIBUTING.md), [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md), issue/PR templates, Dependabot weekly checks, `SHA256SUMS.txt` release checksums, `./gradlew lintDebug` CI auditing, least-privilege workflow `permissions: contents: read`, and separated dual-license docs across `README.md` and `LICENSE-AI-CORE.md`.
- **Discoverability & Docs Links:** Added showcase website (`https://devenlucaz.github.io/DevLuz/`), technical research (`research.html#doscom-snn`), and live Wiki (`DeVenLucaz/DosCom/wiki`) references directly to the repo homepage and README.

## [5.1.0] - 2026-12-26
### Fixed (Complete Settings & Sleep Timer Audit)
- **Sleep Timer Reliability & Performance (`SleepTimerPolicy.kt`, `IdleAnimationEngine.kt`, `WanderEngine.kt`, `RoutineEngine.kt`, `CompanionOverlayService.kt`, `PhoneEventReceiver.kt`):**
  - Fixed `isPreparingSleep` deadlocks when walking toward the edge bezel to sleep was interrupted by app switches, routine cancels, or new `walkTo` calls (`onSleepNavigationCancelled` + `12s` safety timeout + `cancelSleepPreparation()`).
  - Enforced **"Never"** (`Long.MAX_VALUE`) across autonomous `Book` ToyBox / routine naps (`triggerBookNap(explicitUserCommand = false)`), while preserving explicit Vernux sleep commands (*"take a nap"*, *"bedtime"*).
  - Eliminated 60 Hz main-thread `registerReceiver` Binder IPC inside Choreographer `doFrame` via `3,000ms`-cached `SleepTimerPolicy.computeEffectiveSleepMs` (also keeping `"1 min"` timers predictably inside `50–70s`).
  - Reset idle sleep countdown when Sleep Timer changes or screen turns ON (`ACTION_SCREEN_ON`), woke DosCom immediately if `"Never"` is chosen mid-sleep, and prevented `SettingsActivity` `Spinner.setSelection` async callbacks from firing before initial state settled.
- **Animation Speed Preservation (`MoodEngine.kt`, `CompanionOverlayService.kt`):** Decoupled mood velocity adjustments (`moodAnimSpeedMultiplier`) from the user's `Animation Speed` seekbar and Silent Mode multiplier so chat moods no longer overwrite user slider preferences.

### Improved (Dark-Cosmic App UI Overhaul)
- **Theme, Contrast & Custom Cosmic Spinners (`themes.xml`, `colors.xml`, `spinner_item_cosmic.xml`, `spinner_dropdown_cosmic.xml`, `spinner_bg_cosmic.xml`):** Replaced stock Material Purple (`#6200EE`) `DarkActionBar` with `NoActionBar` Deep-Space Obsidian (`#060913`) & Cyan Glow (`#00E5FF`) styling and dark-safe custom Spinner rows/dropdowns immune to phone Light Mode.
- **Redesigned `MainActivity`, `SettingsActivity` & `OnboardingActivity`:** Added a live animated mascot hero preview hub (`MainActivity`), a DosCom Studio hero header + live size/speed pill readouts + emerald/secondary permission status buttons + `onResume` external state sync (`SettingsActivity`), and cohesive Step progress pills & gradient CTAs across all 9 onboarding screens.

## [5.0.0] - 2026-12-25
### Added & Improved (Phases 13–15)
- **33-Row Up-to-24-FPS `2x`-SSAA Sprite Atlas (`render_doscom_sprites.mjs`, `CompanionRenderer.kt`)**: Re-rendered and expanded sprites from `20` to `33` rows (`r00..r32`), upgrading locomotion, idles, wave, cheer, climbs, sneak, and crawls to crisp `24`-frame (`6x4`) sheets alongside new dedicated poses (`Sit_Chair_Idle/Down`, `Sit_Floor_Down/StandUp`, `Lie_Down/StandUp`, `Jump_Start/Land`, `Crawling`, `Fishing_Cast/Reeling/Catch`).
- **Bone-Tracked Held Props (`extract_glb_bone_tracks.py`, `PropMotionTracks.kt`, `PropGripTable.kt`)**: Projected true glTF Forward-Kinematics bone trajectories (`handslot.r`, `handslot.l`, `head`, wrist angles) into `prop_motion_tracks.json` and shifted sword/rod/umbrella/flashlight rotation pivots directly to the hand grip (`gripPivotX`, `gripPivotY`), eliminating static floating stickers.
- **Calibrated LIF Spiking + `DosComSim` Day-1 Brain (`DosCombrain.kt`, `doscom_sim.py`, `base_brain.json`)**: Calibrated LIF firing threshold (`vThresh = -59.5f`, `inputGain = 1.4f / 3.4f`) so `consciousCore` spikes richly (`20–43/80` neurons) instead of stalling at rest, trained `4,000` simulated phone contexts (`77.5%` held-out instinct accuracy), and bundled `base_brain.json` Day-1 priors for fresh installs.
- **3D Clip-Chain Grammar & `LifeLoop` Continuity (`ClipChainGrammar.kt`, `LifeLoopEngine.kt`, `LocalSpeechEngine.kt`, `companion.html`)**: Added smooth skeletal `Down -> Idle -> StandUp` & multi-stage fishing chains (`180ms` crossfades), `10–25 min` continuity arcs (*Cozy Evening*, *Curious Explorer*, *Quiet Focus*, *Playful Bezel*), and warm memory callbacks in speech.
- **Decluttered Settings & Companion Pace Presets (`SettingsActivity.kt`, `activity_settings.xml`, `BrainAutonomy.kt`, `SettingsRepository.kt`, `DosComBackupManager.kt`)**: Organized daily controls at the top, tucked diagnostics/Backup/Meaning Pack/Custom AI behind an expandable **"Advanced Mind, Packs & Backups"** card, and added **Companion Pace Presets** (`Balanced`, `Shimeji Playful`, `Calm Desk Pet`).
- **Regression Tests**: Added [PropMotionTracksTest.kt](app/src/test/java/com/devenlucaz/doscom/character/PropMotionTracksTest.kt) and [SpatialAndLifeLoopTest.kt](app/src/test/java/com/devenlucaz/doscom/brain/SpatialAndLifeLoopTest.kt) plus pace preset coverage in `BrainAutonomyTest` and `DosComBackupManagerTest`.

## [4.3.0] - 2026-12-25
### Added & Improved
- **Whisper-Thin Bezel Wall Track (`LadderOverlayView.kt`, `OverlayLifecycle.kt`)**: Replaced the oversized `38dp`-wide bright cyan ladder scaffold with an ultra-subtle `10dp` translucent bezel micro-rail (`4.2dp` grip track fading softly at both ends) so bezel climbs never cover content or dwarf DosCom.
- **Pruned `DosCom.glb` & Wired Hidden Companion Animations (`scripts/prune_doscom_glb.py`, `animation_map.json`)**: Stripped `56` non-companion gun/bow/2H-sword/skeleton/death clips (`132 -> 76`, **`4.61 MB -> 3.01 MB`**), added `GlbAssetManifestTest` validation, and wired unused clips (`Sit_Chair_Down -> Sit_Chair_Idle` on UI ledges, `Jump_Start` launch, `Fishing_Bite -> Tug -> Reeling -> Catch`, `Walking_B/C`, `Running_B`, `Crawling`, `Holding_A/B`, `Sawing`, `Lockpicking`, `Working_C`, `Dodge_Left/Right/Forward`, `Ranged_Magic_Raise/Summon`).
- **Decoupled `AWARE` 2D/3D Renderer Toggle (`SettingsActivity.kt`, `SettingsRepository.kt`, `DosComBackupManager.kt`)**: Added **"Use 3D Model in AWARE Mode"** (`aware_use_3d`) so full `AWARE` screen vision, OCR, Accessibility, and ledge perching work cleanly on either crisp low-power 2D sprites or the 3D `DosCom.glb` rig.
- **Live 60–120 FPS 2D Face Expressions & Galaxy Chest (`CompanionRenderer.kt`)**: Added `Choreographer`-paced frame-locked live eye blinking, subtle gaze/gleam, `^_^` happy crescent eyes on waves/cheers/headpats, glowing mouth arcs, and a slow-rotating stardust spiral shimmer over his chest orb.
- **Foot-Synced Motion Easing, Autonomous Bezel Climbs & Keyboard Perch (`WanderEngine.kt`, `BrainAutonomy.kt`, `ScreenMetrics.kt`, `DosComAccessibilityService.kt`)**: Added smoothstep stride & climb acceleration/deceleration (`computeStrideEaseFactor`), autonomous upward bezel climbs (`ClimbState.CLIMBING_UP`) with top-edge upside-down `Crawling`, soft keyboard (`IME`) top-edge perching, and Earned Props tuning (`ToyBoxSystem.kt`, `RoutineEngine.kt`).

## [4.2.3] - 2026-12-25
### Fixed
- **Wake-Up Upright Alignment (`IdleAnimationEngine.kt`, `CompanionRenderer.kt`, `TouchCoordinator.kt`)**: Fixed DosCom appearing sideways/half-tilted when tapped awake from sleep — `wakeUp()` now clears lingering tilt/yaw offsets (`bodyRotation`, `bodyRotationY`) immediately, stands straight up in 2D (`Idle_A`) instead of holding the 3/4-angled `body_r08` sitting frame for `2.4s`, and uses density-scaled `8dp` tap-drag slop so waking taps don't misfire drag tilts.

## [4.2.2] - 2026-12-25
### Fixed
- **Voice Input Visibility on Android 11–15 (`AndroidManifest.xml`)**: Added `<intent><action android:name="android.speech.RecognitionService" /></intent>` inside `<queries>` so `SpeechRecognizer.isRecognitionAvailable()` does not hide the chat microphone button on Android 11+.
- **Accessibility Click Event Subscription (`accessibility_service_config.xml`)**: Added `typeViewClicked|typeViewLongClicked|typeViewSelected` to `accessibilityEventTypes` so `RepeatDetector` receives real click events when Accessibility is enabled.
- **Permission UX & Restricted Settings Guidance (`PermissionHelper.kt`, `OnboardingActivity.kt`, `SettingsActivity.kt`, `activity_settings.xml`)**: Added Settings controls & live status for Voice Microphone (`RECORD_AUDIO`) and App Notifications (`POST_NOTIFICATIONS`), unlocked Onboarding Step 6 (Mic) for `AWAKE` mode as well, and kept **Allow Restricted Settings (App Info)** accessible whenever Accessibility OR Notification Peeks are locked on Android 13+.

## [4.2.1] - 2026-12-25
### Fixed & Added
- **Standing & Sleep Edge Cutoff Fix (`CompanionOverlayService.kt`)**: Adjusted `getHorizontalEdgeOffsetPx()` to preserve DosCom's full relaxed/waving arm width (`0.24 * drawSize + 4dp` clearance) so arms, hands, and shoulders never clip outside the screen edge while standing or snapping, and added right-side margin clamping in `onBeforeSleep` for the lying sleep pose.
- **Pixel-Calibrated Prop Sizing & Pose Tracking (`PropGripTable.kt`)**: Enlarged eyewear (`SUNGLASSES`, `OVERSIZED_GLASSES`, `BINOCULARS`) and hats (`PARTY_HAT`, `PILOT_HAT`, `DETECTIVE_HAT`, `PIRATE_HAT`) to match real measured sprite eye (`-0.140f` Y, `0.219` span) and crown geometry, shifted handheld tools outward to sit directly in DosCom's hands clear of the belly spiral, fixed sitting vertical offset (`+0.115f`), and added side-walk eyewear tracking (`±0.088f`).
- **Props On/Off Toggle (`CompanionRenderer.kt`, `SettingsActivity.kt`, `SettingsRepository.kt`, `DosComBackupManager.kt`)**: Added **"Show Toys, Hats & Glasses (Props)"** toggle in **Settings → Behavior** (synced to backups) to show or hide all hats, glasses, toys, and discovery props cleanly in both 2D and 3D modes.

## [4.2.0] - 2026-12-25
### Added
- **Optional Smart Meaning Pack (`MeaningPackManager.kt`, `SmartMeaningEngine.kt`, `WordPieceTokenizer.kt`, `MeaningVectorMatcher.kt`)**: Added an on-demand `~14.2 MB` zipped (`~22.4 MB` unpacked) unbundled `play-services-tflite-java` `all-MiniLM-L6-v2` INT8 sentence encoder with pure-Kotlin BERT WordPiece tokenization and precomputed 34-intent cosine anchors (`scripts/build_meaning_pack.py`), triggered only when deterministic `< 1 ms` `DosCom-Vernux` matching returns `NoMatch`.
- **Midrange-Safe Execution & Safety Parity (`QueryRouter.kt`, `CompanionOverlayService.kt`)**: Uses 2-thread XNNPACK CPU delegates via `FROM_SYSTEM_ONLY`, automatically unloads after 2 minutes idle (`0 MB` idle RAM / `0%` idle CPU), gracefully falls back on de-Googled phones, routes every semantic hit through `ActionSafetyShield`, and learns mid-confidence confirmations via *"Did you mean...?"*.
- **Settings Pack Controls & SHA-256 Verification (`SettingsActivity.kt`, `activity_settings.xml`)**: Added Download / Progress / Verify SHA-256 / Delete Pack controls backed by `meaning-pack-v1` release asset `09ee4b418d7a20b58d5cc8f4e589b4d778f0b9b1088dbfc95a6a42a3e246dfe8`.
- **Optional Native `BiometricPrompt` Lock (`BiometricGuard.kt`, `SettingsRepository.kt`, `DosComBackupManager.kt`)**: Guarded Backup Export, Backup Import, Selective Mind Reset, and Reset All Settings using Android's system biometric/PIN credential prompt (`0 KB` camera code).
- **JVM Unit Tests**: Added `WordPieceTokenizerTest`, `MeaningVectorMatcherTest`, and biometric lock preference coverage in `DosComBackupManagerTest`.

## [4.1.0] - 2026-12-25
### Added & Improved
- **Smarter `DosCombrain` SNN Rule (`DosCombrain.kt`, `BrainManager.kt`)**: Replaced the naive flat epoch addition loop with spike rate-coding, running reward-baseline advantage, softmax prediction-error gating, L2 homeostatic weight decay, eligibility traces, bounded `MAX_EPISODES = 96` episodic experience replay, and 30-second debounced persistence (`BrainManager.saveDebounced` + `flushNow`).
- **Brain Autonomy Layer (`BrainAutonomy.kt`)**: Persisted explicit grooming traits (`trust`, `energy`, `curiosity`, `shyness`, and last-3 choices) synced across `DataStore` and `DosComBackupManager`, shaping `WanderEngine` pace/destinations, `IdleAnimationEngine` sleep readiness & rest recovery, single-tap dispositions, playful twin/Peek-a-Boo decisions, `RoutineEngine`, and `LocalSpeechEngine` mood flavor — while `ActionSafetyShield`, Quiet Mode, and direct `DosCom-Vernux` commands always take immediate priority.
- **Reward Hygiene & Mind Inspector (`RoutineEngine.kt`, `SettingsActivity.kt`)**: Removed oversized 8s blind self-reward in favor of gentle 14s exploration, guarded explicit praise credits behind `hasRecentExecutedRoutine(30s)`, and displayed live Autonomy stats + recent choices in Settings & Selective Reset.
- **Unit Tests**: Added `BrainAutonomyTest` alongside expanded `DosComBrainTest` & `DosComBackupManagerTest`.

## [4.0.3] - 2026-12-25
### Added & Polished
- **Rebuilt 26 Distinct-Color 3D Vinyl-Toy Props (`toy_props_sheet.webp`)**: Replaced all legacy flat 2D stickers with a cohesive `6×5` (`1536×1280`, exact `256×256` transparent cells, `290 KB` WebP) sculpted 3D vinyl-toy prop atlas featuring bright contrasting colors and crisp dark outlines across all `26` `PropType` entries (zero shared/duplicate slots).
- **Calibrated Per-Prop Grip Table (`PropGripTable.kt`, `CompanionRenderer.kt`)**: Replaced the single hardcoded offset with calibrated eye/crown/hand/lap/floor anchors (`centerLocked` hats & glasses, left-facing horizontal flips for directional tools, bounce squash tracking, and `Sit_Floor` / `PickUp` pose overrides).
- **All 26 Props Wired**: Connected `FLASHLIGHT` (`"torch on"`), `PARTY_HORN` (cheers/birthdays), `TINY_PHONE` (notification peeks & social apps), `DETECTIVE_HAT` (`"find"` searches), `PIRATE_HAT` (`MAPS`), `SUNGLASSES` (`CAMERA`/`GAMING`), `UMBRELLA` & `OVERSIZED_GLASSES` (`ToyBoxSystem`).
- **Phase 9 Stability & Cleanups**: Removed `runBlocking(Dispatchers.IO)` cold-start stalls in `ModeManager`, `BirthdaySystem`, and `EmotionalMemory`; normalized `HomeCornerSystem` to orientation-independent screen fractions `(0..1)`; removed `ACTION_BATTERY_CHANGED` wakeups in `PhoneEventReceiver`; and deleted dead `TouchModeManager.kt`, `CoordinateMapper.kt`, `ClimbEngine.startClimb()`, `EMOTION_MEMORY`, `NEW_INSTALL`, and 13 unused `AnimationState` fields.

## [4.0.2] - 2026-12-25
### Fixed
- **Audit Repair of `v3.9.2` – `v4.0.1` Features**:
  - **Shimeji & Peek-a-Boo Visuals (`PeekABooOverlayView.kt`, `CompanionRenderer.kt`, `IdleAnimationEngine.kt`)**: Replaced the generic dark Peek-a-Boo oval + eye dot with the actual cropped waving DosCom sprite (`body_r06` + mode-tinted `eyes_r06`); wired `squashFactor` into live `scaleX`/`squashY` bounce squashes; hid mid-air floor shadows during ceiling/wall clings and mapped 3D `Climb_Ladder` wall-cling cleanly to `Interact`.
  - **No More Standing Sleep & Off-Screen Strides (`IdleAnimationEngine.kt`, `TimeReactionEngine.kt`, `WanderEngine.kt`, `ScreenMetrics.kt`, `companion.html`)**: Delayed `isSleeping` & `Zzz` until floor arrival, guarded photobomb/birthday/physics/shake resets when sleeping, mapped 2D `Lie_StandUp` to rising row 8, synced 3D lying camera orbit, subtracted `WindowInsets` bottom nav bar height, added safe horizontal stride padding + deceleration, and re-clamped on rotation.
  - **`find` & Safety Shield Repairs (`DosComIntentCatalog.kt`, `QueryRouter.kt`, `LocalVisionEngine.kt`, `AccessibilityScanner.kt`, `ActionSafetyShield.kt`)**: Enabled `screen_find` in `AWAKE` mode, separated `"show me treasures"` (`creature_treasures`), ranked OCR/Accessibility matches by full-phrase/multi-word score instead of first substring hit, and scanned captured OCR text in `AWAKE` before confirming/copying OTPs even without Usage Access.
  - **Discoveries, Bubbles, Audio & Permissions (`DiscoverySystem.kt`, `SpeechBubble.kt`, `SoundChirpEngine.kt`, `SettingsActivity.kt`, `MainActivity.kt`, `VoiceInputService.kt`, `RepeatDetector.kt`, `ReactionBox.kt`)**: Fixed the 1.85s discovery Show-and-Tell wipe race + wired Show-and-Tell to manual explore & birthday gifts; replaced stacked overlapping bubbles and measured tall bubbles dynamically; fixed `SoundChirpEngine` `Dispatchers.Default` blocking + HAL buffer size; kept Screen Vision refreshable on Android 14+; exposed Notification Peeks & Battery Keep-Alive buttons in Settings; filtered `RepeatDetector` to real click events; added `RECORD_AUDIO` & cancel cleanup in `VoiceInputService`; and made `ReactionBox` a compact clamped pill.

## [4.0.1] - 2026-12-25
### Fixed
- **Fixed `"find ..."` OCR & Missing-Permission Feedback (`ScreenReader.kt`, `LocalVisionEngine.kt`, `KeywordExtractor.kt`, `CompanionOverlayService.kt`)**: Fixed `"find X"` passing raw phrases to OCR and added clear missing-permission messages.

## [4.0.0] - 2026-12-25
### Added & Refactored
- **Modular Service Architecture (`TouchCoordinator.kt`, `QueryRouter.kt`, `OverlayLifecycle.kt`)**: Extracted gesture/headpat/velocity tracking, DosCom-Vernux query & safety routing, and window/FGS/ladder/Ghost Mode lifecycle cleanly out of `CompanionOverlayService.kt`.
- **Local Ownership Tools (`DosComBackupManager.kt`, `SettingsActivity.kt`)**: Added one-tap Android SAF **Export / Import Backup** (`brain.json` + Vernux learned phrases & style + safe DataStore preferences, excluding API keys) plus a **Selective Reset** menu (SNN Brain only, Vernux vocabulary/style only, Habits & corner only, Discoveries only, or All).
- **Onboarding Polish (`OnboardingActivity.kt`)**: Added quick gesture, headpat, cheat-sheet, and backup tips on the final onboarding screen alongside ColorOS/Obtainium Restricted Settings guidance.
- **Unit Test Coverage**: Added `DosComBackupManagerTest` (`29` total JVM unit tests guarded in CI).

## [3.9.3] - 2026-12-25
### Added
- **Shimeji Throw Physics & App UI Ledge Perching (`ShimejiPhysics.kt`, `DosComAccessibilityService.kt`)**: Velocity-tracked gravity throws with floor bounces, wall cling, upside-down ceiling cling, and `AWARE` ledge perching via `AccessibilityNodeInfo.getBoundsInScreen` (skipping protected banking/UPI apps & passwords).
- **Playful FX, Peek-a-Boo & Temporary Twin (`ScreenFxOverlayView.kt`, `PeekABooOverlayView.kt`)**: Fading glowing cyan footprints, heart/sparkle bursts, interactive edge Peek-a-Boo eye, ~20s translucent buddy twin easter egg (`SPRITE_2D`), and a 15s bottom-bezel *"Chase My Finger"* mini-game.
- **Micro-Haptics & Pure-Math Chirps (`HapticFeedbackHelper.kt`, `SoundChirpEngine.kt`)**: Subtle vibrations synced to bonks/bounces/ladder rungs/headpats and optional `0 KB` procedural `AudioTrack` chirps (auto-muted in Silent/Quiet Mode & vibrate/silent ringer).
- **Pet & Toddler Soul (`ToddlerGrowthStage.kt`, `PhoneEventReceiver.kt`, `LocalSpeechEngine.kt`)**: Tactile headpats, clickable *"Look what I found!"* discovery show-and-tell, `BABY → TODDLER → BUDDY` growth progression, private notification peek tilts, shy pout auto-forgiveness, >20m long-idle wave, and natural charging/low-battery/birthday rhythms.
- **In-App Cheat Sheet (`activity_settings.xml`, `SettingsActivity.kt`)**: Added **"What Can I Tell DosCom?"** command guide plus Haptics & Chirps toggles.

## [3.9.2] - 2026-12-25
### Added
- **DosCom-Vernux Intent Core (`com.devenlucaz.doscom.vernux`)**: Pure-Kotlin deterministic intent engine porting Vernux's `STOP_WORDS`, `SYNONYMS` (English + Hinglish), inverted token/bigram fuzzy matching, multi-word slot extraction, `OfflineMathEvaluator`, and top-3 *"Did you mean...?"* suggestions across Creature (`ALIVE`+), Tools (`AWAKE`+), Screen (`AWARE`), and Recipes (`Focus mode`, `Bedtime`, `Dev / AI mode`).
- **4-Tier Action Safety Shield (`ActionSafetyShield.kt`)**: `GREEN_AUTO`, `YELLOW_CONFIRM`, `RED_PROTECTED` (banking/UPI/payment apps, permission dialogs, uninstall screens), and `HARD_BLOCKED` (password/PIN fields, lock screen, payment confirmation) with live TOCTOU re-checks before executing confirmed actions.
- **100% Local Self-Learning (`PersonalPhraseMemory.kt`, `UserStyleMemory.kt`, `VernuxStore.kt`)**: Atomic local JSON stores for confirmed slang/shortcuts and `CRISP`/`BALANCED`/`PLAYFUL` tone adaptation + safe emoji mirroring linked two-ways with Spark Core.
- **Android Tool Wiring (`VernuxActionExecutor.kt`)**: Flashlight (`CameraManager`), battery check, timers/alarms (`AlarmClock` + `SET_ALARM`), launcher app opening (`<queries>`), OCR/OTP clipboard copy, and Accessibility `Back`/`Home`/`Scroll` (`canPerformGestures="true"`).
- **CI Unit Test Suite (`app/src/test`)**: Added `IntentMatcherTest`, `ActionSafetyShieldTest`, `PersonalMemoryAndStyleTest`, `OfflineMathEvaluatorTest`, and `DosComBrainTest` + wired `./gradlew testDebugUnitTest` into GitHub Actions.

## [3.9.1] - 2026-12-19
### Fixed & Improved
- **Side-Back Sleep Pose & Closed Eyelids (`body_r09.webp`, `eyes_r09.webp`, `companion.html`)**: Replaced prone open-eyed `Lie_Idle` sleep pose with a cozy one-sided-back reclining breathing loop and calm closed sleeping eyelids (`︶ ︶`); tuned 3D `AWARE` camera framing when lying down.
- **No More "Sleeping While Standing" (`IdleAnimationEngine.kt`, `WanderEngine.kt`, `CompanionOverlayService.kt`, `PhoneEventReceiver.kt`, `TimeReactionEngine.kt`)**: Locked idle wander, unlock/screen-on resets, app-switch reactions, and keyboard/airplane checks while sleeping so `Zzz` never triggers upright; DosCom now climbs down to the bottom floor before lying down if sleepy on a high side bezel.
- **2-Phase Wall-Ladder Climb → Bottom Walk (`LadderOverlayView.kt`, `WanderEngine.kt`, `ClimbEngine.kt`, `CompanionOverlayService.kt`)**: Added a holographic vertical wall ladder along the screen bezel and dedicated `Climb_Ladder` sprite rows (`r14`, `r15`). When descending from an elevated bezel (wander, charging, bedtime), DosCom climbs straight down the wall ladder first, hops off, and walks horizontally along the bottom.
- **Airborne Kick, Tool & Sneak Sprites (`r10..r19`, `CompanionRenderer.kt`)**: Replaced the stiff T-pose `Jump_Idle` with a playful dangling kick (`r10`), upgraded `Working_A` to full-body `Hammering` (`r12`), and added dedicated sprite rows for Sword chop (`r16`), Fishing reel (`r17`), and Silent Mode `Sneaking` (`r18`/`r19`).

## [3.9.0] - 2026-12-18
### Added
- **Spark Core Brain Expansion (`DosCombrain.kt`, `BrainInput.kt`, `brain.json` v5)**: Expanded SNN topology to 24 real telemetry inputs → specialized Subconscious (32), Left Logic (56), Right Creative (56) cores → Conscious Core (80) → 22 outputs (Chill, Work, Magic, 6 specific ToyBox props, and Home Corner nap). Replaced hardcoded `0.5f` activity/session placeholders and wired all 4 `PersonalityGrowth` traits including `TALKATIVE`.
- **Per-App Habit & Quiet Mode Memory (`AppPreferenceMemory.kt`)**: Persistent per-app-category learning that remembers shoo/dismiss gestures and favorite toys, automatically entering a subtle low-distraction Quiet Mode in shooed apps.
- **Unbundled Play Services Smart Reply & Context Speech (`LocalSpeechEngine.kt`, `LocalVisionEngine.kt`)**: Integrated `play-services-mlkit-smart-reply` (~200 KB in APK), full screen-context / OCR summarization, brain stats & quiet commands, plus optional local/custom endpoint linking (`llamdrop` `localhost:8080` preset) with `network_security_config.xml`.
- **Screen-Time & Battery Caretaker (`CaretakerEngine.kt`)**: Gentle cooldown-protected late-night, marathon session, and low-battery tips that reinforce the brain from user reactions.

### Fixed & Completed
- **Cutout ToyBox Prop Sprites (`toy_props_sheet.webp`)**: Removed the dark circular badge backgrounds from all 18 sprite props so toys and headgear render as clean cutout objects on DosCom.
- **Living Docs Features**: Activated persistent `HomeCornerSystem` favorite resting spot learning, updated `PropType.BOOK` to transition smoothly into sleep, updated `PropType.TREASURE_MAP` to walk across screen waypoints before digging, and wired `Step` cadence bounce into `TimeReactionEngine`.
- **Settings UI (`SettingsActivity.kt`)**: Added the `SPARK CORE & MIND` status section with switches for Unbundled Smart Reply, Gentle Caretaker, and optional Local AI / `llamdrop` link.

## [3.6.0] - 2026-06-15
### Changed
- **Complete DataStore Migration**: Finalized the `SharedPreferences` to `DataStore` migration across the entire app. The core systems (`BirthdaySystem`, `HomeCornerSystem`, `EmotionalMemory`, `ModeManager`, `TouchModeManager`, `DosComAccessibilityService`, and `DosComApplication`) are now fully utilizing the new `SettingsRepository` and `DataStore` flows. Legacy `SharedPreferences` files and synchronous preferences calls have been fully eradicated.
- **Removed Gemini Backend UI**: Fully removed all legacy configuration and UI elements pertaining to the Google Gemini Vision API (`ConfigManager.kt` has been completely deleted), and cleaned up lingering `SharedPreferences` imports from all activities and services. The app's UX now accurately reflects its fully-offline capabilities, emphasizing the local AI brain and `LocalVisionEngine` integration.

## [3.5.0] - 2026-06-15
### Changed
- **DataStore Migration**: Partially migrated `SharedPreferences` to the new Jetpack `DataStore` `SettingsRepository`. 
- Successfully migrated `SettingsActivity.kt`, `CompanionOverlayService.kt`, and `OnboardingActivity.kt` to use injected coroutine flows instead of synchronous pref listeners.
- **Onboarding Redirection**: Reintroduced the onboarding check in `MainActivity.kt` utilizing the newly injected `SettingsRepository` DataStore flow. Users will be seamlessly redirected to the `OnboardingActivity` on first launch before the overlay service is started, guaranteeing `SYSTEM_ALERT_WINDOW` permissions are requested.
- **Pending Migration**: The following files are still pending migration to DataStore and require a separate strategy: `BirthdaySystem.kt`, `HomeCornerSystem.kt`, `EmotionalMemory.kt`, `ModeManager.kt`, `TouchModeManager.kt`, `DosComAccessibilityService.kt`, and `DosComApplication.kt`.

### Fixed
- **Hilt Injection**: Fixed a KAPT error (`@error.NonExistentClass`) in `CompanionOverlayService.kt` caused by a missing `javax.inject.Inject` import.
- **Coroutine Context**: Resolved a `this` reference ambiguity inside `CompanionOverlayService`'s `updateForegroundNotification` coroutine block to prevent crashes when resolving the Service intent.
- **Unresolved References**: Cleaned up residual usages of `prefs` and `prefsListener` in `CompanionOverlayService.kt` that were left behind during the DataStore migration, fixing 8+ compile-time errors.
- **Flow Extension**: Added missing `import kotlinx.coroutines.flow.first` to `CompanionOverlayService.kt` to resolve Kotlin compilation errors involving `settingsRepo.someProperty.first()`.

## [3.4.1] - 2026-06-15
### Fixed
- **Dependency Injection**: Completed the pending Phase 1 DI integration by annotating all core components (`MainActivity`, `SettingsActivity`, `OnboardingActivity`, and `CompanionOverlayService`) with `@AndroidEntryPoint`, successfully wiring the Dagger Hilt framework to the Android lifecycle.

## [3.4.0] - 2026-06-15
### Changed
- **Final Polish & Launch (Phase 4)**: Removed all obsolete cloud-dependency logic from the application.
- **Deep Link Cleanup**: Removed the hardcoded onboarding redirection in `MainActivity.kt` and deleted `GeminiIntentBridge.kt`, fully purging the old Gemini deep linking logic.
- **Service Stability**: Hardened `CompanionOverlayService.kt` by wrapping `startForeground` in a protective `try-catch` block to prevent `ForegroundServiceStartNotAllowedException` crashes on Android 12+ devices.

## [3.3.0] - 2026-06-15
### Changed
- **The Hybrid Brain Optimization (Phase 3)**: Optimized the Spiking Neural Network (SNN) and fully integrated it with local sensory data.
- **Asynchronous Thinking**: The SNN's core operations (`think()`, `learn()`, `save()`) have all been moved off the main thread to dedicated background coroutines (`Dispatchers.Default`). DosCom can now perform massive brain calculations without dropping a single UI animation frame.
- **Sensory Wiring**: Reconfigured `BrainInput.kt` to expand the neural inputs to 17. The new 17th input specifically maps to the local visual output (`LocalVisionEngine`), allowing DosCom's SNN to directly "feel" and react to what it sees on the screen.
### Fixed
- **RoutineEngine Coroutine Compilation**: Fixed unresolved `launch` and `withContext` references by explicitly importing `kotlinx.coroutines.*` and defining a `CoroutineScope` property in `RoutineEngine`.

## [3.2.0] - 2026-06-15
### Changed
- **Local AI Perception (Phase 2)**: Removed the cloud-based `GeminiVisionClient`. DosCom now operates completely offline!
- **Local Vision**: Implemented `LocalVisionEngine` using Google ML Kit Text Recognition. DosCom can now read the screen and find text without needing an API key or internet connection.
- **Local Speech**: Implemented `LocalSpeechEngine` with toddler-like offline conversational responses, replacing the slow and expensive cloud LLM calls.
### Fixed
- **ML Kit Compilation Error**: Added `kotlinx-coroutines-play-services` dependency to fix missing `Task.await()` extension function required by the local vision engine.

## [3.1.0] - 2026-06-15
### Added
- **Modern App Architecture (Phase 1 Start)**: Added Dagger Hilt for Dependency Injection and Jetpack DataStore for reactive state management.
- **Settings Repository**: Created a centralized `SettingsRepository` to manage all user preferences using Kotlin `Flow` and `DataStore`, replacing the old synchronous `SharedPreferences`.

## [3.0.5] - 2026-06-15
### Fixed
- **MediaProjection Crash on Android 14**: Added `android:foregroundServiceType="mediaProjection"` to `CompanionOverlayService` and correctly passed the service type parameter to `startForeground()` to prevent a `SecurityException` when attempting to take a screenshot on Android 14+.
- **Screen Capture Coroutine Hang**: Wrapped the screen capture `suspendCancellableCoroutine` in `ScreenshotHelper.kt` with a 5-second `withTimeoutOrNull` to prevent memory leaks and infinite suspension if the `ImageReader` fails to produce a frame.
- **Service Launch Crash**: Replaced an unsafe `startService` call in `MainActivity.kt` with the centralized `ServiceManager.stopOverlayService()` to prevent `IllegalStateException` on Android 8+ when the app is backgrounded.
- **Silent Vision API Failures**: Updated `GeminiVisionClient.kt` to explicitly log an error when the API key is missing before returning null, making it easier to debug when the AI vision is unresponsive.

## [3.0.4] - 2026-06-14
### Changed
- **Mascot Scale Adjusted**: Recalculated the `mascot_scale` curve to make the robot significantly smaller overall. Position 7 (the default) now corresponds visually to the old position 1. 
- **Sleep Timer Fixed**: Re-wired the settings sleep timer to properly communicate with the 3D model and `RoutineEngine`. When the sleep timer triggers, his brain now pauses activity, and he physically plays the `Lie_Down` animation until he is tapped or dragged.
- **Sleep Architecture Fix**: Changed `isSleeping` property visibility in `IdleAnimationEngine` to public so that `RoutineEngine` and `CompanionOverlayService` can access it without compilation errors.
- **Obsolete Engines Removed**: Cleaned up the repository by permanently deleting `PoseEngine.kt` and `MovementEngine.kt`, and stripped out obsolete 2D sprite `MimeType` logic (skateboards, balloons, etc.) from `MimeEngine.kt` to optimize the codebase for the new 3D architecture.

### Removed
- **Bug Catching Obsolete UI**: Removed the "Bug Catching" spinner from the Settings menu as this feature was tied to the deprecated 2D sprite engine and had no effect on the 3D model.

## [3.0.3] - 2026-06-14
### Added
- **Contextual Mode Architecture**: Separated application reactions into three distinct awareness levels (`ALIVE`, `AWAKE`, `AWARE`) managed by `ModeManager`.
  - **ALIVE**: DosCom ignores foreground apps and the keyboard, acting entirely autonomously via his SNN brain.
  - **AWAKE**: DosCom actively reacts to your screen. He dances to music apps, strikes poses for the camera app, studies a treasure map for navigation apps, crunches an abacus for calculator apps, casts magic for games, and sits on top of your keyboard when you type.
  - **AWARE**: Full AI integration. DosCom does everything from AWAKE mode but also pops conversational speech bubbles ("Say cheese!", "Are we winning?", "Ooh, what are we listening to?").
- **Dynamic Keyboard Sitting**: When the keyboard opens (in AWAKE or AWARE mode), DosCom automatically transitions into `Sit_Floor_Idle` and offsets his Y-position to sit perfectly on the top edge of the keyboard.
- **Photobomb Speech**: When a screenshot is taken in AWARE mode, DosCom photobombs the screen and says "Caught in 4K! 📸".

## [3.0.2] - 2026-06-14
### Added
- **Physical Drag Interactions**: Replaced the old 2D sprite drag logic with fully animated 3D responses. When picked up and dragged, DosCom will dangle in the air (`Jump_Idle`). When released, he will land naturally (`Jump_Land`) before returning to his idle routine.
- **Single Tap "Poke" Mechanic**: Tapping DosCom now triggers contextual 3D responses:
  - If he is sleeping or sitting, he will get startled and wake up (`Dodge_Backward`).
  - If he is idling, he will politely acknowledge the tap (`Waving`).
  - If he is busy with an activity, he will get interrupted and stop what he's doing.
- **Emoji Reactions (ReactionBox)**: Interacting with the glassmorphism emoji menu now triggers physical 3D animations alongside the emotional memory updates:
  - Positive emojis trigger a happy celebration (`Cheering`).
  - Negative emojis trigger a sad/fearful reaction (`Hit_A`).

### Fixed
- **Routine Interruption Wiring**: The `RoutineEngine.onUserInterrupted` punisher logic (built in v3.0.0) is now properly wired into the touch listeners. Tapping or dragging DosCom while he is performing a scheduled activity will immediately abort the activity, return him to idle, and send a negative reward penalty to his neural network so he learns not to do it again.

## [3.0.1] - 2026-06-14
### Fixed
- **Animation Looping**: Added JS logic in `companion.html` to distinguish between looping and one-shot animations. `model-viewer` no longer indefinitely loops one-shot animations (like standing up, lying down, waving). It plays them once and freezes on the final frame.
- **Activity Timings**: Re-tuned the duration of every activity in `RoutineEngine` to be more natural. Sitting/sleeping now last for 1-5 minutes instead of 5-15 seconds.
- **Idle Breathing Room**: Added a 30-120 second gap of pure `Idle_A` time between activities so the character has time to rest and doesn't frantically switch states back-to-back.
- **Wander Delay**: Increased the minimum delay before scheduling a new walk to 30-90 seconds to match the calmer pacing.

## [3.0.0] - 2026-06-14
### Added
- **Multi-Hemisphere Spiking Neural Network**: Replaced the single-core 8→48 brain with a biologically-inspired 4-core architecture:
  - **Subconscious Core** (16→24 neurons): Fast reflexive processing.
  - **Left Hemisphere** (16→48 neurons): Logical, routine-oriented decisions.
  - **Right Hemisphere** (16→48 neurons): Creative, spontaneous decisions.
  - **Conscious Core** (120→64 neurons): Integrates all hemispheres into a final decision.
- **RoutineEngine**: New activity scheduler that replaces the old random sub-animation system. After each walk, the brain picks from 15 distinct 3D animations across 3 clusters (Chill, Work, Magic).
- **Expanded Sensory Inputs**: Brain now processes 16 inputs including charging state, night/morning detection, screen orientation, attention starvation timer, and drag velocity.
- **Chained Animation Sequences**: Sit and Lie activities now play full sequences (e.g., `Sit_Floor_Down` → `Sit_Floor_Idle` → `Sit_Floor_StandUp`).

### Fixed
- **Brain persistence**: All 4 neural cores (sub, left, right, conscious) plus the decision layer are now fully saved and loaded across app restarts. Previously only the decision layer was persisted, causing all internal wiring to reset.
- **Hybrid confidence gating**: The brain's confidence score now actually influences category selection. Fresh installs get pure randomness; trained brains get brain-driven choices.
- **Blind reward loop**: Removed the unconditional `reward = 1.0` on every activity. Positive reward is now delayed (8s) and cancelled if the user interrupts, which also sends negative reward. This enables the brain to genuinely learn user preferences.
- **ToyBoxSystem decoupled**: Removed fragile dependency on old brain output indices that could crash or produce wrong results with the new 3-output decision array.
- **Dead input neurons**: Replaced hardcoded `0.5f` TODO stubs for attention starvation (input 12) and drag velocity (input 15) with live data sources.
- **Idle fallback safety net**: Re-enabled a 60-second safety timer in `IdleAnimationEngine` to prevent the character from getting permanently stuck if the RoutineEngine callback chain breaks.

## [2.7.3] - 2026-06-14
### Fixed
- Fixed an issue where the character wouldn't physically turn left or right while walking due to an overlooked state transfer mapping.

## [2.7.2] - 2026-06-14
### Fixed
- Fixed an issue where the `WanderEngine` would calculate the floor coordinate incorrectly, sending the character entirely off the bottom of the screen.
- Fixed a 3D rendering bug where the character would show its back while moving (inside-out normals) by replacing CSS `scaleX(-1)` mirroring with proper 3D `orientation` Y-axis (yaw) rotation (`bodyRotationY`).

## [2.7.1] - 2026-06-14
### Fixed
- Fixed compilation error in `WanderEngine.kt` caused by using `java.util.Random` APIs instead of `kotlin.random.Random`.

## [2.7.0] - 2026-06-14
### Added
- **Autonomous Locomotion (WanderEngine)**: The character is no longer glued to one spot! It now features true Shimeji-style physical movement.
- Built a custom `WanderEngine` that hooks directly into the 60FPS `Choreographer` to autonomously translate the transparent overlay's `X` and `Y` coordinates across the screen.
- The character now randomly picks destinations along the floor and visually walks or runs (`Walking_A` / `Running_A` animations) to get there, seamlessly returning to `Idle_A` when it arrives.

## [2.6.0] - 2026-06-14
### Added
- **Hybrid Confidence System**: The `IdleAnimationEngine` now measures the confidence of the LIF Spiking Neural Network (`DosCombrain`). It blends pure randomness when the brain is unconfident with pure learned behavior as the brain grows confident.
- **Personality Hook**: Fed `PersonalityGrowth` traits (Explorer, Playful, Curious) directly into the `DosCombrain` neural network inputs, causing the mascot's behavioral outputs to drastically shift based on its evolved personality.
- Unlocked native save/load support for `DosCombrain` weights (`brain.json`), ensuring that the character's neural pathways permanently adapt and wire uniquely for every single user based on their specific interaction habits.

## [2.5.1] - 2026-06-14
### Added
- Fully integrated all 139 animations from the KayKit character animation pack by dynamically loading 8 different `.glb` files via a JSON mapping file (`animation_map.json`).
- Mapped specific interactive movements to corresponding KayKit animations (e.g. `PickUp` for climbing, `Throw` for crawling, `Interact` for dragging).

### Fixed
- Fixed an issue where the background `IdleAnimationEngine` lerp math was constantly overwriting the `AnimationState`'s `animationName` back to `"Idle_A"`, preventing other animations from playing.

## [2.5.0] - 2026-06-13
### Added
- Transitioned the mascot from 2D canvas drawing to a 3D model (`Alien.glb`) using `io.github.sceneview:sceneview:1.2.1`.
- Added dynamic coloring to match the 3D model's `Body` and `Eye` materials to the original 2D character hex colors (`#0A0E1A` and `#00FFFF`).

### Changed
- Replaced the static `Alien.glb` with a fully animated `Rig_Medium_General.glb` from the KayKit pack, and set up the default `Idle_A` animation.
- **Architectural Overhaul**: Replaced the native `SceneView` (Filament) implementation with a completely hardware-agnostic `WebView` + `<model-viewer>` pipeline to fix fatal `libgltfio-jni.so` crashes on older/budget Android devices.
- Bumped `compileSdk` and `targetSdk` to `34`.
- Refactored `CompanionRenderer.kt` into a custom `FrameLayout` that hosts the transparent `WebView` and proxies all 2D `MimeEngine` math (`scaleX`, `scaleY`, `rotateZ`) to the 3D WebGL context via CSS Compositor at 60 FPS, perfectly mimicking skeletal animations on the unrigged static `.glb` file.

### Fixed
- **Touch Interactions**: Fixed the `WebView` silently swallowing touch inputs by overriding `onInterceptTouchEvent`, restoring the full drag, double-tap, and triple-tap interaction logic in `CompanionOverlayService`.
- **CORS/WebGL Security Block**: Engineered a custom Virtual HTTPS Server (`shouldInterceptRequest`) inside the WebView to perfectly bypass Chromium's strict `file:///` restrictions, allowing local ES Modules and `.glb` files to load natively without security blocks.
- **Lighting and Camera**: Forced `camera-orbit` 180 degrees to correct the backwards-facing export of the 3D model, and applied `environment-image="neutral"` for proper lighting.
- **2D Overlay Restoration**: Restored `ZzzParticle` sleep effects by overriding `dispatchDraw`, painting a transparent 2D Canvas directly over the 3D WebView model.
## [2.4.5] - 2026-06-09
### Added
- Added an Android 13+ (Tiramisu) `POST_NOTIFICATIONS` permission request step to the onboarding flow specifically to ensure Ghost Mode can maintain its background whisper notification.
- Hooked up `ClimbEngine` so the full climb animation triggers smoothly when dragging the companion to the top edge of the screen (`GRIP_TOP`).
### Fixed
- Bumped internal `versionCode` to 4 to ensure OTA and third-party updaters (like Obtainium) successfully overwrite previous installations.

## [2.4.4] - 2026-06-09
### Added
- Implemented full climb animation sequence in `ClimbEngine.startClimb()` utilizing state transitions through `PREP`, `CLIMBING`, `MID_REST`, `PULLING_OVER`, `SLIDING_DOWN`, and `LANDING`.

## [2.4.3] - 2026-06-09
### Fixed
- Added robust error handling in `IdleAnimationEngine.playRandomSubAnimation()` using try/catch blocks with `playStretch()` fallbacks to prevent animation slots from being silently consumed during failures.
- Added strict `coerceIn(0, 5)` bounds checking to animation index calculations to prevent SNN inference errors.

## [2.4.2] - 2026-06-09
### Fixed
- Reduced shake detection threshold in `TimeReactionEngine` from 15f to 8f to accommodate aggressive motion smoothing on devices like ColorOS.

## [2.4.1] - 2026-06-09
### Fixed
- Updated `CompanionRenderer` to render blush (`state.blushVisible`), antenna glow (`state.antennaGlow`), and wide eyes (`state.eyesWide`) based on `AnimationState` properties.

## [2.4.0] - 2026-06-09
### Fixed
- Fixed the `find` / `where is` command in AWARE mode by correcting the routing logic in `CompanionOverlayService.handleQuery()`, ensuring the accessibility element search actually executes.
- Fixed the "Disable Ghost Mode" button not appearing in the foreground notification by correctly building the action with `NotificationCompat.Action.Builder` instead of the legacy deprecated builder method.
- Rewrote `MainActivity` to act as a proper minimal control panel instead of silently exiting, allowing users to always check status, open Settings, or stop DosCom regardless of the current ghost mode state.

## [2.3.0] - 2026-06-09
### Fixed
- Fixed Full Ghost mode becoming inescapable by adding a "Disable Ghost Mode" action button directly to the foreground notification that appears immediately when the mode is active and correctly resets touch state to interactive.

## [2.2.0] - 2026-06-09
### Fixed
- Replaced subtle shake reaction with a full judgmental hang pose animation (`TimeReactionEngine`, `CompanionOverlayService`).
- Reduced idle sub-animation schedule delay to 8-15 seconds for better visibility (`IdleAnimationEngine`).

## [2.1.0] - 2026-06-09
### Fixed
- Fixed mascot size slider distorting character body shape when resized by applying scale uniformly to both axes in `CompanionRenderer.kt`.
- Fixed reaction button animations; positive reactions now visibly jump and show blush for 1500ms, negative reactions dim the antenna and show a sad mouth for 1500ms.

## [2.0.0] - 2026-06-08
### Added (V2 Phase 16 Complete — Final Polish)
- Made `CompanionOverlayService` return `START_STICKY` for better process persistence.
- Added quick action buttons to the foreground notification (Settings, Ghost Mode, Stop).
- Unified animation speed globally, pushing the user's `anim_speed` preference down into `IdleAnimationEngine`, `MimeEngine`, and `ClimbEngine`.
- Added ColorOS specific accessibility hints to `OnboardingActivity`.
- Added automatic Crash Recovery. DosCom will gracefully apologize with an "oops 😅" and shrug animation if the app crashed previously.
- Implemented and enabled ProGuard rules protecting the behavior engines.
- Finalized version string to `2.0.0`.

## [2.0.0-alpha.16] - 2026-06-08
### Added (V2 Phase 15 Complete — Onboarding V2)
- Overhauled `OnboardingActivity` to use a step-by-step sequential layout designed with programmatic UI and glassmorphism styling.
- Included mode selection built into onboarding. Permissions now adapt depending on the selected mode (Awake mode needs API Key, Aware mode needs Accessibility).
- Replaced the control panel in `MainActivity` with direct passthrough to the `CompanionOverlayService`, relying entirely on `SettingsActivity` as the new control interface.
- Configured dynamic mode polling to ensure permissions like OVERLAY and ACCESSIBILITY are validated before proceeding.

## [2.0.0-alpha.15] - 2026-06-08
### Added (V2 Phase 14 Complete — Touch Modes and Resize)
- Created `TouchModeManager` to wrap `SharedPreferences` for interaction modes (Interactive, Semi-Ghost, Full-Ghost).
- Refactored `CompanionOverlayService` touch listener to properly handle custom double-tap (mode switch) and triple-tap (open settings) logic without relying on third-party gesture detectors.
- Implemented Pinch-to-Resize on the robot overlay to dynamically adjust the scale, calculating the distance between two pointers, mapping it to the configured `mascot_scale` limits.
- Set up `FLAG_NOT_TOUCHABLE` handling for ghost modes, and added a separate `semiGhostView` overlay target layer to wake the character upon sustained holding.

## [2.0.0-alpha.14] - 2026-06-08
### Added (V2 Phase 13 Complete — Aware Mode Extra Sense)
- Updated `ScreenReader` to build full accessibility screen context dumps.
- Modified `GeminiVisionClient` to inject the real-time screen context into the system prompt and process base64-encoded screenshots for visual awareness.
- Updated `CompanionOverlayService` to handle "can you see" queries, extracting screenshots and sending them to the Vision API.
- Implemented `RepeatDetector` to passively monitor accessibility events.
- Wired `DosComAccessibilityService` to trigger a curious reaction ("psst... you good? 👀") on repetitive UI interactions, opening chat upon user tap.
- Updated `walkTo` logic to display a confused shake animation when requested elements cannot be found on the screen.

## [2.0.0-alpha.13] - 2026-06-08
### Added (V2 Phase 12 Complete — Awake Mode Gemini Voice)
- Created `ConversationHistory` to maintain a rolling window of the last 10 conversational exchanges for context.
- Updated `GeminiVisionClient` with a new `speak()` function to inject personality, user mood, app context, and chat history into the LLM system instructions.
- Patched `CompanionOverlayService` to intelligently intercept user queries during AWAKE mode, forwarding them to Gemini and rendering the returned conversational text inside the speech bubble.
- Rewarded the DosCombrain system positively each time the user interacts via chat in AWAKE mode.


## [2.0.0-alpha.12] - 2026-06-07
### Added (V2 Phase 11 Complete — Glassmorphism UI)
- Rewrote `ChatInputOverlay` with a custom translucent glass bar, custom SVG icon buttons, and sliding animations.
- Upgraded `SpeechBubble` with a frosted glass aesthetic and directional tail based on on-screen position.
- Updated `ConfirmRing` visual aesthetic with glass strokes and semi-transparent fill.
- Polished `SettingsActivity` with glass effect cards and live `CompanionRenderer` previews for each mode.

## [2.0.0-alpha.11] - 2026-06-07
### Added (V2 Phase 10 Complete — Birthday System)
- Created `BirthdaySystem` to store and retrieve the user's birthdate and DosCom's install date using persistent storage.
- Integrated an unlock listener in `TimeReactionEngine` to trigger contextual animations upon device wake.
- Built day-phase transitions for user birthdays (Midnight confetti, Morning Gift Box, Afternoon Tiny Cake, Evening Party Hat).
- Added DosCom's birthday animations where DosCom eats its own cake and gets excited/blushes when tapped.
- Rewarded the `DosCombrain` network with positive reinforcement on DosCom birthday interactions.

## [2.0.0-alpha.10] - 2026-06-07
### Added (V2 Phase 9 Complete — Emotional Memory & Reactions)
- Created `EmotionalMemory` system to persist sentiment scores based on user reactions over time.
- Implemented `MoodEngine` to adjust animation speeds and character state based on user's current mood.
- Built `ReactionBox` UI component displaying interactive glassmorphism reaction buttons on long-press.
- Wired ReactionBox to reward/penalize `DosCombrain` network and update emotional memory accordingly.
- Updated `BrainInput` to leverage actual persistent sentiment values from `EmotionalMemory`.

## [2.0.0-alpha.9] - 2026-06-07
### Added (V2 Phase 8 Complete — DosCom Brain SNN)
- Implemented `LIFCore` and `DosCombrain` featuring a Spiking Neural Network (Leaky Integrate-and-Fire) to generate unique behaviors and decision logic per install.
- Created `BrainInput` to map environmental data (battery, time, activity) into normalized tensor input for the network.
- Wired the Brain into `ToyBoxSystem` for toy selection, and `IdleAnimationEngine` for idle animation sequence preferences.
- Created `PersonalityGrowth` engine tracking user interactions and mapping emergent personality types.
- Updated `CompanionOverlayService` to instantiate and persist network weight updates silently via `BrainManager`.

## [2.0.0-alpha.8] - 2026-06-07
### Added (V2 Phase 7 Complete)
- Created `PhoneEventReceiver` to react to hardware broadcasts (power connected, low battery, headset plugged, screen state).
- Created `AppContextWatcher` to monitor foreground app usage and categorize apps (Music, Camera, Maps, etc.), updating DosCom's held props and activity to match.
- Created `TimeReactionEngine` integrating context-aware time responses, accelerometer physical shake/vehicle detection, keyboard peeking (via view heights), and screenshot photobombs.
- Wired all event listeners into `CompanionOverlayService` lifecycle for seamless reactive background awareness.


## [2.0.0-alpha.7] - 2026-06-07
### Added (V2 Phase 6 Complete)
- Created `ToyBoxSystem` allowing the robot to spontaneously select and interact with virtual props (Fishing Rod, Treasure Map, Book, Magnifying Glass, etc.) when bored.
- Created `DiscoverySystem` bridging `ToyBoxSystem` exploration to distinct collectible finds (e.g., Pirate Coin, Tiny Bug, Ancient Fossil).
- Created `HomeCornerSystem` to passively track position and eventually anchor the character to their favorite screen coordinate.
- Wired `ToyBoxSystem` directly into the `IdleAnimationEngine` with a 30% random-trigger chance per idle-action cycle.


## [2.0.0-alpha.6] - 2026-06-07
### Added (V2 Phase 5 Complete)
- Created `IdleAnimationEngine` to seamlessly blend animation states using continuous lerp evaluation inside a 60fps Choreographer loop.
- Introduced `ZzzParticle` sleep state, triggering automatically after a configurable idle delay with cute curl-up and Zzz visual rendering.
- Added various sub-animations (Stretch, Hiccup, Sneeze, Yawn, Coin flip, Phone check) dynamically scheduled during inactive periods.
- Replaced the deprecated `CompanionAnimator` and `CharacterState` (V1 concepts) entirely with the new declarative `AnimationState` architecture and `IdleAnimationEngine` driver.


## [2.0.0-alpha.5] - 2026-06-07
### Added (V2 Phase 4 Complete)
- Created `MovementEngine` to dynamically generate sequential AnimationState frames for 4-step climbing and crawling cycles.
- Wired dragging listeners in `CompanionOverlayService` to interpret real-time drag distance and edge proximity.
- Enabled physical synchronization between user drag speed and limb actuation (the robot now actively mimes climbing up/down side edges and crawling along top/bottom edges as it is dragged).


## [2.0.0-alpha.4] - 2026-06-07
### Added (V2 Phase 3 Complete)
- Created `PoseEngine` to calculate screen bounds and dynamically assign position-aware poses (`HANG_LEFT`, `HANG_RIGHT`, `GRIP_TOP`, `SIT_BOTTOM`, `FLOATING`).
- Implemented dragging release logic in `CompanionOverlayService` to trigger `PoseEngine`.
- Added smooth AnimationState lerping using ValueAnimator to transition from the dragging pose to the resting edge pose over 400ms.
- Handled `FLOATING` state logic by triggering a panicked spin (`bodyRotation = 360`) before walking to the nearest safe edge.


## [2.0.0-alpha.3] - 2026-06-07
### Added (V2 Phase 2b Complete)
- Created `AnimationState` data class to encapsulate all independent transformations (limbs, body position/rotation, scale) and expressions in a single reactive state object.
- Created `AnimationQueue` to manage prioritization (CRITICAL, HIGH, MEDIUM, LOW, AMBIENT) and queuing/interruption of animation sequences.
- Wired `AnimationState` directly into `CompanionRenderer`'s `onDraw` method, implementing isolated pivot points (`canvas.rotate`) for independent limb articulation.
- Registered a `Choreographer.FrameCallback` on window attach to continuously invalidate the view, creating a high-performance 60fps+ rendering loop devoid of `Thread.sleep` or traditional Handlers.


## [2.0.0-alpha.2] - 2026-06-07
### Added (V2 Phase 2a Complete)
- Created `PropType` enum to support various interactive toys and hats (Party Hat, Boombox, Detective Hat, etc.).
- Completely rewrote `CompanionRenderer` to draw the V2 Chibi robot dynamically using raw Android Canvas paths and shapes (no image assets).
- Implemented the full V2 expression system with support for pupil tracking, eye states (closed, half-closed, wide), mouth expressions (neutral, happy, worried, open), blushing, and tongue out.
- Preserved V1 animation stubs (`setState`, `nextFrame`) to prevent compilation issues until the animation engine is fully replaced in Phase 5.

## [2.0.0-alpha.1] - 2026-06-07
### Added (V2 Phase 1 Complete)
- Created the Mode System infrastructure (`CompanionMode` enum: ALIVE, AWAKE, AWARE).
- Implemented `ModeManager` to handle mode transitions and state persistence using `SharedPreferences`.
- Created the Settings shell (`SettingsActivity`) with a Glassmorphism-inspired dark layout featuring distinct sections for Mode, Appearance, Behavior, Personality, API, and About.
- Wired basic interactivity for mode selection cards and preference controls in the Settings screen.
- Updated `AndroidManifest.xml` to include `SettingsActivity`.
## [1.0.0] - 2026-06-06
### Added (Phase 1 Complete)
- Created the foundational empty Android project skeleton.
- Set up Gradle build files (Kotlin DSL) with minSdk 26 and targetSdk 33.
- Added basic `MainActivity.kt` and `activity_main.xml`.
- Configured GitHub Actions CI workflow to build an APK on pushes to the `main` branch.
- Declared all required permissions in `AndroidManifest.xml` (SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE, etc.).
- Defined initial foreground and accessibility service declarations (`CompanionOverlayService`, `DosComAccessibilityService`).
- Created `accessibility_service_config.xml` for screen reading capabilities.
- Fixed AndroidX compatibility by enabling `android.useAndroidX` and `android.enableJetifier` in `gradle.properties`.

### Added (Phase 2.1 Complete)
- Created `CompanionOverlayService` as a Foreground Service shell with persistent low-priority notification.
- Added `ServiceManager` utility with functions to start and stop the overlay service safely across Android versions.

### Added (Phase 2.2 Complete)
- Added `WindowManager` overlay to `CompanionOverlayService`.
- Created an 80x80dp colored placeholder view floating at initial coordinates (x=50, y=300).
- Configured layout parameters with `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE`, and `FLAG_NOT_TOUCHABLE`.
- Wired the overlay view to be added upon service creation and removed upon destruction.

### Added (Phase 2.3 & 2.4 Complete)
- Implemented `ScreenMetrics` utility class to easily access screen bounds and system bar dimensions.
- Added drag-and-drop mechanics to the overlay view via an `OnTouchListener`.
- Enabled screen edge clamping during drags.
- Implemented edge snapping animation on touch release using `ValueAnimator`.

### Fixed (Overlay Launch Bug)
- Fixed `MainActivity.kt` so that it correctly checks for `Settings.canDrawOverlays` permission on app launch.
- If granted, it automatically calls `ServiceManager.startOverlayService()`.
- If not granted, it correctly redirects the user to the `ACTION_MANAGE_OVERLAY_PERMISSION` settings screen.

### Added (Phase 3.1 Complete)
- Created `CharacterState` enum for handling robot states (IDLE, WALK, POINT, REACT, etc.).
- Created `CompanionRenderer` custom View to draw the character using Canvas API.
- Replaced the purple placeholder view in `CompanionOverlayService` with the new `CompanionRenderer`.
- Added logic for tracking state frames to prepare for future sprite animation.

### Added (Phase 3.2 & 3.3 Complete)
- Added an animation loop using `Handler` and `Runnable` in `CompanionRenderer` running at 150ms intervals.
- Implemented `IDLE_BOB` logic with a sine-wave Y-offset to make the robot float dynamically.
- Implemented `IDLE_BLINK` logic that draws closed eyes on specific frames.
- Implemented a random idle behavior scheduler in `CompanionOverlayService` that transitions between idle states every 3-8 seconds.
- Added pupil-shifting logic for `IDLE_LOOK_LEFT` and `IDLE_LOOK_RIGHT` states.

### Added (Phase 4.1 Complete)
- Created `DosComAccessibilityService` extending Android's `AccessibilityService`.
- Added a companion object with a static `instance` and `isConnected()` method for global state checking.
- Verified service is correctly registered in `AndroidManifest.xml` with proper intent filters and permissions.

### Added (Phase 4.2 & 4.3 Complete)
- Created `AccessibilityScanner` utility for traversing the Android accessibility node tree to find UI elements by matching text or `contentDescription`.
- Implemented node center coordinate calculation using `getBoundsInScreen` for precise interaction targets.
- Created `KeywordExtractor` utility that automatically removes common natural language filler words (e.g., "how", "do", "i", "tap") from user queries to isolate specific UI targets.

### Added (Phase 4.4 Complete)
- Created `CoordinateMapper` utility class for converting raw screen targets into clamped layout parameters for the character view.
- Implemented `fromNodeCoords()` to ensure the character centers precisely on interactive targets without drifting off-screen.
- Implemented `fromPercent()` to translate vision model percentage coordinates (e.g., Gemini Vision bounding boxes) into real pixel locations.

### Added (Phase 5.1 Complete)
- Created `CompanionAnimator` utility object for orchestrating smooth character movements across the screen.
- Implemented `walkTo()` function utilizing a `ValueAnimator` to dynamically translate the view, scaling the animation duration relative to distance (400ms - 2000ms).
- Added automatic visual directional flipping (`scaleX`) and walk state assignment (`WALK_LEFT`, `WALK_RIGHT`) based on target coordinates.
- Implemented `walkToEdge()` helper function to automate returning the companion to the nearest screen edge.

### Added (Phase 5.2 & 5.3 Complete)
- Created `ConfirmRing` custom view to draw an animated pulsing circle (scaling and fading) at specific target coordinates to visually confirm automated clicks.
- Added `showConfirmRing` method in `CompanionOverlayService` to instantiate and display the ring over the target before automatically destroying itself.
- Created `SpeechBubble` view to display AI explanation text inside a rounded-rectangle bubble with fade-in and auto-dismiss (4-second) fade-out mechanics.
- Added `showSpeechBubble` method in `CompanionOverlayService` that intelligently positions the text above or below the companion based on vertical screen position to avoid clipping.

### Added (Phase 5.4 Complete)
- Created `ScreenReader` utility class acting as the primary brain for parsing the screen.
- Implemented `findTarget()` function featuring a two-layer fallback architecture.
- **Layer 1**: Uses `KeywordExtractor` and `AccessibilityScanner` for lightning-fast, native UI tree matching, mapping raw coordinates via `CoordinateMapper`.
- **Layer 2**: Created a `GeminiVisionClient` stub to automatically fall back to Vision AI analysis (using `fromPercent` mapping) if the native scan fails.

### Added (Phase 6.1 Complete)
- Created `ScreenshotHelper` utility wrapper for Android's `MediaProjection` API.
- Implemented `requestPermission` and `onPermissionResult` to securely acquire and cache screen capture permissions.
- Implemented asynchronous `captureScreen` function utilizing `ImageReader` and `VirtualDisplay` to capture screen frames without blocking the main thread.
- Automatically crops stride padding and resizes raw bitmaps to a maximum of 800px width.
- Implemented `bitmapToBase64()` helper to optimize payloads with JPEG 70% compression and Base64 string encoding for Vision API readiness.

### Added (Phase 6.2 Complete)
- Added Long-Press gesture detection directly to the companion's floating UI touch handler (`CompanionOverlayService`).
- Implemented 500ms delay threshold with a 10px slop movement cancellation to differentiate from drag gestures.
- Upon successful long-press: triggers 50ms haptic vibration, sets character to `LISTEN` state, and immediately fires `ScreenshotHelper.captureScreen()`.
- Captures the exact screen state *before* the chat input UI expands, caching it directly into `lastScreenshot`.
- Added 300ms transition delay before exposing the `showChatInput()` mechanism, while dropping `FLAG_NOT_FOCUSABLE` & `FLAG_NOT_TOUCHABLE` from WindowManager to permit keyboard input.

### Added (Phase 6.3 Complete)
- Created `ChatInputOverlay` view that dynamically injects a rounded-card chat interface at the bottom of the screen.
- Implemented smooth 250ms slide-up and slide-down `ObjectAnimator` transitions for the UI.
- Implemented `onQuerySubmitted()` callback to securely pass the user's raw text query alongside the perfectly timed `lastScreenshot` back to the service.
- Wired up keyboard auto-focus on spawn and keyboard hide on dismiss.
- Replaced the `showChatInput()` stub in `CompanionOverlayService` to orchestrate the overlay spawn and safely restore `WindowManager` flags upon closure.

### Added (Phase 6.4 Complete)
- Orchestrated the complete core action loop inside `handleQuery()` in `CompanionOverlayService`.
- Wired up background coroutines (`serviceScope`) to query the `ScreenReader` natively without freezing the UI thread.
- Implemented the "not found" state gracefully showing a `REACT_WORRY` state and an apology bubble.
- Implemented the "found" state chain: drops a visual `ConfirmRing` precisely on the target, smoothly walks to it using `CompanionAnimator`, points to it while showing an explanation speech bubble, waits 4 seconds, and automatically walks to the nearest screen edge to get out of the way.

### Fixed
- **Accessibility "Restricted Setting" Bug**: Android 13 blocks accessibility services for side-loaded debug APKs. Fixed by generating a secure `release.keystore`, wiring it into `app/build.gradle.kts` using `signingConfigs`, and modifying the GitHub Actions CI pipeline to build and upload a signed `app-release.apk` instead of debug.
- **Drag & Long-Press Deadzone Bug**: The floating character could become permanently untouchable when returning to the homescreen because `FLAG_NOT_TOUCHABLE` was aggressively applied on drag completion. Completely re-engineered the touch listener using `GestureDetector` to cleanly distinguish taps, drags, and long-presses without manipulating the window touch flags, restoring flawless interaction.
- **ColorOS Android 13 Accessibility Hard-Block Bypass**: Re-engineered `MainActivity.kt` to explicitly detect Android 13's "Restricted Setting" accessibility block. Implemented an automated fallback UI that seamlessly hands the user off to `ACTION_APPLICATION_DETAILS_SETTINGS` to whitelist the app, followed by `ACTION_ACCESSIBILITY_SETTINGS` to safely enable the core service, completely resolving the ColorOS sideloading lock.
- **ULTIMATE ColorOS 13 Missing 3-Dot Menu Bypass**: Solved the critical missing 3-dot menu bug in heavily modified OS distributions like OPPO/ColorOS by utilizing a session-based self-installer architecture. Added `REQUEST_INSTALL_PACKAGES` permission and a "ColorOS Bypass" mechanism in `MainActivity.kt` that utilizes the Android `PackageInstaller` API to reinstall its own APK directly from the filesystem. Because the installation originates from a session-based API (mimicking an app store), the system fundamentally whitelists the app and permanently destroys the Restricted Settings lock.
- **Android 12+ Foreground Service Crash Fix**: Resolved a fatal `ForegroundServiceStartNotAllowedException` crash loop occurring instantly after the PackageInstaller update. The update was triggering `MainActivity` silently in the background, which then instantly attempted to launch the `CompanionOverlayService` foreground service from its `onCreate()` block before becoming visible. Deferred the foreground service orchestration to the `onResume()` lifecycle phase and wrapped it in robust exception handling, completely eliminating the crash. Also patched potential NullPointerExceptions from OEM-specific `GestureDetector` inputs.
- **GestureDetector Build Integrity Fix**: Corrected a compilation failure inside `CompanionOverlayService.kt` caused by an aggressive null-safety patch against the Android `GestureDetector` contract. Reverted `MotionEvent?` back to strictly non-null `MotionEvent` to correctly abide by the `@NonNull` annotations defined by the upstream Android View framework, restoring GitHub Actions CI/CD integrity.
- **System Auto-Restart Crash Loop**: Fixed the true root cause of the "DosCom keeps stopping" post-reinstall crash loop. When the `PackageInstaller` updated the app, the system forcefully killed the active process and subsequently attempted to auto-restart the running `CompanionOverlayService` natively in the background. Because it was a `mediaProjection` foreground service, Android 12+ immediately crashed it via `ForegroundServiceStartNotAllowedException`, repeatedly. Fixed by explicitly overriding `onStartCommand` to return `START_NOT_STICKY`, prohibiting illegal background restarts.
- **ColorOS Bypass Scroll Bug**: Fixed an issue where the programmatic "Option B: ColorOS Bypass" button was pushed off the bottom of the screen on some devices due to long explanatory text and rigid constraints. Wrapped the entire `MainActivity` configuration block inside a dynamically sized `ScrollView` to ensure absolute visibility. Added robust try-catch mechanisms to all activity and service initialization blocks.
- **Duplicate Method Build Fix**: Resolved a Kotlin compiler error caused by two conflicting `onStartCommand` overrides in `CompanionOverlayService.kt` introduced during the `START_NOT_STICKY` patch. Removed the legacy `START_STICKY` override, restoring CI/CD build integrity.
- **Global Crash Logger**: Implemented a global `UncaughtExceptionHandler` in a custom `DosComApplication` class to intercept silent early-lifecycle crashes and save the raw stack traces to the device's accessible external files directory for debugging without adb.
- **MainActivity ClassNotFoundException Fix**: Fixed a fatal `ClassNotFoundException` that caused the app to crash instantly upon launch. The `MainActivity.kt` file was missing its `package com.devenlucaz.doscom` declaration, causing the Kotlin compiler to place it in the default package. Android's `ActivityThread` failed to locate `.MainActivity` under the declared namespace, leading to an immediate process termination. Restored the package declaration to properly align with the manifest.
- **PackageInstaller Bypass Hang Fix**: Resolved an issue where the ColorOS bypass mechanism would hang indefinitely on "Preparing installation..." without showing the system install prompt. On Android 13, the `PackageInstaller` blocks UI generation from background activities via `PendingIntent.getActivity`. Changed the intent mechanism to `PendingIntent.getBroadcast`, registered a dynamic `BroadcastReceiver` to capture `STATUS_PENDING_USER_ACTION`, and manually launched the extracted `EXTRA_INTENT` with `FLAG_ACTIVITY_NEW_TASK` to force the system dialog to appear. Also implemented a 10-second timeout failsafe.
- **PackageInstaller Build Fix**: Resolved Kotlin compiler `Unresolved reference` errors in `MainActivity.kt` caused by using the non-existent `PackageInstaller.EXTRA_INTENT` constant instead of `Intent.EXTRA_INTENT`, and using the wrong namespace for `ContextCompat`.
- **Launcher Accessibility Scanner Fix**: Improved `AccessibilityScanner` logic to detect app icons on the ColorOS default launcher. The previous implementation only scanned the "active" window via `rootInActiveWindow`, missing the underlying launcher window. Implemented `flagRetrieveInteractiveWindows` in the accessibility config and updated `ScreenReader.kt` to iterate through all active `windows`. Enhanced the keyword matcher to search against `viewIdResourceName` in addition to `text` and `contentDescription`. Added extensive debug logging to monitor exactly what UI elements the Accessibility Service is detecting.
- **Fuzzy Keyword Matching**: Upgraded `AccessibilityScanner` to use a word-by-word fuzzy matching algorithm. Now handles complex user queries like "chrome" correctly matching against "Google Chrome", and "doscom" successfully matching against "DosCom". Also updated `KeywordExtractor` to accurately strip prepositional filler words without accidentally deleting target app names.
- **App Package Name Fallback Mapping**: Built an internal `APP_PACKAGE_MAP` in `AccessibilityScanner` that maps common app search terms (e.g., "camera", "youtube", "whatsapp", "settings") directly to their canonical Android package IDs (including OEM-specific variants like `com.coloros.camera`). If the textual node scan fails to find an icon, the service now performs a secondary recursive scan filtering for these specific package IDs across `packageName`, `viewIdResourceName`, and `contentDescription`.
- **New App Icon**: Replaced the default black circle Android icon with a custom-designed, friendly, glowing robotic AI companion face. The icon was generated and downscaled into all proper `mipmap` densities (`mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`) for a crisp appearance on any device. Fixed an issue where `AndroidManifest.xml` and `CompanionOverlayService` were still hardcoded to look for the old `drawable/ic_launcher` resources instead of the new `mipmap` variants, causing the OS to fallback to the default Android graphic.
- **Revamped README**: Completely rewrote `README.md` to be extremely user-friendly and non-technical. Added clear, emoji-rich instructions on what DosCom does, how to install it via Obtainium, how to bypass ColorOS restrictions, and how to use the overlay UI.

### Added (Phase 7 Complete)
- Implemented `VoiceInputService` wrapper utilizing Android's `SpeechRecognizer` API with `LANGUAGE_MODEL_FREE_FORM`.
- Upgraded voice recognition accuracy by forcing the `EXTRA_LANGUAGE` to "en-IN", increasing `EXTRA_MAX_RESULTS` to 3, and enabling `EXTRA_PARTIAL_RESULTS`.
- Updated `ChatInputOverlay` to include a new "Mic" button alongside the text input field.
- Implemented logic to hide the soft keyboard, enter the `CharacterState.LISTEN` animation, and trigger the voice service when the Mic button is pressed.
- Added live partial result streaming so users can watch their speech transcribe in real-time, giving them the option to correct it manually instead of auto-submitting.
- Added a pulsing red circular animation to the Mic button and a rapid blinking red animation to the companion's antenna during the active listening state.
- Handled error states gracefully by falling back to the `IDLE_BOB` state and displaying a "Couldn't hear that, try typing?" speech bubble.

### Added (Phase 8 Complete — Gemini Integration)
- Implemented full `GeminiVisionClient` with Gemini 1.5 Flash API integration for screenshot-based UI element detection (Layer 2 fallback).
- Sends base64-encoded screenshots with structured prompts; parses JSON response with `found`, `x_percent`, `y_percent`, `explanation`, and `element_description` fields.
- Added `configure(key)` and `isConfigured()` methods for API key management at runtime.
- Added markdown code fence stripping for robust response parsing.
- Created `GeminiIntentBridge` for deep-linking queries to the Gemini app with Play Store fallback.
- Updated `ScreenReader` Layer 2 to check `isConfigured()` before calling Vision API and validate the `found` flag.

### Added (Phase 9 Complete — Notification Reactions)
- Created `DosComNotificationListener` extending `NotificationListenerService` to react to incoming notifications.
- Categorizes notifications into `wave` (messages), `worry` (battery/status), and `happy` (charging/system) reactions.
- Broadcasts reaction type via `LocalBroadcastManager` to `CompanionOverlayService`.
- `CompanionOverlayService` registers a `BroadcastReceiver` that triggers character animations: `REACT_WAVE` (2s), `REACT_WORRY` with "Low battery!" speech bubble (3s), `REACT_HAPPY` (2s).
- Added `localbroadcastmanager` dependency to `build.gradle.kts`.

### Added (Phase 10 Complete — Onboarding & Polish)
- Created `OnboardingActivity` with an 8-step guided setup flow: Welcome, Overlay Permission, Accessibility Service, Screen Capture, Battery Optimization, Auto-Launch (Oppo/ColorOS), Microphone Permission, and optional Vision API Key entry.
- Each step shows an emoji icon, title, description, and an action button that turns green with a checkmark once the permission is granted.
- Created `ConfigManager` to securely store and retrieve the Gemini API key in app-private JSON storage.
- Created `BatteryOptimizationHelper` to request and check battery optimization exemption.
- Completely rewrote `MainActivity` as a minimal control panel: shows "DosCom is running" with live status indicators for Overlay, Accessibility, and Vision API, plus "Stop DosCom" and "Re-run Setup" buttons.
- `MainActivity` now routes to `OnboardingActivity` on first launch and resets onboarding if overlay permission is revoked.
