package com.devenlucaz.doscom.systems

import android.content.Context
import android.graphics.PointF
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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

    fun recordIdlePosition(context: Context, x: Int, y: Int) {
        val appContext = context.applicationContext
        val keyName = "pos_${x / 100}_${y / 100}"
        scope.launch {
            val prefKey = intPreferencesKey(keyName)
            val current = counts[keyName] ?: (appContext.dataStore.data.first()[prefKey] ?: 0)
            val next = current + 1
            counts[keyName] = next
            appContext.dataStore.edit { it[prefKey] = next }
            if (next > 50) {
                homeCorner = PointF(x.toFloat(), y.toFloat())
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
}
