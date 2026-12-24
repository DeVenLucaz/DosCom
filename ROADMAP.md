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

- [ ] **Refactor `CompanionOverlayService.kt` (`1,711` lines):** Split into focused `TouchCoordinator`, `QueryRouter`, and `OverlayLifecycle` helpers while keeping overlay stability high.
- [ ] **Local Ownership Tools:** One-tap **Export / Import Backup** (`brain.json` + learned vocabulary + preferences) alongside selective Reset.
- [ ] **Final Release QA:** Full test pass, onboarding/Restricted Settings polish, GitHub `v4.0.0` release APK, and live portfolio + `Research` update.

---

## Optional Future Modular Packs *(Opt-In Add-Ons, Keep Core `~8.3–8.5 MB`)*

- [ ] **Optional "Smart Meaning Pack" (`~15–25 MB` downloadable `LiteRT` `INT8` encoder, no `llama.cpp`):** Semantic fallback matching unseen slang/phrasings to verified `DosCom-Vernux` commands offline using CPU/NPU delegates — installed strictly on demand like a game Resource Pack.
- [ ] **Opt-In Glance Camera Expressions (`~200 KB` unbundled Play Services ML Kit Face Detection + `0 KB` Android `BiometricPrompt`):** Strictly glance-only (never `24/7` background camera drain) for smile reactions, head-tilt 3D mirroring, nod/shake hands-free confirmation, late-night sleepy-eye bedtime prompts, and native biometric lock around brain backup/reset.
