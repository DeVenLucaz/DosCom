package com.devenlucaz.doscom

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.devenlucaz.doscom.onboarding.OnboardingActivity
import com.devenlucaz.doscom.service.ServiceManager
import com.devenlucaz.doscom.settings.SettingsActivity
import com.devenlucaz.doscom.utils.PermissionHelper
import com.devenlucaz.doscom.utils.ScreenshotHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var settingsRepo: com.devenlucaz.doscom.data.SettingsRepository

    private var statusTextView: TextView? = null
    private var usageBtn: Button? = null
    private var captureBtn: Button? = null
    private var accessibilityBtn: Button? = null
    private var appInfoBtn: Button? = null

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenshotHelper.onPermissionResult(result.resultCode, result.data)
            try {
                ServiceManager.refreshOverlayNotification(this)
            } catch (_: Exception) {
            }
            Toast.makeText(this, "Screen Vision enabled for this session!", Toast.LENGTH_SHORT).show()
        }
        refreshPermissionUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            if (!settingsRepo.onboardingComplete.first() || !Settings.canDrawOverlays(this@MainActivity)) {
                startActivity(Intent(this@MainActivity, OnboardingActivity::class.java))
                finish()
                return@launch
            }

            try {
                ServiceManager.startOverlayService(this@MainActivity)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val scroll = ScrollView(this@MainActivity).apply {
                isFillViewport = true
            }
            val layout = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(64, 64, 64, 64)
            }
            scroll.addView(layout)

            statusTextView = TextView(this@MainActivity).apply {
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 48)
            }
            layout.addView(statusTextView)

            captureBtn = Button(this@MainActivity).apply {
                setOnClickListener {
                    val intent = ScreenshotHelper.createScreenCaptureIntent(this@MainActivity)
                    if (intent != null) {
                        screenCaptureLauncher.launch(intent)
                    }
                }
            }
            layout.addView(captureBtn)

            usageBtn = Button(this@MainActivity).apply {
                text = "Allow App Awareness (Usage Access)"
                setOnClickListener {
                    PermissionHelper.openUsageAccessSettings(this@MainActivity)
                }
            }
            layout.addView(usageBtn)

            accessibilityBtn = Button(this@MainActivity).apply {
                text = "Open Accessibility Settings"
                setOnClickListener {
                    PermissionHelper.openAccessibilitySettings(this@MainActivity)
                }
            }
            layout.addView(accessibilityBtn)

            appInfoBtn = Button(this@MainActivity).apply {
                text = "Unlock Restricted Settings (App Info)"
                setOnClickListener {
                    PermissionHelper.openAppInfoSettings(this@MainActivity)
                }
            }
            layout.addView(appInfoBtn)

            val settingsBtn = Button(this@MainActivity).apply {
                text = "Settings"
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                }
            }
            layout.addView(settingsBtn)

            val stopBtn = Button(this@MainActivity).apply {
                text = "Stop DosCom"
                setOnClickListener {
                    ServiceManager.stopOverlayService(this@MainActivity)
                    finish()
                }
            }
            layout.addView(stopBtn)

            setContentView(scroll)
            refreshPermissionUi()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionUi()
    }

    private fun refreshPermissionUi() {
        val status = statusTextView ?: return
        val hasUsage = PermissionHelper.hasUsageAccess(this)
        val hasCapture = ScreenshotHelper.hasPermission()
        val hasA11y = PermissionHelper.isAccessibilityGranted()

        status.text = buildString {
            appendLine("DosCom is running.")
            appendLine()
            appendLine("Overlay: Granted")
            appendLine("App Awareness: ${if (hasUsage) "Granted" else "Not granted (Optional)"}")
            appendLine("Screen Vision OCR: ${if (hasCapture) "Active" else "Tap below to enable"}")
            append("Accessibility Pointing: ${if (hasA11y) "Connected" else "Off (Optional)"}")
        }

        captureBtn?.apply {
            text = if (hasCapture) "Screen Vision Active ✓ (Tap to Refresh)" else "Enable Screen Vision (OCR)"
            isEnabled = true
        }
        usageBtn?.visibility = if (hasUsage) View.GONE else View.VISIBLE
        accessibilityBtn?.visibility = if (hasA11y) View.GONE else View.VISIBLE
        appInfoBtn?.visibility = if (!hasA11y && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }
}
