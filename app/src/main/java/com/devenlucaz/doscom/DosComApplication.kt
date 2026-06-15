package com.devenlucaz.doscom

import android.app.Application
import android.content.Context
import android.util.Log

import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

@HiltAndroidApp
class DosComApplication : Application() {
    @Inject lateinit var settingsRepo: com.devenlucaz.doscom.data.SettingsRepository

    override fun onCreate() {
        super.onCreate()
        
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runBlocking {
                settingsRepo.setLastCrash(true)
            }
            defaultHandler?.uncaughtException(thread, e)
        }
    }
}
