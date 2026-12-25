package com.devenlucaz.doscom.vernux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionSafetyShieldTest {

    private val scrollDown = DosComIntentCatalog.findById("screen_scroll_down")!!
    private val copyOtp = DosComIntentCatalog.findById("tool_copy_otp")!!
    private val torchOn = DosComIntentCatalog.findById("tool_torch_on")!!
    private val openApp = DosComIntentCatalog.findById("tool_open_app")!!

    @Test
    fun greenAutoAndYellowConfirmBehaveCorrectly() {
        val torchDecision = ActionSafetyShield.evaluate(torchOn, ActionContext())
        assertEquals(SafetyTier.GREEN_AUTO, torchDecision.tier)
        assertTrue(torchDecision.allowed)
        assertFalse(torchDecision.requiresConfirmation)

        val openDecision = ActionSafetyShield.evaluate(openApp, ActionContext())
        assertEquals(SafetyTier.YELLOW_CONFIRM, openDecision.tier)
        assertTrue(openDecision.allowed)
        assertTrue(openDecision.requiresConfirmation)
    }

    @Test
    fun blocksAutomatedScreenClicksInsideBankingAndUpiApps() {
        val gpay = ActionContext(foregroundPackage = "com.google.android.apps.nbu.paisa.user", foregroundLabel = "GPay")
        val d1 = ActionSafetyShield.evaluate(scrollDown, gpay)
        assertEquals(SafetyTier.RED_PROTECTED, d1.tier)
        assertFalse(d1.allowed)

        val phonepe = ActionContext(foregroundPackage = "com.phonepe.app", foregroundLabel = "PhonePe")
        assertFalse(ActionSafetyShield.evaluate(scrollDown, phonepe).allowed)
        assertFalse(ActionSafetyShield.evaluate(copyOtp, phonepe).allowed)

        val hdfc = ActionContext(foregroundPackage = "com.snapwork.hdfc", foregroundLabel = "HDFC Bank")
        assertFalse(ActionSafetyShield.evaluate(scrollDown, hdfc).allowed)
    }

    @Test
    fun blocksPermissionDialogsAndUninstallScreens() {
        val permCtx = ActionContext(foregroundPackage = "com.google.android.permissioncontroller")
        val d1 = ActionSafetyShield.evaluate(scrollDown, permCtx)
        assertEquals(SafetyTier.RED_PROTECTED, d1.tier)
        assertFalse(d1.allowed)

        val uninstallCtx = ActionContext(foregroundPackage = "com.android.settings", visibleTextSnippet = "Do you want to uninstall this app?")
        val d2 = ActionSafetyShield.evaluate(scrollDown, uninstallCtx)
        assertEquals(SafetyTier.RED_PROTECTED, d2.tier)
        assertFalse(d2.allowed)
    }

    @Test
    fun hardBlocksPasswordFieldsLockScreenAndPaymentSubmission() {
        val pwd = ActionContext(isPasswordFieldFocused = true)
        val d1 = ActionSafetyShield.evaluate(scrollDown, pwd)
        assertEquals(SafetyTier.HARD_BLOCKED, d1.tier)
        assertTrue(d1.hardStop)
        assertFalse(d1.allowed)

        val lock = ActionContext(isLockScreenActive = true)
        val d2 = ActionSafetyShield.evaluate(copyOtp, lock)
        assertEquals(SafetyTier.HARD_BLOCKED, d2.tier)
        assertTrue(d2.hardStop)

        val payPrompt = ActionContext(visibleTextSnippet = "Enter UPI PIN to Confirm Payment")
        val d3 = ActionSafetyShield.evaluate(scrollDown, payPrompt)
        assertEquals(SafetyTier.HARD_BLOCKED, d3.tier)
        assertTrue(d3.hardStop)
    }

    @Test
    fun avoidsFalsePositivesOnRegularAppsWithShortSubstrings() {
        assertFalse(ActionSafetyShield.isProtectedApp("com.nickelodeon.spongebob", "SpongeBob"))
        assertFalse(ActionSafetyShield.isProtectedApp("com.incredible.notes", "Incredible Notes"))
        assertFalse(ActionSafetyShield.isProtectedApp("com.android.display", "Display"))
        assertTrue(ActionSafetyShield.isProtectedApp("com.sbi.lotusintouch", "YONO SBI"))
        assertTrue(ActionSafetyShield.isProtectedApp("com.dreamplug.androidapp", "CRED"))
    }

    @Test
    fun blocksSensitiveCopyFromOcrSnippetEvenWithoutUsageAccessPackage() {
        val gpayOcr = ActionContext(foregroundPackage = "", visibleTextSnippet = "GPay · Enter UPI PIN to check bank balance")
        val copyOtpDecision = ActionSafetyShield.evaluate(copyOtp, gpayOcr)
        assertFalse(copyOtpDecision.allowed)
        assertEquals(SafetyTier.HARD_BLOCKED, copyOtpDecision.tier)

        val phonePeOcr = ActionContext(foregroundPackage = "", visibleTextSnippet = "PhonePe · Link Bank Account · Net Banking")
        val copyScreen = DosComIntentCatalog.findById("tool_copy_screen")!!
        val phonePeDecision = ActionSafetyShield.evaluate(copyScreen, phonePeOcr)
        assertFalse(phonePeDecision.allowed)
        assertEquals(SafetyTier.RED_PROTECTED, phonePeDecision.tier)
    }
}
