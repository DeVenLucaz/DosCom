// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 100% local learned-vocabulary memory (slang, Hinglish phrasings, nicknames, shortcuts).
 * Entries strengthen when repeatedly confirmed and stay strictly inside private app storage.
 */
class PersonalPhraseMemory(private val maxEntries: Int = 256) {

    data class PhraseEntry(
        val phrase: String,
        val intentId: String,
        val strength: Int = 1,
        val lastUsedMs: Long = System.currentTimeMillis(),
        val defaultParams: Map<String, String> = emptyMap()
    )

    private val lock = Any()
    private val entries = LinkedHashMap<String, PhraseEntry>()

    fun normalizePhrase(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""[^a-z0-9\s]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun recordConfirmedAlias(
        rawPhrase: String,
        intentId: String,
        defaultParams: Map<String, String> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): PhraseEntry? {
        val key = normalizePhrase(rawPhrase)
        if (key.length < 2 || intentId.isBlank()) return null

        return synchronized(lock) {
            val existing = entries[key]
            val updated = if (existing != null && existing.intentId == intentId) {
                existing.copy(
                    strength = (existing.strength + 1).coerceAtMost(50),
                    lastUsedMs = nowMs,
                    defaultParams = if (defaultParams.isNotEmpty()) defaultParams else existing.defaultParams
                )
            } else {
                PhraseEntry(
                    phrase = key,
                    intentId = intentId,
                    strength = 1,
                    lastUsedMs = nowMs,
                    defaultParams = defaultParams
                )
            }
            entries[key] = updated
            pruneIfNeeded()
            updated
        }
    }

    fun lookup(rawPhrase: String): PhraseEntry? {
        val key = normalizePhrase(rawPhrase)
        if (key.isEmpty()) return null
        return synchronized(lock) {
            entries[key]
        }
    }

    fun markUsed(rawPhrase: String, nowMs: Long = System.currentTimeMillis()) {
        val key = normalizePhrase(rawPhrase)
        synchronized(lock) {
            val existing = entries[key] ?: return
            entries[key] = existing.copy(
                strength = (existing.strength + 1).coerceAtMost(50),
                lastUsedMs = nowMs
            )
        }
    }

    fun snapshot(): List<PhraseEntry> = synchronized(lock) {
        entries.values.sortedWith(compareByDescending<PhraseEntry> { it.strength }.thenByDescending { it.lastUsedMs })
    }

    fun size(): Int = synchronized(lock) { entries.size }

    fun getSummary(): String = synchronized(lock) {
        if (entries.isEmpty()) return "0 custom phrases"
        val top = entries.values
            .sortedByDescending { it.strength }
            .take(3)
            .joinToString(", ") { "\"${it.phrase}\"" }
        "${entries.size} custom (${top})"
    }

    fun clear() = synchronized(lock) {
        entries.clear()
    }

    private fun pruneIfNeeded() {
        while (entries.size > maxEntries) {
            val weakest = entries.values.minWithOrNull(
                compareBy<PhraseEntry> { it.strength }.thenBy { it.lastUsedMs }
            ) ?: break
            entries.remove(weakest.phrase)
        }
    }

    fun toJson(): String = synchronized(lock) {
        val root = JSONObject()
        root.put("version", 1)
        val arr = JSONArray()
        for (entry in entries.values) {
            val obj = JSONObject()
            obj.put("phrase", entry.phrase)
            obj.put("intentId", entry.intentId)
            obj.put("strength", entry.strength)
            obj.put("lastUsedMs", entry.lastUsedMs)
            if (entry.defaultParams.isNotEmpty()) {
                val pObj = JSONObject()
                for ((k, v) in entry.defaultParams) pObj.put(k, v)
                obj.put("params", pObj)
            }
            arr.put(obj)
        }
        root.put("entries", arr)
        root.toString()
    }

    fun loadFromJson(rawJson: String): Boolean = synchronized(lock) {
        return try {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("entries") ?: return false
            entries.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val phrase = normalizePhrase(obj.optString("phrase", ""))
                val intentId = obj.optString("intentId", "").trim()
                if (phrase.length < 2 || intentId.isBlank()) continue
                val params = mutableMapOf<String, String>()
                val pObj = obj.optJSONObject("params")
                if (pObj != null) {
                    val keys = pObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        params[k] = pObj.optString(k, "")
                    }
                }
                entries[phrase] = PhraseEntry(
                    phrase = phrase,
                    intentId = intentId,
                    strength = obj.optInt("strength", 1).coerceIn(1, 50),
                    lastUsedMs = obj.optLong("lastUsedMs", 0L),
                    defaultParams = params
                )
            }
            pruneIfNeeded()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveToFile(file: File): Boolean {
        return try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(toJson())
            if (!tmp.renameTo(file)) {
                file.writeText(toJson())
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadFromFile(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            loadFromJson(file.readText())
        } catch (_: Exception) {
            false
        }
    }
}
