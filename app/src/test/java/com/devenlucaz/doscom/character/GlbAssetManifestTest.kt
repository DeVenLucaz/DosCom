package com.devenlucaz.doscom.character

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GlbAssetManifestTest {

    private fun resolveAsset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate asset $name from ${File(".").absolutePath}")
    }

    @Test
    fun prunedDosComGlbAndAnimationMapStayInSyncAndExcludeCombatBloat() {
        val glbFile = resolveAsset("DosCom.glb")
        val mapFile = resolveAsset("animation_map.json")

        val bytes = glbFile.readBytes()
        assertTrue("GLB file too small", bytes.size > 1_000_000)
        assertTrue("Curated GLB should remain compact (< 4.0 MB)", bytes.size < 4_000_000)

        val header = ByteBuffer.wrap(bytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, header.int) // "glTF"
        assertEquals(2, header.int)
        assertEquals(bytes.size, header.int)

        val c0Header = ByteBuffer.wrap(bytes, 12, 8).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLen = c0Header.int
        assertEquals(0x4E4F534A, c0Header.int) // "JSON"
        val gltf = JSONObject(String(bytes, 20, jsonLen, Charsets.UTF_8))

        val anims = gltf.getJSONArray("animations")
        val glbNames = LinkedHashSet<String>()
        for (i in 0 until anims.length()) {
            glbNames.add(anims.getJSONObject(i).getString("name"))
        }

        val mapJson = JSONObject(mapFile.readText())
        val mapNames = mapJson.keys().asSequence().toSet()

        assertEquals("animation_map.json must match DosCom.glb clip set 1:1", glbNames, mapNames)
        assertEquals("Curated companion clip count", 91, glbNames.size)

        val forbiddenPrefixes = listOf(
            "Ranged_1H_", "Ranged_2H_", "Ranged_Bow_",
            "Melee_Dualwield_", "Melee_Block"
        )
        for (name in glbNames) {
            for (prefix in forbiddenPrefixes) {
                assertFalse("Combat/RPG bloat '$name' must remain pruned", name.startsWith(prefix))
            }
            assertFalse("T-Pose should be pruned", name == "T-Pose")
        }

        val requiredCompanionClips = listOf(
            "Idle_A", "Idle_B", "Walking_A", "Walking_B", "Walking_C",
            "Running_A", "Running_B", "Running_Strafe_Left", "Running_Strafe_Right",
            "Crawling", "Sneaking",
            "Sit_Chair_Down", "Sit_Chair_Idle", "Sit_Chair_StandUp",
            "Sit_Floor_Down", "Sit_Floor_Idle", "Sit_Floor_StandUp",
            "Jump_Start", "Jump_Idle", "Jump_Land", "Jump_Full_Short",
            "Fishing_Cast", "Fishing_Idle", "Fishing_Bite", "Fishing_Tug",
            "Fishing_Reeling", "Fishing_Catch",
            "Holding_A", "Holding_B", "Working_C", "Sawing", "Lockpicking",
            "Ranged_Magic_Raise", "Ranged_Magic_Summon", "Dodge_Left", "Dodge_Right",
            "Melee_2H_Attack_Spin", "Melee_1H_Attack_Jump_Chop", "Melee_Unarmed_Attack_Kick",
            "Skeletons_Taunt", "Skeletons_Walking", "Death_A",
            "Dance_SideSlide", "Dance_BounceGroove", "Dance_WaveRhythm",
            "Dance_SpinPop", "Dance_PopLock"
        )
        for (clip in requiredCompanionClips) {
            assertTrue("Missing wired companion clip '$clip' in DosCom.glb", glbNames.contains(clip))
        }
    }
}
