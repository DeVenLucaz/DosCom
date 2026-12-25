package com.devenlucaz.doscom.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PropMotionTracksTest {

    private fun resolveAsset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate asset $name")
    }

    @Test
    fun motionTracksCoverAll33SpriteRowsWithNonTrivialBoneTrajectories() {
        val file = resolveAsset("prop_motion_tracks.json")
        val tracks = PropMotionTracks.parseJson(file.readText())
        assertEquals(33, tracks.size)
        for (r in 0..32) {
            val rowTrack = tracks[r]!!
            assertTrue("Row $r must have frames", rowTrack.frames >= 12)
            assertEquals(rowTrack.frames, rowTrack.handR.size)
            assertEquals(rowTrack.frames, rowTrack.handL.size)
            assertEquals(rowTrack.frames, rowTrack.head.size)
        }

        // Verify sword chop row 16 has distinct wrist angle swing from frame 0 to mid-swing
        val chop = tracks[16]!!
        assertNotEquals(chop.handR.first().rotDeg, chop.handR[8].rotDeg, 5f)
    }

    @Test
    fun boneAdjustedSwordPlacementFollowsWristSwing() {
        val file = resolveAsset("prop_motion_tracks.json")
        val tracks = PropMotionTracks.parseJson(file.readText())
        val base = PropGripTable.resolve(PropType.CARDBOARD_SWORD, "Melee_1H_Attack_Chop", -15f)!!

        val f0 = PropMotionTracks.adjustPlacementWithTracks(tracks, PropType.CARDBOARD_SWORD, 16, 0, base)
        val f8 = PropMotionTracks.adjustPlacementWithTracks(tracks, PropType.CARDBOARD_SWORD, 16, 8, base)
        assertTrue("Sword rotation and Y height should track chop swing", kotlin.math.abs(f8.rotationDeg - f0.rotationDeg) > 10f)
        assertTrue("Sword grip pivot moves hilt toward palm", f0.gripPivotY > 0.65f)
    }
}
