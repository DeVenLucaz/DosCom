package com.devenlucaz.doscom.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

import com.devenlucaz.doscom.character.CompanionRenderer
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.service.DosComAccessibilityService
import com.devenlucaz.doscom.service.ServiceManager
import com.devenlucaz.doscom.utils.BatteryOptimizationHelper
import com.devenlucaz.doscom.utils.PermissionHelper

import java.time.LocalDate
import javax.inject.Inject
import com.devenlucaz.doscom.data.SettingsRepository
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.devenlucaz.doscom.data.dataStore
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class OnboardingActivity : AppCompatActivity() {
    @Inject lateinit var settingsRepo: SettingsRepository

    private var currentStep = 1
    private val AUDIO_PERMISSION_REQUEST = 1002
    private val NOTIF_PERMISSION_REQUEST = 1003
    private val handler = Handler(Looper.getMainLooper())
    private var pollRunnable: Runnable? = null
    private var activeRenderer: CompanionRenderer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showStep(currentStep)
    }

    override fun onDestroy() {
        super.onDestroy()
        pollRunnable?.let { handler.removeCallbacks(it) }
        activeRenderer?.release()
        activeRenderer = null
    }

    override fun onResume() {
        super.onResume()
        if (currentStep == 3 && Settings.canDrawOverlays(this)) {
            nextStep()
        } else if (currentStep == 4) {
            showStep(4)
        } else if (currentStep == 5 && DosComAccessibilityService.isConnected()) {
            nextStep()
        }
    }

    private fun showStep(step: Int) {
        pollRunnable?.let { handler.removeCallbacks(it) }
        activeRenderer?.release()
        activeRenderer = null
        val density = resources.displayMetrics.density
        val dp = { value: Int -> (value * density).toInt() }

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0A0F"))
            isFillViewport = true
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(64), dp(32), dp(32))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scrollView.addView(layout)

        when (step) {
            1 -> buildStep1(layout, dp)
            2 -> buildStep2(layout, dp)
            3 -> buildStep3(layout, dp)
            4 -> {
                val mode = ModeManager.getMode(this)
                if (mode == CompanionMode.AWAKE || mode == CompanionMode.AWARE) {
                    buildStep4(layout, dp)
                } else {
                    nextStep()
                    return
                }
            }
            5 -> {
                if (ModeManager.getMode(this) == CompanionMode.AWARE) {
                    buildStep5(layout, dp)
                } else {
                    nextStep()
                    return
                }
            }
            6 -> {
                val mode = ModeManager.getMode(this)
                if (mode == CompanionMode.AWAKE || mode == CompanionMode.AWARE) {
                    buildStep6(layout, dp)
                } else {
                    nextStep()
                    return
                }
            }
            7 -> buildStep7(layout, dp)
            8 -> buildStep8(layout, dp)
            9 -> buildStep9(layout, dp)
        }

        setContentView(scrollView)
    }

    private fun buildStep1(layout: LinearLayout, dp: (Int) -> Int) {
        val renderer = CompanionRenderer(this).apply {
            renderMode = CompanionRenderer.RenderMode.SPRITE_2D
            antennaColor = Color.parseColor("#00FFFF")
            layoutParams = LinearLayout.LayoutParams(dp(100), dp(100)).apply {
                bottomMargin = dp(32)
            }
        }
        activeRenderer = renderer
        layout.addView(renderer)

        val title = TextView(this).apply {
            text = "hi."
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        layout.addView(title)

        val subtitle = TextView(this).apply {
            text = "I live on your phone."
            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(48))
        }
        layout.addView(subtitle)

        val nextBtn = Button(this).apply {
            text = "Next \u2192"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { nextStep() }
        }
        layout.addView(nextBtn)
    }

    private fun buildStep2(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "Choose Mode"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        }
        val sub1 = TextView(this).apply {
            text = "You can change this anytime."
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, dp(4))
        }
        val sub2 = TextView(this).apply {
            text = "Double tap me to switch."
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, dp(24))
        }
        layout.addView(title)
        layout.addView(sub1)
        layout.addView(sub2)

        val modes = listOf(
            Triple(CompanionMode.ALIVE, "🐾 ALIVE", "Light 2D eco companion."),
            Triple(CompanionMode.AWAKE, "💬 AWAKE", "2D pet that chats & reacts."),
            Triple(CompanionMode.AWARE, "🧠 AWARE", "Full 3D + sees your screen.")
        )

        for ((mode, name, desc) in modes) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1A1A2E"))
                    cornerRadius = dp(16).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(16) }
                
                setOnClickListener {
                    ModeManager.setMode(this@OnboardingActivity, mode)
                    nextStep()
                }
            }
            
            val mTitle = TextView(this).apply {
                text = name
                setTextColor(Color.WHITE)
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
            }
            val mDesc = TextView(this).apply {
                text = desc
                setTextColor(Color.LTGRAY)
            }
            card.addView(mTitle)
            card.addView(mDesc)
            layout.addView(card)
        }
    }

    private fun buildStep3(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "Overlay Permission"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        val sub = TextView(this).apply {
            text = "I need to float on your screen"
            setTextColor(Color.LTGRAY)
            textSize = 18f
            setPadding(0, 0, 0, dp(32))
        }
        layout.addView(title)
        layout.addView(sub)

        val btn = Button(this).apply {
            text = "Let me in"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                }
            }
        }
        layout.addView(btn)

        pollRunnable = object : Runnable {
            override fun run() {
                if (Settings.canDrawOverlays(this@OnboardingActivity)) {
                    nextStep()
                } else {
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.postDelayed(pollRunnable!!, 500)
    }

    private fun buildStep4(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "App Awareness"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        val sub1 = TextView(this).apply {
            text = "I think completely offline. Granting Usage Access lets me react to apps you open (music, games, camera) — works even on direct APK installs."
            setTextColor(Color.LTGRAY)
            textSize = 15f
            setPadding(0, 0, 0, dp(24))
        }
        layout.addView(title)
        layout.addView(sub1)

        val hasUsage = PermissionHelper.hasUsageAccess(this)
        val usageBtn = Button(this).apply {
            text = if (hasUsage) "Usage Access Granted ✓" else "Allow Usage Access"
            isEnabled = !hasUsage
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (hasUsage) "#2E7D32" else "#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener {
                PermissionHelper.openUsageAccessSettings(this@OnboardingActivity)
            }
        }
        layout.addView(usageBtn)

        val btn = Button(this).apply {
            text = if (hasUsage) "Next \u2192" else "Skip / Next \u2192"
            setTextColor(Color.LTGRAY)
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                nextStep()
            }
        }
        layout.addView(btn)
    }

    private fun buildStep5(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "Accessibility (Optional)"
            textSize = 26f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        layout.addView(title)

        val lines = listOf(
            "Lets me read on-screen UI labels and point directly at buttons.",
            "Everything stays 100% on your device."
        )
        for (line in lines) {
            layout.addView(TextView(this).apply {
                text = line
                setTextColor(Color.LTGRAY)
                setPadding(0, 0, 0, dp(8))
            })
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val guideCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1A1A2E"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(2, Color.parseColor("#FFCA28"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12) }
            }
            guideCard.addView(TextView(this).apply {
                text = "Blocked as \"Restricted setting\" (even via Obtainium)?"
                setTextColor(Color.parseColor("#FFCA28"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, 0, dp(6))
            })
            guideCard.addView(TextView(this).apply {
                text = "1. Tap Open Accessibility → Downloaded apps → DosCom once first (same for Notification Peeks later)\n2. Tap Open App Info → tap ⋮ (top-right) → Allow restricted settings — unlocking once unlocks BOTH Accessibility & Notification Peeks\n3. On ColorOS / OPPO where ⋮ doesn't show or after manual APK installs: turn on Shizuku inside Obtainium (then reinstall DosCom), or install via ADB (`adb install -r`) — or simply skip and use Screen Vision (OCR)!"
                setTextColor(Color.LTGRAY)
                textSize = 13f
            })
            layout.addView(guideCard)
        }

        if (Build.MANUFACTURER.equals("OPPO", true) || Build.MANUFACTURER.equals("OnePlus", true)) {
            layout.addView(TextView(this).apply {
                text = "ColorOS / OxygenOS: check Special Access \u2192 Accessibility if toggled off."
                setTextColor(Color.parseColor("#FFCA28"))
                textSize = 13f
                setPadding(0, dp(12), 0, 0)
            })
        }

        val btn = Button(this).apply {
            text = "Open Accessibility Settings"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(20) }
            setOnClickListener {
                PermissionHelper.openAccessibilitySettings(this@OnboardingActivity)
            }
        }
        layout.addView(btn)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val appInfoBtn = Button(this).apply {
                text = "Open App Info (Allow Restricted)"
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A2A3E"))
                    cornerRadius = dp(12).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
                setOnClickListener {
                    PermissionHelper.openAppInfoSettings(this@OnboardingActivity)
                }
            }
            layout.addView(appInfoBtn)
        }

        val skipBtn = Button(this).apply {
            text = "Skip (Use Screen Vision / AWAKE)"
            setTextColor(Color.LTGRAY)
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnClickListener {
                nextStep()
            }
        }
        layout.addView(skipBtn)

        pollRunnable = object : Runnable {
            override fun run() {
                if (DosComAccessibilityService.isConnected()) {
                    nextStep()
                } else {
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.postDelayed(pollRunnable!!, 500)
    }

    private fun buildStep6(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "Microphone"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        val sub = TextView(this).apply {
            text = "Want to talk to me?"
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, dp(32))
        }
        layout.addView(title)
        layout.addView(sub)

        val btn = Button(this).apply {
            text = "Allow Audio"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener {
                ActivityCompat.requestPermissions(this@OnboardingActivity, arrayOf(Manifest.permission.RECORD_AUDIO), AUDIO_PERMISSION_REQUEST)
            }
        }
        layout.addView(btn)

        val skip = Button(this).apply {
            text = "Skip"
            setTextColor(Color.LTGRAY)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { nextStep() }
        }
        layout.addView(skip)
    }

    private fun buildStep7(layout: LinearLayout, dp: (Int) -> Int) {
        val title = TextView(this).apply {
            text = "Battery"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        val sub = TextView(this).apply {
            text = "Stay with me."
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, dp(16))
        }
        layout.addView(title)
        layout.addView(sub)

        if (Build.MANUFACTURER.equals("OPPO", true) || Build.MANUFACTURER.equals("OnePlus", true)) {
            val colorOs = TextView(this).apply {
                text = "ColorOS / OxygenOS users: Please also allow Auto-Launch in your battery settings."
                setTextColor(Color.parseColor("#FFCA28"))
                setPadding(0, 0, 0, dp(16))
            }
            layout.addView(colorOs)
        }

        val btn = Button(this).apply {
            text = "Disable Battery Optimization"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6200EE"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                BatteryOptimizationHelper.requestBatteryExemption(this@OnboardingActivity)
                handler.postDelayed({ nextStep() }, 1500)
            }
        }
        layout.addView(btn)
        
        val nextBtn = Button(this).apply {
            text = "Next \u2192"
            setTextColor(Color.LTGRAY)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { nextStep() }
        }
        layout.addView(nextBtn)
    }

    private fun buildStep8(layout: LinearLayout, dp: (Int) -> Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            
            val title = TextView(this).apply {
                text = "Notifications"
                textSize = 28f
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, 0, dp(16))
            }
            val sub = TextView(this).apply {
                text = "Ghost Mode needs notification permission to whisper to you from the background."
                setTextColor(Color.LTGRAY)
                setPadding(0, 0, 0, dp(32))
            }
            layout.addView(title)
            layout.addView(sub)

            val btn = Button(this).apply {
                text = "Allow"
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#6200EE"))
                    cornerRadius = dp(12).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    ActivityCompat.requestPermissions(
                        this@OnboardingActivity,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        NOTIF_PERMISSION_REQUEST
                    )
                }
            }
            layout.addView(btn)

            val skip = Button(this).apply {
                text = "Skip"
                setTextColor(Color.LTGRAY)
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { nextStep() }
            }
            layout.addView(skip)
        } else {
            nextStep()
        }
    }

    private fun buildStep9(layout: LinearLayout, dp: (Int) -> Int) {
        val mode = ModeManager.getMode(this)
        val renderer = CompanionRenderer(this).apply {
            renderMode = if (mode == CompanionMode.AWARE) CompanionRenderer.RenderMode.MODEL_3D else CompanionRenderer.RenderMode.SPRITE_2D
            antennaColor = when (mode) {
                CompanionMode.ALIVE -> Color.WHITE
                CompanionMode.AWAKE -> Color.parseColor("#00B4FF")
                CompanionMode.AWARE -> Color.parseColor("#00FF88")
            }
            layoutParams = LinearLayout.LayoutParams(dp(100), dp(100)).apply {
                bottomMargin = dp(32)
            }
        }
        activeRenderer = renderer
        layout.addView(renderer)
        val msg = when (mode) {
            CompanionMode.ALIVE -> "I'm home. \uD83D\uDC3E"
            CompanionMode.AWAKE -> "ready to chat \uD83D\uDCAC"
            CompanionMode.AWARE -> "I've got your back \uD83E\uDDE0" 
        }

        val bubble = TextView(this).apply {
            text = msg
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        }
        layout.addView(bubble)

        val tips = TextView(this).apply {
            text = "Quick gestures:\n• Tap to wave · Double-tap to switch mode · Triple-tap for Settings\n• Long-press to chat or react · Rub my head for headpats\n• Open Settings → \"What Can I Tell DosCom?\" for offline commands & backups"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(36))
        }
        layout.addView(tips)

        val btn = Button(this).apply {
            text = "Finish"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4CAF50"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                isEnabled = false
                lifecycleScope.launch {
                    settingsRepo.setOnboardingComplete(true)
                    settingsRepo.ensureInstallDate(LocalDate.now().toString())
                    ServiceManager.startOverlayService(this@OnboardingActivity)
                    finish()
                }
            }
        }
        layout.addView(btn)
    }

    private fun nextStep() {
        currentStep++
        if (currentStep > 9) {
            finish()
        } else {
            showStep(currentStep)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AUDIO_PERMISSION_REQUEST || requestCode == NOTIF_PERMISSION_REQUEST) {
            nextStep()
        }
    }
}
