package com.devenlucaz.doscom.events

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import androidx.localbroadcastmanager.content.LocalBroadcastManager

enum class AppCategory {
    MUSIC, VIDEO, GAMING, CAMERA, MAPS, CALCULATOR, SOCIAL, NEW_INSTALL, OTHER
}

class AppContextWatcher(private val context: Context) {
    @Volatile var lastPackage: String = ""
        private set
    @Volatile var lastAppLabel: String = "your phone"
        private set
    @Volatile private var isRunning = false
    @Volatile private var isPaused = false
    private var watcherThread: Thread? = null
    private val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        watcherThread = Thread {
            while (isRunning) {
                try {
                    if (isPaused) {
                        Thread.sleep(3000)
                        continue
                    }
                    checkApp()
                    Thread.sleep(1500)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Exception) {
                    // UsageStats access may not be granted yet; back off quietly
                    try {
                        Thread.sleep(5000)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }.apply { start() }
    }

    fun stop() {
        isRunning = false
        watcherThread?.interrupt()
        watcherThread = null
    }

    private fun checkApp() {
        val time = System.currentTimeMillis()
        val events = usageStatsManager.queryEvents(time - 1000 * 10, time)
        var currentApp = lastPackage
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                currentApp = event.packageName
            }
        }
        
        if (currentApp != lastPackage && currentApp.isNotEmpty()) {
            lastPackage = currentApp
            lastAppLabel = resolveAppLabel(currentApp)
            val category = categorizeApp(currentApp)
            val intent = Intent("APP_CONTEXT_CHANGED").apply {
                putExtra("category", category.name)
                putExtra("appName", lastAppLabel)
            }
            LocalBroadcastManager.getInstance(context).sendBroadcast(intent)
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
    }

    private fun categorizeApp(pkg: String): AppCategory {
        val lower = pkg.lowercase()
        return when {
            lower.contains("spotify") || lower.contains("music") || lower.contains("ytmusic") -> AppCategory.MUSIC
            lower.contains("youtube") || lower.contains("netflix") || lower.contains("primevideo") ||
                lower.contains("hotstar") || lower.contains("twitch") || lower.contains("vlc") ||
                lower.contains("mxtech") -> AppCategory.VIDEO
            lower.contains("game") || lower.contains("pubg") || lower.contains("freefire") ||
                lower.contains("dts.freefire") || lower.contains("tencent.ig") || lower.contains("genshin") ||
                lower.contains("clash") || lower.contains("roblox") || lower.contains("codm") -> AppCategory.GAMING
            lower.contains("camera") -> AppCategory.CAMERA
            lower.contains("map") || lower.contains("navigation") -> AppCategory.MAPS
            lower.contains("calc") -> AppCategory.CALCULATOR
            lower.contains("instagram") || lower.contains("tiktok") || lower.contains("twitter") ||
                lower.contains("facebook") || lower.contains("whatsapp") || lower.contains("telegram") ||
                lower.contains("discord") || lower.contains("reddit") || lower.contains("snapchat") ||
                lower.contains("messaging") -> AppCategory.SOCIAL
            else -> AppCategory.OTHER
        }
    }
}
