// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

/**
 * 4-tier context-aware Action Safety Shield for DosCom-Vernux.
 *
 * Tiers:
 * - [SafetyTier.GREEN_AUTO]: safe read-only checks, creature actions, torch, math, timers.
 * - [SafetyTier.YELLOW_CONFIRM]: tap-to-confirm before app launches, mode switches, screen data copy, or navigation.
 * - [SafetyTier.RED_PROTECTED]: sensitive context (banking/UPI/payment apps, permission dialogs, uninstall screens).
 * - [SafetyTier.HARD_BLOCKED]: absolute hard stop (password/PIN/CVV fields, lock screens, payment submission).
 */
object ActionSafetyShield {

    private val PROTECTED_APP_KEYWORDS = listOf(
        "gpay", "google.android.apps.nbu.paisa", "phonepe", "paytm", "bhim", "npci",
        "bank", "hdfc", "icici", "axisbank", "kotak", "canara", "bankofbaroda",
        "indusind", "yesbank", "razorpay", "dreamplug", "mobikwik", "freecharge",
        "amazonpay", "paypal", "venmo", "cashapp", "stripe", "revolut", "chase",
        "wellsfargo", "citibank", "wallet", "slicepay", "fi.money", "groww",
        "zerodha", "upstox", "angelone", "binance", "coinbase", "metamask", "trust.crypto"
    )

    private val PROTECTED_SHORT_WORD_RE = Regex(
        """\b(upi|sbi|pnb|bob|cred|axis|pay)\b""",
        RegexOption.IGNORE_CASE
    )

    private val SYSTEM_SENSITIVE_PACKAGES = listOf(
        "permissioncontroller",
        "packageinstaller",
        "com.android.settings.biometrics",
        "com.android.systemui.keyguard",
        "com.android.keyguard",
        "com.coloros.safecenter",
        "com.oplus.securitypermission"
    )

    private val HARD_STOP_TEXT_KEYWORDS = listOf(
        "enter password", "password", "passcode", "enter pin", "upi pin", "mpin",
        "enter cvv", "cvv", "security code", "card number", "unlock phone",
        "draw pattern", "confirm payment", "pay now", "send money", "transfer now",
        "authorise payment", "authorize payment", "enter otp to pay", "enter mpin"
    )

    private val PROTECTED_SCREEN_KEYWORDS = listOf(
        "uninstall", "clear data", "factory reset", "allow restricted settings",
        "device admin", "grant permission", "allow all the time", "bank account",
        "netbanking", "net banking", "upi id", "debit card", "credit card",
        "gpay", "google pay", "phonepe", "paytm", "bhim", "bank balance"
    )

    private val HARD_STOP_TARGET_KEYWORDS = listOf(
        "pay", "send money", "transfer", "confirm purchase", "buy now",
        "delete account", "factory reset", "erase all", "format", "uninstall",
        "password", "pin", "cvv", "mpin"
    )

    fun isProtectedApp(packageName: String, appLabel: String = ""): Boolean {
        val pkg = packageName.lowercase()
        val label = appLabel.lowercase()
        if (pkg.isBlank() && label.isBlank()) return false
        return PROTECTED_APP_KEYWORDS.any { pkg.contains(it) || label.contains(it) } ||
            SYSTEM_SENSITIVE_PACKAGES.any { pkg.contains(it) } ||
            PROTECTED_SHORT_WORD_RE.containsMatchIn(pkg.replace('.', ' ')) ||
            PROTECTED_SHORT_WORD_RE.containsMatchIn(label)
    }

    private fun isPermissionOrUninstallContext(context: ActionContext): Boolean {
        val pkg = context.foregroundPackage.lowercase()
        val vis = context.visibleTextSnippet.lowercase()
        return SYSTEM_SENSITIVE_PACKAGES.any { pkg.contains(it) } ||
            PROTECTED_SCREEN_KEYWORDS.any { vis.contains(it) }
    }

    private fun isHardStopContext(context: ActionContext): String? {
        if (context.isPasswordFieldFocused) {
            return "Password/PIN field is active. DosCom never touches credential inputs."
        }
        if (context.isLockScreenActive) {
            return "Lock screen is active. Unlock your phone first."
        }
        val vis = context.visibleTextSnippet.lowercase()
        if (HARD_STOP_TEXT_KEYWORDS.any { vis.contains(it) }) {
            return "Sensitive credential or payment prompt detected on screen."
        }
        val target = context.requestedTargetText.lowercase()
        if (target.isNotBlank() && HARD_STOP_TARGET_KEYWORDS.any { target.contains(it) }) {
            return "Blocked automated action targeting sensitive action \"$target\"."
        }
        return null
    }

    fun evaluate(pattern: IntentPattern, context: ActionContext = ActionContext()): SafetyDecision {
        // Hard-stop gate for automated screen interactions and sensitive data extraction
        if (pattern.isAutomatedScreenAction) {
            val hardReason = isHardStopContext(context)
            if (hardReason != null) {
                return SafetyDecision(
                    tier = SafetyTier.HARD_BLOCKED,
                    allowed = false,
                    requiresConfirmation = false,
                    hardStop = true,
                    reason = hardReason
                )
            }
            if (isProtectedApp(context.foregroundPackage, context.foregroundLabel)) {
                return SafetyDecision(
                    tier = SafetyTier.RED_PROTECTED,
                    allowed = false,
                    requiresConfirmation = false,
                    hardStop = false,
                    reason = "Automated screen actions are blocked inside payment/banking apps."
                )
            }
            if (isPermissionOrUninstallContext(context)) {
                return SafetyDecision(
                    tier = SafetyTier.RED_PROTECTED,
                    allowed = false,
                    requiresConfirmation = false,
                    hardStop = false,
                    reason = "Automated screen actions are blocked on permission, security, or uninstall screens."
                )
            }
        }

        if (pattern.isSensitiveDataCopy) {
            val hardReason = isHardStopContext(context)
            if (hardReason != null) {
                return SafetyDecision(
                    tier = SafetyTier.HARD_BLOCKED,
                    allowed = false,
                    requiresConfirmation = false,
                    hardStop = true,
                    reason = hardReason
                )
            }
            if (isProtectedApp(context.foregroundPackage, context.foregroundLabel) ||
                isPermissionOrUninstallContext(context)
            ) {
                return SafetyDecision(
                    tier = SafetyTier.RED_PROTECTED,
                    allowed = false,
                    requiresConfirmation = false,
                    hardStop = false,
                    reason = "Screen copying is blocked inside banking, UPI, payment, or sensitive screens."
                )
            }
        }

        return when (pattern.baseSafety) {
            SafetyTier.HARD_BLOCKED -> SafetyDecision(
                tier = SafetyTier.HARD_BLOCKED,
                allowed = false,
                requiresConfirmation = false,
                hardStop = true,
                reason = "This action is permanently blocked for your safety."
            )
            SafetyTier.RED_PROTECTED -> SafetyDecision(
                tier = SafetyTier.RED_PROTECTED,
                allowed = false,
                requiresConfirmation = false,
                hardStop = false,
                reason = "This action is protected and cannot run automatically."
            )
            SafetyTier.YELLOW_CONFIRM -> SafetyDecision(
                tier = SafetyTier.YELLOW_CONFIRM,
                allowed = true,
                requiresConfirmation = true,
                hardStop = false,
                reason = "Tap to confirm before running \"${pattern.label}\"."
            )
            SafetyTier.GREEN_AUTO -> SafetyDecision(
                tier = SafetyTier.GREEN_AUTO,
                allowed = true,
                requiresConfirmation = false,
                hardStop = false,
                reason = ""
            )
        }
    }
}
