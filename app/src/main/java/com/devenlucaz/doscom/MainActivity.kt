package com.devenlucaz.doscom

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.devenlucaz.doscom.onboarding.OnboardingActivity
import com.devenlucaz.doscom.service.CompanionOverlayService
import com.devenlucaz.doscom.service.ServiceManager
import com.devenlucaz.doscom.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var settingsRepo: com.devenlucaz.doscom.data.SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        lifecycleScope.launch {
            if (!settingsRepo.onboardingComplete.first()) {
                startActivity(Intent(this@MainActivity, OnboardingActivity::class.java))
                finish()
                return@launch
            }

            try {
                ServiceManager.startOverlayService(this@MainActivity)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val layout = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(64, 64, 64, 64)
            }

            val statusText = TextView(this@MainActivity).apply {
                text = "DosCom is currently running.\n\nUse the overlay to interact with your companion!"
                textSize = 18f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 64)
            }
            layout.addView(statusText)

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

            setContentView(layout)
        }
    }
}
