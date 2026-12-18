package com.devenlucaz.doscom

import android.app.Application
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.mode.TouchModeManager
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.systems.BirthdaySystem
import com.devenlucaz.doscom.systems.DiscoverySystem
import com.devenlucaz.doscom.systems.HomeCornerSystem
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltAndroidApp
class DosComApplication : Application() {
    @Inject lateinit var settingsRepo: SettingsRepository

    override fun onCreate() {
        super.onCreate()

        ModeManager.warmup(this)
        TouchModeManager.warmup(this)
        EmotionalMemory.warmup(this)
        BirthdaySystem.warmup(this)
        DiscoverySystem.warmup(this)
        PersonalityGrowth.warmup(this)
        AppPreferenceMemory.warmup(this)
        HomeCornerSystem.warmup(this)
        BrainManager.initAsync(this)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                runBlocking {
                    withTimeoutOrNull(800L) {
                        settingsRepo.setLastCrash(true)
                    }
                }
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, e)
        }
    }
}
