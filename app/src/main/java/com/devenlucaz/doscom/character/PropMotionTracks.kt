package com.devenlucaz.doscom.character

import android.content.Context
import org.json.JSONObject
import java.util.HashMap

/**
 * Loads and queries camera-projected bone trajectories (`handslot.r`, `handslot.l`, `head`)
 * exported per sprite row/frame from `DosCom.glb` (`assets/prop_motion_tracks.json`).
 */
object PropMotionTracks {

    data class BoneSample(
        val x: Float,
        val y: Float,
        val rotDeg: Float
    )

    data class RowTrack(
        val clip: String,
        val frames: Int,
        val cols: Int,
        val handR: List<BoneSample>,
        val handL: List<BoneSample>,
        val head: List<BoneSample>
    )

    enum class TrackBone {
        NONE, HAND_R, HAND_L, HEAD
    }

    @Volatile
    private var loadedTracks: Map<Int, RowTrack>? = null

    fun ensureLoaded(context: Context): Map<Int, RowTrack> {
        loadedTracks?.let { return it }
        synchronized(this) {
            loadedTracks?.let { return it }
            val raw = runCatching {
                context.applicationContext.assets.open("prop_motion_tracks.json")
                    .bufferedReader()
                    .use { it.readText() }
            }.getOrNull()
            val parsed = if (raw != null) parseJson(raw) else emptyMap()
            loadedTracks = parsed
            return parsed
        }
    }

    /**
     * Pure-Kotlin JSON parser so unit tests can validate track files without Android Context.
     */
    fun parseJson(rawJson: String): Map<Int, RowTrack> {
        val root = JSONObject(rawJson)
        val rowsObj = root.optJSONObject("rows") ?: return emptyMap()
        val map = HashMap<Int, RowTrack>()
        val keys = rowsObj.keys()
        while (keys.hasNext()) {
            val rowKey = keys.next()
            val rowIdx = rowKey.toIntOrNull() ?: continue
            val obj = rowsObj.optJSONObject(rowKey) ?: continue
            fun parseArr(name: String): List<BoneSample> {
                val arr = obj.optJSONArray(name) ?: return emptyList()
                val out = ArrayList<BoneSample>(arr.length())
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONArray(i) ?: continue
                    val bx = item.optDouble(0, 0.0).toFloat()
                    val by = item.optDouble(1, 0.0).toFloat()
                    val rot = item.optDouble(2, 0.0).toFloat()
                    out.add(BoneSample(bx, by, rot))
                }
                return out
            }
            map[rowIdx] = RowTrack(
                clip = obj.optString("clip", ""),
                frames = obj.optInt("frames", 12),
                cols = obj.optInt("cols", 4),
                handR = parseArr("handR"),
                handL = parseArr("handL"),
                head = parseArr("head")
            )
        }
        return map
    }

    fun trackBoneForProp(prop: PropType): TrackBone = when (prop) {
        PropType.BOOMBOX, PropType.TINY_CAKE, PropType.GIFT_BOX, PropType.NONE -> TrackBone.NONE
        PropType.PARTY_HAT, PropType.PILOT_HAT, PropType.SUNGLASSES, PropType.DETECTIVE_HAT,
        PropType.PIRATE_HAT, PropType.OVERSIZED_GLASSES, PropType.BINOCULARS -> TrackBone.HEAD
        PropType.TREASURE_MAP, PropType.ABACUS, PropType.BOOK -> TrackBone.HAND_L
        else -> TrackBone.HAND_R
    }

    fun adjustPlacementWithTracks(
        tracks: Map<Int, RowTrack>,
        prop: PropType,
        row: Int,
        frame: Int,
        base: PropGripTable.PropPlacement
    ): PropGripTable.PropPlacement {
        val boneType = trackBoneForProp(prop)
        if (boneType == TrackBone.NONE) return base
        val track = tracks[row] ?: return base
        val rest = tracks[0]

        fun sampleAt(t: RowTrack?, idx: Int): BoneSample? {
            if (t == null) return null
            val list = when (boneType) {
                TrackBone.HAND_R -> t.handR
                TrackBone.HAND_L -> t.handL
                TrackBone.HEAD -> t.head
                TrackBone.NONE -> emptyList()
            }
            if (list.isEmpty()) return null
            return list[idx.coerceIn(0, list.lastIndex)]
        }

        val cur = sampleAt(track, frame) ?: return base
        val ref = sampleAt(rest, 0) ?: BoneSample(cur.x, cur.y, 0f)

        // Blend relative bone motion cleanly onto calibrated PropGripTable anchor so tools follow
        // wrist arcs & head bobs across frames without drifting off small 2D sprites.
        val weight = when (boneType) {
            TrackBone.HEAD -> 0.85f
            TrackBone.HAND_R, TrackBone.HAND_L -> 0.90f
            TrackBone.NONE -> 0f
        }
        val dx = (cur.x - ref.x).coerceIn(-0.22f, 0.22f) * weight
        val dy = (cur.y - ref.y).coerceIn(-0.22f, 0.22f) * weight
        val dRot = if (boneType == TrackBone.HAND_R) cur.rotDeg.coerceIn(-48f, 48f) * 0.55f else 0f

        val nextX = if (boneType == TrackBone.HEAD) base.offsetX else (base.offsetX + dx)
        val nextY = base.offsetY + dy
        return base.copy(
            offsetX = nextX,
            offsetY = nextY,
            rotationDeg = base.rotationDeg + dRot
        )
    }
}
