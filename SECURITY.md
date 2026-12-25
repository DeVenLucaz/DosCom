# Security Policy

## Supported Versions

Security fixes and build updates apply to the active release branch (`main`):

| Version Series | Supported |
|---|---|
| `v5.x` (`v5.2.0-rc1` / `v5.1.x`) | ✅ Yes |
| `< v5.0` | ❌ Unsupported — upgrade via [Releases](https://github.com/DeVenLucaz/DosCom/releases/latest) or Obtainium |

---

## Reporting a Vulnerability

Please **do not** open public GitHub issues for security vulnerabilities, Accessibility bypasses, or Safety Shield flaws.

- **Preferred:** Submit a private report via [GitHub Security Advisories](https://github.com/DeVenLucaz/DosCom/security/advisories/new).
- Include the DosCom version, Android version/ROM (e.g. Android 14 / ColorOS / OneUI), mode (`ALIVE`, `AWAKE`, `AWARE`), steps to reproduce, and impact.

---

## Built-In Security & Safety Boundaries

DosCom operates as a floating overlay with optional screen observation tools, and enforces strict defensive boundaries in code:

1. **Zero Analytics & Zero Camera Access:** DosCom contains no cloud telemetry SDKs, ad networks, or camera capture code (`0 KB` camera code; `BiometricPrompt` uses OS credential APIs only).
2. **4-Tier Action Safety Shield (`ActionSafetyShield.kt`):**
   - Banking, UPI, wallet, payment, permission grant, lock-screen, and app-uninstall contexts block automated UI clicks (`RED_PROTECTED` / `HARD_BLOCKED`).
   - Password/PIN input fields are never read, scraped, or clicked.
   - Sensitive tool execution (launching external apps, clipboard copies, screen clicks) requires explicit tap confirmation via `ConfirmRing`.
3. **Strict Local-Only Storage (`android:allowBackup="false"`):** Cloud Android Auto Backup is disabled so local SNN weights (`brain.json`), learned vocabulary, preferences, and optional Custom AI keys never auto-upload to Google Drive. Manual exports via `DosComBackupManager` explicitly omit Custom AI API keys.
4. **Localhost-Restricted Cleartext Traffic (`network_security_config.xml`):** Cleartext HTTP is permitted solely for loopback hosts (`127.0.0.1`, `localhost`, `10.0.2.2`) to support local LLM servers like `llamdrop`. External HTTPS downloads (such as the optional Smart Meaning Pack) enforce TLS and SHA-256 verification.
5. **Verified Checksums:** Release builds ship with `SHA256SUMS.txt` alongside `DosCom-release.apk`.
