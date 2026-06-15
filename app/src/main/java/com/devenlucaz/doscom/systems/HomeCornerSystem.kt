package com.devenlucaz.doscom.systems

import android.content.Context
import android.graphics.PointF
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.devenlucaz.doscom.data.dataStore

object HomeCornerSystem {
    private var homeCorner: PointF? = null
    
    fun recordIdlePosition(context: Context, x: Int, y: Int) {
        val prefKey = intPreferencesKey("pos_${x / 100}_${y / 100}")
        val count = runBlocking { context.dataStore.data.first()[prefKey] ?: 0 }
        GlobalScope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[prefKey] = count + 1 }
        }
        
        if (count > 50) {
            homeCorner = PointF(x.toFloat(), y.toFloat())
        }
    }
    
    fun getHomeCorner(): PointF? {
        return homeCorner
    }
    
    fun isAtHome(x: Float, y: Float): Boolean {
        val home = homeCorner ?: return false
        val dx = x - home.x
        val dy = y - home.y
        return Math.sqrt((dx*dx + dy*dy).toDouble()) < 150.0
    }
}
