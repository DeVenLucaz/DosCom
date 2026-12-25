package com.devenlucaz.doscom.systems

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.animation.IdleAnimationEngine
import com.devenlucaz.doscom.brain.PersonalityEvent
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.character.PropType
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class Discovery(val name: String, val emoji: String, val prop: PropType)

object DiscoverySystem {
    val possibleDiscoveries = listOf(
        Discovery("Ancient Fossil", "🦴", PropType.DISCOVERY_FOSSIL),
        Discovery("Pirate Coin", "🪙", PropType.DISCOVERY_COIN),
        Discovery("Strange Rock", "🪨", PropType.DISCOVERY_ROCK),
        Discovery("Mystery Artifact", "🏺", PropType.DISCOVERY_ARTIFACT),
        Discovery("Tiny Bug", "🐛", PropType.DISCOVERY_BUG),
        Discovery("Shiny Gem", "💎", PropType.DISCOVERY_GEM)
    )

    val collection = mutableListOf<Discovery>()
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var initialized = false

    fun warmup(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        scope.launch {
            ensureLoaded(appContext)
        }
    }

    suspend fun ensureLoaded(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val saved = appContext.dataStore.data.first()[SettingsRepository.DISCOVERIES]
        synchronized(collection) {
            if (initialized) return
            if (!saved.isNullOrBlank()) {
                val byName = possibleDiscoveries.associateBy { it.name }
                for (token in saved.split("|")) {
                    byName[token]?.let { collection.add(it) }
                }
            }
            initialized = true
        }
    }

    fun getCollectionSnapshot(): List<Discovery> = synchronized(collection) { collection.toList() }

    fun getCountsByItem(): Map<Discovery, Int> = synchronized(collection) {
        collection.groupingBy { it }.eachCount()
    }

    fun formatCollectionSummary(): String {
        val counts = getCountsByItem()
        if (counts.isEmpty()) {
            return "No treasures found yet!\nDosCom searches with its magnifying glass during idle playtime."
        }
        return buildString {
            for (item in possibleDiscoveries) {
                val n = counts[item] ?: 0
                val status = if (n > 0) "x$n" else "—"
                appendLine("${item.emoji} ${item.name}: $status")
            }
        }.trimEnd()
    }

    fun clear(context: Context) {
        val appContext = context.applicationContext
        synchronized(collection) {
            collection.clear()
            initialized = true
        }
        scope.launch {
            appContext.dataStore.edit { it.remove(SettingsRepository.DISCOVERIES) }
        }
    }

    fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
    }

    fun triggerDiscovery(
        engine: IdleAnimationEngine,
        context: Context? = null,
        onDiscovery: ((Discovery) -> Unit)? = null,
        holdPropForShowAndTell: Boolean = false,
        onUserReaction: (Boolean) -> Unit
    ) {
        handler.removeCallbacksAndMessages(null)
        val discovery = possibleDiscoveries.random()
        synchronized(collection) {
            collection.add(discovery)
        }
        context?.let { ctx ->
            save(ctx)
            PersonalityGrowth.record(PersonalityEvent.DISCOVERY_FOUND, ctx)
        }

        val speed = engine.animSpeedMultiplier.coerceIn(0.25f, 3f)
        fun scaledMs(ms: Long): Long = (ms / speed).toLong().coerceAtLeast(350L)

        engine.targetState.activeProp = PropType.MAGNIFYING_GLASS
        engine.targetState.bodyRotationY = -20f
        engine.targetState.animationName = "PickUp"
        engine.targetState.animationPlayOnce = true // 1.300s in DosCom.glb

        handler.postDelayed({
            engine.targetState.activeProp = discovery.prop
            engine.targetState.bodyRotationY = 0f
            engine.targetState.antennaGlow = 1.45f
            engine.targetState.animationName = "Cheering"
            engine.targetState.animationPlayOnce = true // 1.667s
            onDiscovery?.invoke(discovery)
            handler.postDelayed({
                if (!holdPropForShowAndTell) {
                    engine.targetState.activeProp = PropType.NONE
                }
                engine.targetState.antennaGlow = 1f
                engine.targetState.animationName = "Idle_A"
                engine.targetState.animationPlayOnce = false
                onUserReaction(true)
            }, scaledMs(1850L))
        }, scaledMs(1350L))
    }

    private fun save(context: Context) {
        val appContext = context.applicationContext
        val serialized = synchronized(collection) {
            collection.joinToString("|") { it.name }
        }
        scope.launch {
            appContext.dataStore.edit { it[SettingsRepository.DISCOVERIES] = serialized }
        }
    }
}
