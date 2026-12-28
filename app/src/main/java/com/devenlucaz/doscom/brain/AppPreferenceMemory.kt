// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN v3.2.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.brain

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import com.devenlucaz.doscom.events.AppCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent per-app-category habit memory.
 * Learns which apps prefer quiet tucked behavior, which routines thrive, and favorite ToyBox props.
 */
object AppPreferenceMemory {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class CategoryStats(
        var positiveScore: Float = 0f,
        var negativeScore: Float = 0f,
        var quietStrikes: Int = 0,
        var explicitQuiet: Boolean = false,
        var ghostPrefCount: Int = 0,
        val toyScores: FloatArray = FloatArray(6)
    )

    private val statsByCategory = ConcurrentHashMap<String, CategoryStats>()

    @Volatile
    private var initialized = false

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch { ensureLoaded(appContext) }
    }

    suspend fun ensureLoaded(context: Context) {
        if (initialized) return
        val raw = context.applicationContext.dataStore.data.first()[SettingsRepository.APP_PREFERENCES]
        synchronized(this) {
            if (initialized) return
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val root = JSONObject(raw)
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val obj = root.getJSONObject(key)
                        val toys = FloatArray(6)
                        val arr = obj.optJSONArray("toys")
                        if (arr != null) {
                            for (i in 0 until minOf(6, arr.length())) {
                                toys[i] = arr.optDouble(i, 0.0).toFloat()
                            }
                        }
                        statsByCategory[key] = CategoryStats(
                            positiveScore = obj.optDouble("pos", 0.0).toFloat(),
                            negativeScore = obj.optDouble("neg", 0.0).toFloat(),
                            quietStrikes = obj.optInt("quiet", 0),
                            explicitQuiet = obj.optBoolean("explicit", false),
                            ghostPrefCount = obj.optInt("ghostPref", 0),
                            toyScores = toys
                        )
                    }
                }
            }
            initialized = true
        }
    }

    private fun entry(category: AppCategory): CategoryStats =
        statsByCategory.getOrPut(category.name) { CategoryStats() }

    fun recordOutcome(context: Context, category: AppCategory, toyIdx: Int = -1, reward: Float) {
        synchronized(this) {
            val st = entry(category)
            if (reward >= 0f) {
                st.positiveScore = (st.positiveScore + reward).coerceAtMost(50f)
                if (reward >= 0.4f && st.quietStrikes > 0) {
                    st.quietStrikes = (st.quietStrikes - 1).coerceAtLeast(0)
                }
            } else {
                st.negativeScore = (st.negativeScore - reward).coerceAtMost(50f)
                st.quietStrikes = (st.quietStrikes + 1).coerceAtMost(10)
            }
            if (toyIdx in 0..5) {
                st.toyScores[toyIdx] = (st.toyScores[toyIdx] + reward).coerceIn(-5f, 10f)
            }
        }
        save(context)
    }

    fun recordShooDismiss(context: Context, category: AppCategory) {
        synchronized(this) {
            val st = entry(category)
            st.negativeScore = (st.negativeScore + 0.6f).coerceAtMost(50f)
            st.quietStrikes = (st.quietStrikes + 1).coerceAtMost(10)
        }
        save(context)
    }

    fun setExplicitQuiet(context: Context, category: AppCategory, quiet: Boolean) {
        synchronized(this) {
            val st = entry(category)
            st.explicitQuiet = quiet
            if (quiet) {
                st.quietStrikes = maxOf(st.quietStrikes, 3)
            } else {
                st.quietStrikes = 0
                st.negativeScore = 0f
            }
        }
        save(context)
    }

    /**
     * Records non-punitive preference when the user activates Ghost / Semi-Ghost inside an app
     * without lowering trust or raising quiet hostility strikes.
     */
    fun recordGhostPreference(context: Context, category: AppCategory) {
        synchronized(this) {
            val st = entry(category)
            st.ghostPrefCount = (st.ghostPrefCount + 1).coerceAtMost(50)
        }
        save(context)
    }

    fun getGhostPreferredCategories(): List<String> = synchronized(this) {
        statsByCategory.entries
            .filter { (_, st) -> st.ghostPrefCount > 0 }
            .sortedByDescending { it.value.ghostPrefCount }
            .map { it.key.lowercase().replaceFirstChar { c -> c.uppercase() } }
    }

    fun getGhostSummary(): String {
        val prefs = getGhostPreferredCategories()
        return if (prefs.isEmpty()) "None noted" else prefs.joinToString(", ")
    }

    fun shouldBeQuiet(category: AppCategory): Boolean = synchronized(this) {
        val st = statsByCategory[category.name] ?: return false
        st.explicitQuiet || (st.quietStrikes >= 2 && st.negativeScore > st.positiveScore * 0.8f)
    }

    fun getBestToyIndex(category: AppCategory): Int = synchronized(this) {
        val st = statsByCategory[category.name] ?: return -1
        var bestIdx = -1
        var bestVal = 0.25f
        for (i in 0 until 6) {
            if (st.toyScores[i] > bestVal) {
                bestVal = st.toyScores[i]
                bestIdx = i
            }
        }
        bestIdx
    }

    fun getQuietAppCategories(): List<String> = synchronized(this) {
        statsByCategory.entries
            .filter { (_, st) -> st.explicitQuiet || (st.quietStrikes >= 2 && st.negativeScore > st.positiveScore * 0.8f) }
            .map { it.key.lowercase().replaceFirstChar { c -> c.uppercase() } }
            .sorted()
    }

    fun getSummary(): String {
        val quiet = getQuietAppCategories()
        return if (quiet.isEmpty()) "None learned yet" else quiet.joinToString(", ")
    }

    fun reset(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            statsByCategory.clear()
            initialized = true
        }
        scope.launch {
            appContext.dataStore.edit { it.remove(SettingsRepository.APP_PREFERENCES) }
        }
    }

    private fun save(context: Context) {
        val appContext = context.applicationContext
        val serialized = synchronized(this) {
            val root = JSONObject()
            for ((key, st) in statsByCategory) {
                val obj = JSONObject()
                obj.put("pos", st.positiveScore.toDouble())
                obj.put("neg", st.negativeScore.toDouble())
                obj.put("quiet", st.quietStrikes)
                obj.put("explicit", st.explicitQuiet)
                obj.put("ghostPref", st.ghostPrefCount)
                val arr = JSONArray()
                for (v in st.toyScores) arr.put(v.toDouble())
                obj.put("toys", arr)
                root.put(key, obj)
            }
            root.toString()
        }
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.APP_PREFERENCES] = serialized }
        }
    }
}
