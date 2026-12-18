package com.devenlucaz.doscom.systems

import android.content.Context
import android.graphics.PointF
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

object HomeCornerSystem {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val counts = ConcurrentHashMap<String, Int>()

    @Volatile
    private var homeCorner: PointF? = null

    @Volatile
    private var bestBucketCount = 0

    @Volatile
    private var initialized = false

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch { ensureLoaded(appContext) }
    }

    suspend fun ensureLoaded(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.dataStore.data.first()
        synchronized(this) {
            if (initialized) return
            val hx = prefs[SettingsRepository.HOME_CORNER_X]
            val hy = prefs[SettingsRepository.HOME_CORNER_Y]
            if (hx != null && hy != null) {
                homeCorner = PointF(hx.toFloat(), hy.toFloat())
                bestBucketCount = 12
            }
            initialized = true
        }
    }

    fun recordIdlePosition(context: Context, x: Int, y: Int) {
        val appContext = context.applicationContext
        val keyName = "pos_${x / 100}_${y / 100}"
        scope.launch {
            ensureLoaded(appContext)
            val prefKey = intPreferencesKey(keyName)
            val current = counts[keyName] ?: (appContext.dataStore.data.first()[prefKey] ?: 0)
            val next = current + 1
            counts[keyName] = next
            appContext.dataStore.edit { prefs ->
                prefs[prefKey] = next
                if (next >= 8 && next >= bestBucketCount) {
                    bestBucketCount = next
                    homeCorner = PointF(x.toFloat(), y.toFloat())
                    prefs[SettingsRepository.HOME_CORNER_X] = x
                    prefs[SettingsRepository.HOME_CORNER_Y] = y
                }
            }
        }
    }

    fun getHomeCorner(): PointF? = homeCorner

    fun isAtHome(x: Float, y: Float): Boolean {
        val home = homeCorner ?: return false
        val dx = x - home.x
        val dy = y - home.y
        return sqrt((dx * dx + dy * dy).toDouble()) < 150.0
    }

    fun getSummary(): String {
        val corner = homeCorner ?: return "Still exploring screen"
        return "Learned (${corner.x.toInt()}, ${corner.y.toInt()})"
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        counts.clear()
        homeCorner = null
        bestBucketCount = 0
        initialized = true
        scope.launch {
            appContext.dataStore.edit {
                it.remove(SettingsRepository.HOME_CORNER_X)
                it.remove(SettingsRepository.HOME_CORNER_Y)
            }
        }
    }
}
