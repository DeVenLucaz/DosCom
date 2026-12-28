# DosCom · v5.2.0-rc2

[![CI Build](https://github.com/DeVenLucaz/DosCom/actions/workflows/build.yml/badge.svg)](https://github.com/DeVenLucaz/DosCom/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/DeVenLucaz/DosCom?label=Release&color=00b4ff)](https://github.com/DeVenLucaz/DosCom/releases/latest)
[![License: Dual (GPLv3 + PolyForm NC)](https://img.shields.io/badge/License-GPLv3%20%2B%20PolyForm--NC-00e5ff.svg)](LICENSE-AI-CORE.md)
[![Android API 26+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-00ff9c.svg)](https://github.com/DeVenLucaz/DosCom/releases/latest)

**Dedicated Site:** [devenlucaz.github.io/DevLuz/doscom](https://devenlucaz.github.io/DevLuz/doscom/) · **SNN Research:** [Architecture Deep-Dive](https://devenlucaz.github.io/DevLuz/research.html#doscom-snn) · **Docs:** [Live Wiki](https://github.com/DeVenLucaz/DosCom/wiki) · **Privacy:** [PRIVACY.md](PRIVACY.md) · **Security:** [SECURITY.md](SECURITY.md)

> *"DosCom" is not an assistant pretending to be alive.*
> *It is a tiny living creature that occasionally helps.*

DosCom is a free, source-available **Android Shimeji alternative & 3D floating desktop pet** powered by a pure-Kotlin Spiking Neural Network (**Spark Core `v3.2.0`**). Unlike bloated ad-filled screen pets or cloud chatbots, DosCom runs **100% offline** on your phone — climbing screen bezels, playing with 26 bone-tracked props, reading screens locally via OCR, and running safe voice commands with zero cloud telemetry.

> **Licensing:** App Shell = **[GNU GPL-3.0](LICENSE)** · Experimental AI Core (`Spark Core v3.2.0`, `DosCom-Vernux`, Meaning Pack tooling) = **[PolyForm Noncommercial 1.0.0](LICENSE-AI-CORE.md)** *(free for personal, student, research & hobby reuse; no commercial use without permission)*.

---

## Who Is DosCom For?

- 📱 **Android Shimeji & Desktop Pet Fans:** Want a customizable floating mascot that walks, hangs upside-down from bezels, perches above your keyboard, and never pushes ads or paid skins.
- 🔒 **Privacy-First Android Users:** Zero camera code, cloud backups disabled (`android:allowBackup="false"`), zero analytics, and strict banking/UPI/password protection.
- 🧠 **Offline & Local AI Tinkerers:** Combines a real 24-input Leaky Integrate-and-Fire SNN (`DosCombrain`), deterministic offline tools (`DosCom-Vernux`), optional 14.2 MB `MiniLM INT8` fallback, and optional [`llamdrop`](https://github.com/DeVenLucaz/llamdrop) localhost AI linking.
- 🔋 **Midrange Phone Owners:** Everyday hovering runs on lightweight `2x`-SSAA 2D sprites (~0% idle GPU draw), while `AWARE` mode lets you switch smoothly between 2D Sprites and the 3D `DosCom.glb` rig.

---

## Install

> **Recommended: Install DosCom through [Obtainium](https://github.com/ImranR98/Obtainium) or ADB.**
>
> Android 13+ blocks Accessibility Service by default for APKs installed manually via browser/file manager (`Restricted setting`). Obtainium + Shizuku / ADB lifts the restriction cleanly — or on ColorOS/Android 13+, tap **Accessibility → DosCom** once, then open **App Info → ⋮ → Allow restricted settings**. You can also use **Screen Vision (OCR)** without Accessibility.

**Step 1 — Install Obtainium (or grab the APK from Releases)**
Download Obtainium from [obtainium.imranr.dev](https://obtainium.imranr.dev) or add the latest APK from [GitHub Releases](https://github.com/DeVenLucaz/DosCom/releases/latest).

**Step 2 — Add DosCom in Obtainium**
Open Obtainium → Add App → paste:
```
https://github.com/DeVenLucaz/DosCom
```

**Step 3 — Install and run**
Complete onboarding (`Display over other apps` + optional Usage Access, Screen Vision, Notifications, Accessibility).

> **Min Android:** 8.0 (API 26) · **Target:** Android 14 (API 34) · **Size:** ~12.0 MiB (universal APK · optional Smart Meaning Pack ~14.2 MB in Settings)

---

## The Three Modes

Switch modes anytime by **double tapping** DosCom. **Triple tap** opens Settings. **Long press** opens Reactions & Chat. **Rub head** for headpats. **Pinch** resizes.

### ALIVE 🐾 (Eco 2D)
Overlay permission only. Ultra-light `384px` `2x`-SSAA WebP sprite animation engine.
Pure living companion — wanders, climbs wall ladders, uses ToyBox props, reacts to phone sensors, and sleeps with zero utility pressure.

Antenna / eyes glow **cyan**.

### AWAKE 💬 (2D + Chat & Caretaker)
Everything in ALIVE, plus **Spark Core Offline Speech** and **Gentle Caretaker**.
Speaks naturally using app awareness, mood, session length, ML Kit unbundled **Smart Reply** (`~200 KB`), and an optional **local AI / `llamdrop` (`localhost:8080`)** link in Settings.

Antenna / eyes glow **sky blue**.

### AWARE 🧠 (2D/3D Toggle + Screen Sense)
Everything in AWAKE, rendered with either the custom-sculpted **Astro-ink-drop 3D model** (`DosCom.glb`, `76` pruned companion animations via hardware-accelerated `<model-viewer>`) or ultra-smooth **2D WebP sprites** (switchable in Settings), plus on-device **Screen Vision (OCR)** and optional Accessibility pointing/ledge perching.

Antenna / eyes glow **emerald green**.

### Touch & Ghost Modes (`Settings → Ghost Mode` / Quick Settings Tile)
Separate from `ALIVE` / `AWAKE` / `AWARE`, control how DosCom handles screen touches over games, typing, or videos:
- **Interactive (`100%` opacity):** Compact body-fitted touch box (cuts ~65% empty corner air) for full taps, drag, headpats, throws, and chat (`0.72` calm dim inside Quiet apps). Gentle slow drags merely reposition DosCom without lowering `trust`.
- **Semi-Ghost (`65%` Smart Auto-Yield):** Automatically lets touches pass cleanly through inside active apps, games, and keyboards with **zero blocking center dead-zone**, while returning to `Interactive` on calm launchers — plus **Wake 25s** in the notification shade & a **DosCom Ghost** Quick Settings tile. Freezes SNN rewards/penalties while yielded and records non-punitive app preference.
- **Full Ghost (`30%` Locked Pass-Through):** Pure zero-touch ambient overlay everywhere (even on Home), muting autonomous speech & chirps and freezing SNN weights/strikes until you tap **Disable Ghost** in the notification, Quick Tile, or Settings.

---

## What DosCom Does

### Hybrid 2D/3D Astro-ink-drop Visuals
- **3D Model (`AWARE` option):** Custom sculpted `DosCom.glb` with spiral galaxy torso emittance and `86` curated skeletal companion clips (`180ms` smooth crossfades + `ClipChainGrammar`).
- **HD Sprite Sheets (`47` Rows, up to `24` Frames):** `384×384` `2x`-SSAA WebP sheets covering idle, walk, run, jump chains, strafe shuffles, 360° spin, dodges, wall climbs, crawl, chair/floor sit transitions, sleep lie/rise transitions, magic casts, martial tricks, play-dead gag, sword chop, fishing cast/reel/catch, and live 60–120 FPS procedural eye blinks, gaze, `^_^` crescents, and chest galaxy shimmer.
- **3D-Matched Cosmic PBR Props (`toy_props_sheet.webp`):** `26` contrasting `256×256` `2x`-SSAA Three.js-rendered satin vinyl/metallic props (sharing DosCom's exact `RoomEnvironment + ACESFilmic` lighting rig!) driven by `prop_motion_tracks.json` skeletal wrist/head trajectories and calibrated fit offsets.

### Moves Like a Creature
- **Wall-Ladder Descent → Bottom Walk:** When perched high on a screen edge, DosCom spawns a glowing holographic wall ladder (`LadderOverlayView`) along the bezel, climbs straight down rung-by-rung, steps onto the floor, and walks or runs horizontally across the bottom.
- **Home Corner (`HomeCornerSystem`):** Learns where you prefer to park it (`DataStore`) and walks back to rest in your favorite corner.

### It Has a Life & Toys When Idle
- Explores 6 ToyBox items — **Fishing Rod**, **Magnifying Glass** (persisted discoveries: Ancient Fossil, Pirate Coin, Strange Rock, Mystery Artifact, Tiny Bug, Shiny Gem), **Treasure Map** (walks screen waypoints before digging), **Cardboard Sword**, **Binoculars**, and **Book** (lulls DosCom into a reading nap).
- Sleeps peacefully reclined on its side/back with closed crescent eyes and rising `Zzz` particles; wakes immediately on tap or drag.

### It Reacts to Your Phone & Cares About Pace
- **Live Music Dance Floor (`DanceChoreographyEngine`):** Detects background music anywhere (`AudioManager.isMusicActive`), pulls out `BOOMBOX`, mixes non-repeating step routines + floating neon music notes (`♪`/`♫`), adapts chill late-night sways vs. upbeat party grooves, and learns custom user combos (*"teach dance spin shuffle wave"*).
- **Room Darkness Flashlight (`Sensor.TYPE_LIGHT`):** When the room goes dark, equips `FLASHLIGHT` with a soft cyan spotlight cone while creeping (`Sneaking`).
- **Tilt-Gravity Surfing:** Tilting your phone sharply makes DosCom lean into the slope and surf toward the edge leaving cyan footprints.
- **Charging, Video Corner & Camera Photobombs:** Bursts electric sparks when plugged in before sitting down cleanly, tucks into a dimmed corner seat during `VIDEO` playback, and strikes randomized poses (`SUNGLASSES`, `PARTY_HAT`, `OVERSIZED_GLASSES`) in Camera.
- **Screenshots, Keyboard, Silent & Airplane Mode:** Waves (`"Caught in 4K!"`), peeks above open keyboards, sneaks silently on mute, and pops on aviator goggles in airplane mode.
- **Gentle Caretaker & Extended Idle Peek:** Cooldown-protected check-ins for late-night scrolling, long sessions, and low battery (`<= 15%`), plus binocular glass knocks (`spawnRippleRing`).

### Spark Core Brain & Quiet Mode (`DosCombrain.kt`, `brain.json` v5)
Every install grows an individual offline **4-Core Spiking Neural Network** (`Leaky Integrate-and-Fire` in pure Kotlin):
- `24` live telemetry inputs (no hardcoded stubs — battery, charging, time, live activity, session minutes, emotional sentiment, all 4 `PersonalityGrowth` traits including `TALKATIVE`, drag velocity, OCR detection, mood, app categories, quiet bias, caretaker flag).
- Masked specialization across **Subconscious (32)**, **Left Logic (56)**, and **Right Creative (56)** cores feeding into **Conscious (80)** → **`22` behavioral outputs** (Chill, Work, Magic, specific ToyBox props, Home Corner nap).
- **Per-App Quiet Mode (`AppPreferenceMemory`):** Learns which apps you quickly shoo/dismiss DosCom in (or explicitly tell it `"be quiet"`), automatically softening opacity and tucking out of the way next time you open those apps.

### DosCom-Vernux Offline Intent Core, Smart Meaning Pack & 4-Tier Safety Shield (`com.devenlucaz.doscom.vernux`, `com.devenlucaz.doscom.ai`)
> **Built Upon [`Vernux`](https://github.com/DeVenLucaz/Vernux):** `DosCom-Vernux` did not start from scratch — it was born by porting our sister offline plain-English Termux/Linux CLI project ([DeVenLucaz/Vernux](https://github.com/DeVenLucaz/Vernux)) into pure Kotlin ([research notes](https://devenlucaz.github.io/DevLuz/research.html#vernux-engine)). What `Vernux` proved in Python for safe `< 1 ms` terminal automation directly unlocked zero-LLM voice & text helpers inside DosCom (`+44 KB`).

Talk or type naturally in English or Hinglish with zero external LLM bloat (`+44 KB`):
- **4 Domains:** Creature actions (`ALIVE`+: *"take a nap"*, *"grab your sword"*, *"go fishing"*, *"peek a boo"*, *"chase my finger"*, *"summon twin"*, *"stay quiet"*), Phone mini-tools (`AWAKE`+: torch, battery, timers/alarms, app launch, offline math, OCR/OTP copy), Screen actions (`AWARE`: *"scroll down"*, *"go back"*, *"find search"*), and multi-step **Recipes** (*"focus mode"*, *"bedtime"*, *"dev mode"*).
- **Optional Smart Meaning Pack (~14.2 MB download, Settings):** On-demand unbundled `play-services-tflite-java` INT8 `all-MiniLM-L6-v2` sentence encoder (`34`-intent cosine matcher + WordPiece tokenizer, SHA-256 verified) triggered only when `< 1 ms` `DosCom-Vernux` finds no direct match, auto-unloading after 2 minutes idle (`0 MB` idle RAM).
- **Brain Autonomy Layer (`BrainAutonomy.kt` + `DosCombrain.kt`):** Rate-coded, baseline-advantage SNN learning with homeostatic decay & episodic replay coupled with persisted grooming traits (`trust`, `energy`, `curiosity`, `shyness`) guiding wander pace, bezel caution, sleep readiness, tap dispositions, playful events, and speech flavor.
- **4-Tier Safety Shield:** `GREEN_AUTO` → `YELLOW_CONFIRM` (`ConfirmRing` + tap prompt) → `RED_PROTECTED` (blocks automated clicks inside banking/UPI/payment apps, permission dialogs, and uninstall screens) → `HARD_BLOCKED` (password/PIN fields, lock screen, payment confirmation).
- **100% Local Self-Learning & Privacy Lock:** Confirms *"Did you mean...?"* suggestions into `vernux_phrases.json`, adapts `CRISP` / `BALANCED` / `PLAYFUL` tone in `vernux_style.json`, grows from **Baby Spark → Curious Toddler → Grown Buddy**, and protects backups & mind resets with an optional system `BiometricPrompt` lock.

### Next-Level Shimeji Physics & Screen Play
- **Gravity Throw, Bounce & Cling (`ShimejiPhysics.kt`):** Velocity-tracked tosses drop with gravity, bounce on the floor, cling to side bezels or upside down on the ceiling, and perch directly on real Android app UI ledges in `AWARE` mode.
- **Playful FX & Easter Eggs:** Holographic wall ladder (`LadderOverlayView`), fading glowing cyan footprints & heart/sparkle bursts (`ScreenFxOverlayView`), edge **Peek-a-Boo**, rare ~20s translucent buddy twin (`SPRITE_2D`), 15s bottom-bezel **Chase My Finger**, micro-haptics, and optional `0 KB` pure-math chirps (auto-muted in Silent/Quiet Mode).

### Local Ownership (Backup, Restore & Selective Reset)
- One-tap **Export / Import Backup** (`DosComBackupManager.kt` via Android SAF) saves `brain.json`, learned Vernux phrases & style, and safe preferences (excluding API keys).
- **Selective Reset** clears just SNN weights, Vernux vocabulary/style, quiet-app habits, ToyBox discoveries, or everything.

### Emotion & Birthdays
Tracks decayed persistent sentiment (`EmotionalMemory`) and celebrates both your birthday (set in Settings) and DosCom's own install anniversary with party hats, gift boxes, and tiny cake.

---

## Tech Stack

Kotlin · DosCom-Vernux (pure-Kotlin intent core, `41` intents + 4-tier Safety Shield) · Optional unbundled Play Services TFLite (`all-MiniLM-L6-v2` INT8 Smart Meaning Pack) · Custom 3D `DosCom.glb` (`<model-viewer>`, `86` companion clips) · `47`-row `2x`-SSAA WebP Sprites & `26` 3D Cosmic PBR Props · `WindowManager` · `AccessibilityService` · ML Kit OCR + Unbundled Smart Reply · Spark Core SNN + Brain Autonomy (`base_brain.json` Day-1 instincts) · `LifeLoopEngine` & `SleepTimerPolicy` · Jetpack `DataStore` · AndroidX `BiometricPrompt` · Dagger Hilt · `Choreographer` · Procedural `AudioTrack` PCM · Dark-Cosmic Studio UI · JVM Unit Tests + Android Lint · GitHub Actions CI/CD

---

## Build & Verify from Source

```bash
git clone https://github.com/DeVenLucaz/DosCom
cd DosCom
./gradlew testDebugUnitTest lintDebug
./gradlew assembleDebug
```

Requires: Android SDK 34+, JDK 17. CI runs unit tests + Android Lint on every push and PR, and signs release APKs (`SHA256SUMS.txt` included) on every push to `main`. See [CONTRIBUTING.md](CONTRIBUTING.md), [SECURITY.md](SECURITY.md), and [PRIVACY.md](PRIVACY.md).

---

## Other Projects

| Project | What it does |
|---|---|
| 💣 **[MINEPATH](https://github.com/DeVenLucaz/minepath)** | Browser & Android minesweeper survival game. One chicken. One minefield. |
| 🦙 **[llamdrop](https://github.com/DeVenLucaz/llamdrop)** | Run local AI on any device — Android, Linux, Raspberry Pi. |
| 🟢 **[Vernux](https://github.com/DeVenLucaz/Vernux)** | Offline natural-language CLI for Termux & Linux with 4-tier safety shield. |
| 🤖 **[Lok.AI](https://github.com/DeVenLucaz/Lok.AI)** | Native Android local GGUF app powered by C++ JNI + `llama.cpp`. |

---

## Frequently Asked Questions (FAQ)

- **Is DosCom free and ad-free?** Yes — DosCom is 100% free with zero ads, subscriptions, or paywalled pets (dual-licensed: **GPL-3.0** App Shell + **PolyForm Noncommercial 1.0.0** AI Core).
- **Does DosCom send screen data or voice to any cloud server?** Never. SNN weights, habits, slang memory, and OCR frames stay completely on-device inside private storage (`android:allowBackup="false"`).
- **Is it safe around banking, UPI, and password screens?** Yes — `ActionSafetyShield` strictly blocks Accessibility reads and clicks inside banking/payment apps, PIN/password inputs, lock screens, and uninstall dialogs, and requires tap confirmation (`ConfirmRing`) before external app launches or clipboard copies.
- **Do I need root or Accessibility permission?** Neither is required. `ALIVE` and `AWAKE` run without Accessibility, and even `AWARE` supports offline **Screen Vision (OCR)** on Android without Accessibility.
- **Will it drain battery on a midrange phone?** Everyday `ALIVE` and `AWAKE` modes use light 2D sprites (plus `SleepTimerPolicy` auto-naps), and you can even toggle **Use 3D Model in AWARE Mode** off for lightweight 2D performance.

---

## Modular Downloads (Inspect & Learn)

Curious developers, students, and hobbyists can inspect or embed the standalone modules under **[PolyForm Noncommercial 1.0.0](LICENSE-AI-CORE.md)**:

- **Spark Core Brain (`v3.2.0` · Schema `v5`):** Evolves from Phase 8 `v1.0.0` (`8` inputs [6 mocks] → `48` neurons) into `v3.2.0` (`24` live inputs → `224` masked LIF neurons across 4 cores + `4,000`-episode `DosComSim` Day-1 `base_brain.json`). Grab `spark-core-v3.2.0.zip` or `base_brain.json` from [Releases](https://github.com/DeVenLucaz/DosCom/releases/tag/spark-core-v3.2.0).
- **DosCom-Vernux (`v1.0.0` · Android/Kotlin):** Offline 34-intent engine, slang learner & 4-tier `ActionSafetyShield` (`doscom-vernux-v1.0.0.zip` at [Releases](https://github.com/DeVenLucaz/DosCom/releases/tag/doscom-vernux-v1.0.0)). Looking for Termux/Linux CLI? Use standalone **[Vernux (`v0.9.2`, GPL-3.0)](https://github.com/DeVenLucaz/Vernux/releases/tag/v0.9.2)**.
- **Smart Meaning Pack (`v1` · `14.2 MB`):** Optional INT8 `all-MiniLM-L6-v2` fallback (`smart-meaning-pack-v1.zip` at [Releases](https://github.com/DeVenLucaz/DosCom/releases/tag/meaning-pack-v1) — `model.tflite` & `vocab.txt` under Apache-2.0, DosCom `anchors.json` under PolyForm Noncommercial 1.0.0).

---

## License

Dual-licensed by component:
- **App Shell, Services, Physics & Visuals:** **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**
- **Experimental AI Core (`brain/`, `vernux/`, `ai/`, `base_brain.json`, `doscom_sim.py`, `build_meaning_pack.py`):** **[PolyForm Noncommercial License 1.0.0](LICENSE-AI-CORE.md)** *(free for research, hobby & non-commercial projects with attribution; upstream `all-MiniLM-L6-v2` in `Smart Meaning Pack` remains Apache-2.0)*

Check [`PRIVACY.md`](PRIVACY.md) and [`SECURITY.md`](SECURITY.md) for offline privacy guarantees and Safety Shield scope.

---

## Built By

**DeVen — [DeVenLucaz](https://github.com/DeVenLucaz)**
Independent builder. Pune, India.
Creating Android apps, local AI tools, games, and fiction directly from a phone in Termux.

*There is a tiny creature living inside my phone.*
