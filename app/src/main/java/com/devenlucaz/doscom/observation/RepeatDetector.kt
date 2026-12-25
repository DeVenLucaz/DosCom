package com.devenlucaz.doscom.observation

object RepeatDetector {
    private const val MAX_TRACKED_KEYS = 128
    private const val WINDOW_MS = 60_000L
    private const val COOLDOWN_MS = 5 * 60 * 1000L

    private val eventCounts = HashMap<String, Pair<Int, Long>>()
    private val cooldowns = HashMap<String, Long>()

    @Synchronized
    fun onEvent(pkg: String, viewId: String?, onTrigger: () -> Unit) {
        if (viewId.isNullOrEmpty() || pkg.isEmpty()) return

        val now = System.currentTimeMillis()
        cooldowns.entries.removeIf { it.value <= now }
        val cooldownEnd = cooldowns[pkg] ?: 0L
        if (now < cooldownEnd) return

        if (eventCounts.size >= MAX_TRACKED_KEYS) {
            eventCounts.entries.removeIf { now - it.value.second > WINDOW_MS }
            if (eventCounts.size >= MAX_TRACKED_KEYS) eventCounts.clear()
        }

        val key = "$pkg:$viewId"
        val pair = eventCounts[key] ?: Pair(0, now)
        val count = pair.first
        val firstTime = pair.second

        if (now - firstTime > WINDOW_MS) {
            eventCounts[key] = Pair(1, now)
        } else {
            val newCount = count + 1
            if (newCount >= 3) {
                onTrigger()
                cooldowns[pkg] = now + COOLDOWN_MS
                eventCounts.remove(key)
            } else {
                eventCounts[key] = Pair(newCount, firstTime)
            }
        }
    }
}
