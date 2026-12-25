package com.devenlucaz.doscom.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.devenlucaz.doscom.BuildConfig
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.systems.DiscoverySystem
import com.devenlucaz.doscom.systems.HomeCornerSystem
import com.devenlucaz.doscom.vernux.VernuxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Local ownership tools: one-tap JSON Export / Import backup containing
 * `brain.json`, learned Vernux vocabulary & style, and safe DataStore preferences
 * (API keys are intentionally excluded so backups stay safe to share/store).
 */
object DosComBackupManager {

    const val BACKUP_FORMAT_VERSION = 1

    data class BackupBundle(
        val version: Int,
        val exportedAtMs: Long,
        val appVersion: String,
        val brainJson: String?,
        val vernuxPhrasesJson: String?,
        val vernuxStyleJson: String?,
        val intPrefs: Map<String, Int>,
        val boolPrefs: Map<String, Boolean>,
        val floatPrefs: Map<String, Float>,
        val longPrefs: Map<String, Long>,
        val stringPrefs: Map<String, String>
    )

    private val SAFE_INT_KEYS = listOf(
        "mascot_scale", "ghost_mode", "anim_speed", "sleep_timer",
        "birthday_month", "birthday_day", "home_corner_x", "home_corner_y"
    )
    private val SAFE_BOOL_KEYS = listOf(
        "passive_observation", "smart_reply_enabled", "caretaker_enabled",
        "haptics_enabled", "chirps_enabled", "props_enabled", "aware_use_3d", "biometric_lock_enabled"
    )
    private val SAFE_FLOAT_KEYS = listOf("sentiment_score", "home_corner_pct_x", "home_corner_pct_y")
    private val SAFE_LONG_KEYS = listOf("last_decay_tick")
    private val SAFE_STRING_KEYS = listOf(
        "companion_mode", "pace_preset", "install_date", "personality_weights",
        "app_preferences", "discoveries", "autonomy_state"
    )

    /**
     * Pure-Kotlin backup serializer (unit-testable on JVM without Android Context).
     */
    fun buildBackupJson(bundle: BackupBundle): String {
        val root = JSONObject()
        root.put("format", "doscom_backup")
        root.put("version", bundle.version)
        root.put("exportedAtMs", bundle.exportedAtMs)
        root.put("appVersion", bundle.appVersion)

        bundle.brainJson?.let { root.put("brain", it) }
        bundle.vernuxPhrasesJson?.let { root.put("vernuxPhrases", it) }
        bundle.vernuxStyleJson?.let { root.put("vernuxStyle", it) }

        val prefsObj = JSONObject()
        val intsObj = JSONObject()
        for ((k, v) in bundle.intPrefs) intsObj.put(k, v)
        val boolsObj = JSONObject()
        for ((k, v) in bundle.boolPrefs) boolsObj.put(k, v)
        val floatsObj = JSONObject()
        for ((k, v) in bundle.floatPrefs) floatsObj.put(k, v.toDouble())
        val longsObj = JSONObject()
        for ((k, v) in bundle.longPrefs) longsObj.put(k, v)
        val stringsObj = JSONObject()
        for ((k, v) in bundle.stringPrefs) {
            // Defense-in-depth: never serialize secret API keys into backups
            if (k.contains("key", ignoreCase = true)) continue
            stringsObj.put(k, v)
        }

        prefsObj.put("ints", intsObj)
        prefsObj.put("bools", boolsObj)
        prefsObj.put("floats", floatsObj)
        prefsObj.put("longs", longsObj)
        prefsObj.put("strings", stringsObj)
        root.put("prefs", prefsObj)
        return root.toString()
    }

