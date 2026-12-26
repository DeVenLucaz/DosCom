# Contributing to DosCom

Thank you for helping improve DosCom — a tiny offline Android creature built with Kotlin, Spark Core SNN, and hybrid 2D/3D visuals.

---

## Project Links

- **Website Showcase:** [devenlucaz.github.io/DevLuz](https://devenlucaz.github.io/DevLuz/#projects)
- **Research & Architecture Deep-Dive:** [SNN & Body Architecture Notes](https://devenlucaz.github.io/DevLuz/research.html#doscom-snn)
- **Project Wiki:** [DosCom Wiki](https://github.com/DeVenLucaz/DosCom/wiki)

---

## Prerequisites & Local Setup

- **JDK 17**
- **Android SDK 34** (`compileSdk = 34`, `minSdk = 26`)
- Clone the repo and run unit tests:

```bash
git clone https://github.com/DeVenLucaz/DosCom.git
cd DosCom
./gradlew testDebugUnitTest
```

To build a debug APK locally:

```bash
./gradlew assembleDebug
```

> **Note on Keystores:** Never commit `.keystore`, `.jks`, or signing passwords. Release signing reads `KEYSTORE_PATH` / `KEYSTORE_*` environment variables in GitHub Actions only.

---

## Pull Request Guidelines

1. **Keep DosCom Offline & Safe:** Never add cloud analytics, camera capture permissions, background network polling, or weaken `ActionSafetyShield` banking/UPI/password protections.
2. **Test Pure Logic Cleanly:** Add or update JUnit unit tests in `app/src/test` for any changes to SNN math, `BrainAutonomy`, `DosCom-Vernux` intent/safety rules, `SleepTimerPolicy`, sprite/GLB manifests, or spatial bounds.
3. **Update Docs When Changing User Behavior:** Reflect user-facing changes in `CHANGELOG.md` and `wiki/` where appropriate.
4. **License Compatibility:** App shell contributions are licensed under **GNU GPL-3.0** ([`LICENSE`](LICENSE)). Experimental AI Core contributions (`brain/`, `vernux/`, `ai/`, `base_brain.json`, `scripts/doscom_sim.py`, `scripts/build_meaning_pack.py`) are licensed under **PolyForm Noncommercial 1.0.0** ([`LICENSE-AI-CORE.md`](LICENSE-AI-CORE.md)).
