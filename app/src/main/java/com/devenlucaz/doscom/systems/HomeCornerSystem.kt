package com.devenlucaz.doscom.systems

import android.content.Context
import android.graphics.PointF
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import com.devenlucaz.doscom.utils.ScreenMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

object HomeCornerSystem {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    @Volatile
    private var cornerFracX: Float? = null

    @Volatile
    private var cornerFracY: Float? = null

    @Volatile
    private var bestBucketCount = 0

    @Volatile
    private var initialized = false

    fun toNormalizedFraction(posPx: Int, extentPx: Int): Float {
        val safeExtent = extentPx.coerceAtLeast(1).toFloat()
        return (posPx / safeExtent).coerceIn(0f, 1f)
    }

    fun toBucketKey(fracX: Float, fracY: Float): String {
        val bx = (fracX.coerceIn(0f, 0.999f) * 10).toInt().coerceIn(0, 9)
        val by = (fracY.coerceIn(0f, 0.999f) * 10).toInt().coerceIn(0, 9)
        return "pos_${bx}_${by}"
    }

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch { ensureLoaded(appContext) }
    }

    suspend fun ensureLoaded(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val prefs = appContext.dataStore.data.first()
        synchronized(this) {
            if (initialized) return
            val pctX = prefs[SettingsRepository.HOME_CORNER_PCT_X]
            val pctY = prefs[SettingsRepository.HOME_CORNER_PCT_Y]
            if (pctX != null && pctY != null) {
                cornerFracX = pctX.coerceIn(0f, 1f)
                cornerFracY = pctY.coerceIn(0f, 1f)
                bestBucketCount = 12
            } else {
                // Migrate legacy raw-pixel favorite corner to resolution/orientation-independent fraction
                val hx = prefs[SettingsRepository.HOME_CORNER_X]
                val hy = prefs[SettingsRepository.HOME_CORNER_Y]
                if (hx != null && hy != null) {
                    val w = ScreenMetrics.getScreenWidth(appContext)
                    val h = ScreenMetrics.getScreenHeight(appContext)
                    cornerFracX = toNormalizedFraction(hx, w)
                    cornerFracY = toNormalizedFraction(hy, h)
                    bestBucketCount = 12
                }
            }
            initialized = true
        }
    }

    fun recordIdlePosition(context: Context, x: Int, y: Int) {
        val appContext = context.applicationContext
        val screenW = ScreenMetrics.getScreenWidth(appContext)
        val screenH = ScreenMetrics.getScreenHeight(appContext)
        val fracX = toNormalizedFraction(x, screenW)
        val fracY = toNormalizedFraction(y, screenH)
        val keyName = toBucketKey(fracX, fracY)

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
                    cornerFracX = fracX
                    cornerFracY = fracY
                    prefs[SettingsRepository.HOME_CORNER_PCT_X] = fracX
                    prefs[SettingsRepository.HOME_CORNER_PCT_Y] = fracY
                    prefs[SettingsRepository.HOME_CORNER_X] = x
                    prefs[SettingsRepository.HOME_CORNER_Y] = y
                }
            }
        }
    }

    fun hasHomeCorner(): Boolean = cornerFracX != null && cornerFracY != null

    fun getHomeCorner(screenWidth: Int, screenHeight: Int): PointF? {
        val fx = cornerFracX ?: return null
        val fy = cornerFracY ?: return null
        return PointF(fx * screenWidth, fy * screenHeight)
    }

    fun getHomeCorner(context: Context): PointF? =
        getHomeCorner(ScreenMetrics.getScreenWidth(context), ScreenMetrics.getScreenHeight(context))

    fun isAtHome(context: Context, x: Float, y: Float): Boolean {
        val home = getHomeCorner(context) ?: return false
        val dx = x - home.x
        val dy = y - home.y
        return sqrt((dx * dx + dy * dy).toDouble()) < 150.0
    }

    fun getSummary(): String {
        val fx = cornerFracX
        val fy = cornerFracY
        return if (fx == null || fy == null) {
            "Still exploring screen"
        } else {
            "Learned (${(fx * 100).roundToInt()}%, ${(fy * 100).roundToInt()}%)"
        }
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        counts.clear()
        cornerFracX = null
        cornerFracY = null
        bestBucketCount = 0
        initialized = true
        scope.launch {
            appContext.dataStore.edit {
                it.remove(SettingsRepository.HOME_CORNER_PCT_X)
                it.remove(SettingsRepository.HOME_CORNER_PCT_Y)
                it.remove(SettingsRepository.HOME_CORNER_X)
                it.remove(SettingsRepository.HOME_CORNER_Y)
            }
        }
    }
}
