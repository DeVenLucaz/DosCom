# DosCom Privacy Policy

DosCom is designed to be **100% offline-first and privacy-preserving**.

---

## 1. Data Collection & Telemetry

- DosCom **does not** collect, transmit, sell, or share analytics, crash telemetry, advertising IDs, or personal data to any developer server.
- No account, login, or cloud API key is required.

---

## 2. On-Device Data Storage

All companion state lives exclusively inside Android's private app storage (`filesDir` and Jetpack `DataStore`) with both OS cloud Auto Backup and device-transfer backups disabled (`android:allowBackup="false"`, `data_extraction_rules.xml`, `backup_rules.xml`):
- `brain.json`: SNN weights & behavioral reinforcement history (`DosCombrain`).
- `vernux_phrases.json` & `vernux_style.json`: Locally confirmed slang shortcuts and reply tone preferences.
- Autonomy traits, favorite screen corner, ToyBox discoveries, and per-app Quiet Mode preferences.

Optional user-initiated JSON backups (`Export Backup`) are saved to a location chosen by you via Android's Storage Access Framework (SAF) and **exclude** Custom AI API keys.

---

## 3. Permissions Breakdown

Every permission beyond `SYSTEM_ALERT_WINDOW` is optional and user-controlled:

- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Required to draw the floating companion and interactive speech bubbles.
- **App Awareness (`PACKAGE_USAGE_STATS`, Optional):** Reads the active foreground package category locally so DosCom knows when to apply Quiet Mode or enforce banking/payment Safety Shield rules.
- **Screen Vision (`MediaProjection` OCR, Optional):** Captures a single in-memory frame only when triggered for on-device ML Kit text recognition (`"find ..."`, `"copy otp"`). Frames are processed in RAM and immediately discarded — never stored to disk or sent off-device.
- **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`, Optional):** Enables card/keyboard perching and user-requested navigation (`scroll`, `back`, `home`, `find`). Banking/UPI/password fields and sensitive dialogs are strictly blocked by `ActionSafetyShield`.
- **Voice Microphone (`RECORD_AUDIO`, Optional):** Used strictly when you tap the mic button inside the chat bar via Android's system recognizer.
- **Notifications (`POST_NOTIFICATIONS` / `BIND_NOTIFICATION_LISTENER_SERVICE`, Optional):** Supports Ghost Mode controls and curious arrival animations without broadcasting private notification content to external servers.
- **Optional Smart Meaning Pack & Local AI Link:** If you explicitly download the optional `Smart Meaning Pack` (`~14.2 MB`) from GitHub Releases, inference runs locally on-device (`FROM_SYSTEM_ONLY` TFLite). If you manually configure a Custom AI URL (such as local `llamdrop` at `http://127.0.0.1:8080`), prompts are sent only to the endpoint you configured.
