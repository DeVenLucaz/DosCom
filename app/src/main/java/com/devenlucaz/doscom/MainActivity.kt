package com.devenlucaz.doscom

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.devenlucaz.doscom.character.CompanionRenderer
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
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

    private var previewRenderer: CompanionRenderer? = null
    private var modeChipView: TextView? = null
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

            setContentView(R.layout.activity_main)

            val previewContainer = findViewById<FrameLayout>(R.id.mainPreviewContainer)
            modeChipView = findViewById(R.id.tvMainModeChip)
            statusTextView = findViewById(R.id.tvMainStatus)
            captureBtn = findViewById(R.id.btnMainCapture)
            usageBtn = findViewById(R.id.btnMainUsage)
            accessibilityBtn = findViewById(R.id.btnMainAccessibility)
            appInfoBtn = findViewById(R.id.btnMainAppInfo)
            val settingsBtn = findViewById<Button>(R.id.btnMainSettings)
            val stopBtn = findViewById<Button>(R.id.btnMainStop)

            previewRenderer = CompanionRenderer(this@MainActivity).apply {
                renderMode = CompanionRenderer.RenderMode.SPRITE_2D
                antennaColor = Color.parseColor("#00E5FF")
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
            previewContainer.addView(previewRenderer)

            captureBtn?.setOnClickListener {
                val intent = ScreenshotHelper.createScreenCaptureIntent(this@MainActivity)
                if (intent != null) {
                    screenCaptureLauncher.launch(intent)
                }
            }

            usageBtn?.setOnClickListener {
                PermissionHelper.openUsageAccessSettings(this@MainActivity)
            }

            accessibilityBtn?.setOnClickListener {
                PermissionHelper.openAccessibilitySettings(this@MainActivity)
            }

            appInfoBtn?.setOnClickListener {
                PermissionHelper.openAppInfoSettings(this@MainActivity)
            }

            settingsBtn.setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }

            stopBtn.setOnClickListener {
                ServiceManager.stopOverlayService(this@MainActivity)
                finish()
            }

            refreshPermissionUi()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionUi()
    }

    override fun onDestroy() {
        super.onDestroy()
        previewRenderer?.release()
        previewRenderer = null
    }

    private fun refreshPermissionUi() {
        val status = statusTextView ?: return
        val mode = ModeManager.getMode(this)
        val hasUsage = PermissionHelper.hasUsageAccess(this)
        val hasCapture = ScreenshotHelper.hasPermission()
        val hasA11y = PermissionHelper.isAccessibilityGranted()

        val modeColor = when (mode) {
            CompanionMode.ALIVE -> Color.parseColor("#00FFFF")
            CompanionMode.AWAKE -> Color.parseColor("#00B4FF")
            CompanionMode.AWARE -> Color.parseColor("#00FF88")
        }
        previewRenderer?.antennaColor = modeColor
        modeChipView?.apply {
            text = when (mode) {
                CompanionMode.ALIVE -> "ONLINE · ALIVE MODE"
                CompanionMode.AWAKE -> "ONLINE · AWAKE MODE"
                CompanionMode.AWARE -> "ONLINE · AWARE MODE"
            }
            setTextColor(modeColor)
        }

        status.text = buildString {
            appendLine("✓  Overlay Floating Window: Active")
            appendLine("${if (hasUsage) "✓" else "○"}  App Awareness (Usage): ${if (hasUsage) "Granted" else "Not granted (Optional)"}")
            appendLine("${if (hasCapture) "✓" else "○"}  Screen Vision (OCR): ${if (hasCapture) "Active this session" else "Tap below to enable"}")
            append("${if (hasA11y) "✓" else "○"}  Accessibility Pointing: ${if (hasA11y) "Connected" else "Off (Optional)"}")
        }

        captureBtn?.apply {
            text = if (hasCapture) "Screen Vision Active ✓ (Tap to Refresh)" else "Enable Screen Vision (OCR)"
            setBackgroundResource(if (hasCapture) R.drawable.btn_cosmic_granted else R.drawable.btn_cosmic_primary)
            setTextColor(if (hasCapture) Color.parseColor("#6EFFB8") else Color.WHITE)
            backgroundTintList = null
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