    /**
     * Pure-Kotlin backup parser & validator (returns null on invalid/unsupported JSON).
     */
    fun parseAndValidate(rawJson: String): BackupBundle? {
        return try {
            val root = JSONObject(rawJson)
            if (root.optString("format") != "doscom_backup") return null
            val version = root.optInt("version", -1)
            if (version != BACKUP_FORMAT_VERSION) return null

            val prefsObj = root.optJSONObject("prefs")
            val intMap = LinkedHashMap<String, Int>()
            prefsObj?.optJSONObject("ints")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_INT_KEYS) intMap[k] = obj.optInt(k)
                }
            }
            val boolMap = LinkedHashMap<String, Boolean>()
            prefsObj?.optJSONObject("bools")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_BOOL_KEYS) boolMap[k] = obj.optBoolean(k)
                }
            }
            val floatMap = LinkedHashMap<String, Float>()
            prefsObj?.optJSONObject("floats")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_FLOAT_KEYS) floatMap[k] = obj.optDouble(k).toFloat()
                }
            }
            val longMap = LinkedHashMap<String, Long>()
            prefsObj?.optJSONObject("longs")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_LONG_KEYS) longMap[k] = obj.optLong(k)
                }
            }
            val stringMap = LinkedHashMap<String, String>()
            prefsObj?.optJSONObject("strings")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in SAFE_STRING_KEYS) stringMap[k] = obj.optString(k)
                }
            }

            val brainStr = if (root.has("brain")) root.optString("brain").takeIf { it.isNotBlank() } else null
            val phrasesStr = if (root.has("vernuxPhrases")) root.optString("vernuxPhrases").takeIf { it.isNotBlank() } else null
            val styleStr = if (root.has("vernuxStyle")) root.optString("vernuxStyle").takeIf { it.isNotBlank() } else null

            BackupBundle(
                version = version,
                exportedAtMs = root.optLong("exportedAtMs", 0L),
                appVersion = root.optString("appVersion", ""),
                brainJson = brainStr,
                vernuxPhrasesJson = phrasesStr,
                vernuxStyleJson = styleStr,
                intPrefs = intMap,
                boolPrefs = boolMap,
                floatPrefs = floatMap,
                longPrefs = longMap,
                stringPrefs = stringMap
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportToUri(context: Context, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            BrainManager.init(appContext)
            BrainManager.flushNow(appContext)
            VernuxStore.init(appContext)

            val brainFile = File(appContext.filesDir, "brain.json")
            val brainJson = if (brainFile.exists()) brainFile.readText() else null
            val phrasesJson = VernuxStore.phraseMemory.toJson()
            val styleJson = VernuxStore.styleMemory.toJson()

            val prefs = appContext.dataStore.data.first()
            val ints = SAFE_INT_KEYS.mapNotNull { k -> prefs[intPreferencesKey(k)]?.let { k to it } }.toMap()
            val bools = SAFE_BOOL_KEYS.mapNotNull { k -> prefs[booleanPreferencesKey(k)]?.let { k to it } }.toMap()
            val floats = SAFE_FLOAT_KEYS.mapNotNull { k -> prefs[floatPreferencesKey(k)]?.let { k to it } }.toMap()
            val longs = SAFE_LONG_KEYS.mapNotNull { k -> prefs[longPreferencesKey(k)]?.let { k to it } }.toMap()
            val strings = SAFE_STRING_KEYS.mapNotNull { k -> prefs[stringPreferencesKey(k)]?.let { k to it } }.toMap()

            val payload = buildBackupJson(
                BackupBundle(
                    version = BACKUP_FORMAT_VERSION,
                    exportedAtMs = System.currentTimeMillis(),
                    appVersion = BuildConfig.VERSION_NAME,
                    brainJson = brainJson,
                    vernuxPhrasesJson = phrasesJson,
                    vernuxStyleJson = styleJson,
                    intPrefs = ints,
                    boolPrefs = bools,
                    floatPrefs = floats,
                    longPrefs = longs,
                    stringPrefs = strings
                )
            )
            val bytes = payload.toByteArray(Charsets.UTF_8)
            appContext.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("Could not open backup destination")
            bytes.size
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val raw = appContext.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Could not open backup file")

            val bundle = parseAndValidate(raw)
                ?: throw IllegalArgumentException("Invalid or unsupported DosCom backup file")

            val parts = mutableListOf<String>()

            bundle.brainJson?.let { bJson ->
                val brainFile = File(appContext.filesDir, "brain.json")
                val tmp = File(appContext.filesDir, "brain.json.tmp")
                tmp.writeText(bJson)
                if (!tmp.renameTo(brainFile)) {
                    brainFile.writeText(bJson)
                    tmp.delete()
                }
                if (BrainManager.brain.loadFromFile(brainFile)) {
                    parts.add("brain")
                }
            }

            VernuxStore.init(appContext)
            bundle.vernuxPhrasesJson?.let {
                if (VernuxStore.phraseMemory.loadFromJson(it)) {
                    VernuxStore.phraseMemory.saveToFile(File(appContext.filesDir, "vernux_phrases.json"))
                    parts.add("${VernuxStore.phraseMemory.size()} phrases")
                }
            }
            bundle.vernuxStyleJson?.let {
                if (VernuxStore.styleMemory.loadFromJson(it)) {
                    VernuxStore.styleMemory.saveToFile(File(appContext.filesDir, "vernux_style.json"))
                    parts.add("style")
                }
            }

            appContext.dataStore.edit { prefs ->
                for ((k, v) in bundle.intPrefs) prefs[intPreferencesKey(k)] = v
                for ((k, v) in bundle.boolPrefs) prefs[booleanPreferencesKey(k)] = v
                for ((k, v) in bundle.floatPrefs) prefs[floatPreferencesKey(k)] = v
                for ((k, v) in bundle.longPrefs) prefs[longPreferencesKey(k)] = v
                for ((k, v) in bundle.stringPrefs) prefs[stringPreferencesKey(k)] = v
            }

            // Refresh in-memory singletons cleanly
            PersonalityGrowth.warmup(appContext)
            AppPreferenceMemory.ensureLoaded(appContext)
            com.devenlucaz.doscom.brain.BrainAutonomy.ensureLoaded(appContext)
            HomeCornerSystem.ensureLoaded(appContext)
            DiscoverySystem.ensureLoaded(appContext)
            EmotionalMemory.warmup(appContext)

            if (parts.isEmpty()) "preferences restored" else "restored ${parts.joinToString(", ")} + preferences"
        }
    }
}
