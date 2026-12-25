package com.devenlucaz.doscom.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DosComBackupManagerTest {

    @Test
    fun backupRoundTripPreservesBrainPhrasesStyleAndSafePrefs() {
        val bundle = DosComBackupManager.BackupBundle(
            version = DosComBackupManager.BACKUP_FORMAT_VERSION,
            exportedAtMs = 1_798_000_000_000L,
            appVersion = "4.0.0",
            brainJson = """{"version":5,"learnSteps":12}""",
            vernuxPhrasesJson = """{"version":1,"entries":[]}""",
            vernuxStyleJson = """{"version":1,"totalMessages":8,"playfulness":0.72}""",
            intPrefs = mapOf("mascot_scale" to 9, "ghost_mode" to 0),
            boolPrefs = mapOf("chirps_enabled" to true, "haptics_enabled" to false, "props_enabled" to false, "aware_use_3d" to false, "biometric_lock_enabled" to true),
            floatPrefs = mapOf("sentiment_score" to 0.45f),
            longPrefs = mapOf("last_decay_tick" to 123456L),
            stringPrefs = mapOf(
                "companion_mode" to "AWARE",
                "pace_preset" to "PLAYFUL",
                "install_date" to "2026-12-18",
                "autonomy_state" to """{"version":1,"trust":0.78,"energy":0.84,"curiosity":0.7,"shyness":0.12,"choices":["Zooming playfully"]}""",
                "custom_ai_key" to "super-secret-must-not-export"
            )
        )

        val json = DosComBackupManager.buildBackupJson(bundle)
        assertFalse("Secret API key must never be serialized", json.contains("super-secret-must-not-export"))

        val parsed = DosComBackupManager.parseAndValidate(json)
        assertNotNull(parsed)
        parsed!!
        assertEquals("4.0.0", parsed.appVersion)
        assertEquals("""{"version":5,"learnSteps":12}""", parsed.brainJson)
        assertEquals(9, parsed.intPrefs["mascot_scale"])
        assertEquals(true, parsed.boolPrefs["chirps_enabled"])
        assertEquals(false, parsed.boolPrefs["props_enabled"])
        assertEquals(false, parsed.boolPrefs["aware_use_3d"])
        assertEquals(true, parsed.boolPrefs["biometric_lock_enabled"])
        assertEquals(0.45f, parsed.floatPrefs["sentiment_score"]!!, 0.001f)
        assertEquals("AWARE", parsed.stringPrefs["companion_mode"])
        assertEquals("PLAYFUL", parsed.stringPrefs["pace_preset"])
        assertTrue(parsed.stringPrefs["autonomy_state"]!!.contains("0.78"))
        assertNull(parsed.stringPrefs["custom_ai_key"])
    }

    @Test
    fun rejectsCorruptOrWrongFormatBackups() {
        assertNull(DosComBackupManager.parseAndValidate("not json"))
        assertNull(DosComBackupManager.parseAndValidate("""{"format":"other","version":1}"""))
        assertNull(DosComBackupManager.parseAndValidate("""{"format":"doscom_backup","version":99}"""))
    }
}
