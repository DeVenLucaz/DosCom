#!/usr/bin/env python3
"""
Exact glTF 2.0 Forward-Kinematics & Camera Projector for DosCom.glb.
Computes pixel-accurate normalized (dx, dy, wristRotDeg) trajectories for
`handslot.r`, `handslot.l`, and `head` across all 33 sprite rows.
"""

from __future__ import annotations

import json
import math
import os
import struct
from typing import Dict, List, Tuple

ROW_SPECS = [
    {"row": 0,  "clip": "Idle_A",               "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 1,  "clip": "Idle_B",               "yaw": -10, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 2,  "clip": "Walking_A",            "yaw": 90,  "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 3,  "clip": "Walking_A",            "yaw": -90, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 4,  "clip": "Running_A",            "yaw": 90,  "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 5,  "clip": "Running_A",            "yaw": -90, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 6,  "clip": "Waving",               "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 7,  "clip": "Cheering",             "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 8,  "clip": "Sit_Floor_Idle",       "yaw": -16, "pitch": 90, "targetY": 0.96, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 9,  "clip": "Lie_Idle",             "yaw": -52, "pitch": 76, "targetY": 0.65, "radius": 4.95, "frames": 12, "cols": 4},
    {"row": 10, "clip": "Jump_Idle",            "yaw": 0,   "pitch": 90, "targetY": 1.08, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 11, "clip": "Dodge_Backward",       "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 12, "clip": "Working_A",            "yaw": -20, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 13, "clip": "Push_Ups",             "yaw": -45, "pitch": 86, "targetY": 0.72, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 14, "clip": "Interact",             "yaw": 70,  "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 15, "clip": "Interact",             "yaw": -70, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 16, "clip": "Melee_1H_Attack_Chop", "yaw": -15, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 17, "clip": "Fishing_Idle",         "yaw": -30, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 18, "clip": "Sneaking",             "yaw": 90,  "pitch": 90, "targetY": 0.96, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 19, "clip": "Sneaking",             "yaw": -90, "pitch": 90, "targetY": 0.96, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 20, "clip": "Sit_Chair_Idle",       "yaw": -12, "pitch": 90, "targetY": 1.04, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 21, "clip": "Lie_Down",             "yaw": -45, "pitch": 80, "targetY": 0.78, "radius": 5.00, "frames": 16, "cols": 4},
    {"row": 22, "clip": "Lie_StandUp",          "yaw": -40, "pitch": 82, "targetY": 0.84, "radius": 5.00, "frames": 16, "cols": 4},
    {"row": 23, "clip": "Jump_Start",           "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 24, "clip": "Jump_Land",            "yaw": 0,   "pitch": 90, "targetY": 0.98, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 25, "clip": "Crawling",             "yaw": 90,  "pitch": 90, "targetY": 0.72, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 26, "clip": "Crawling",             "yaw": -90, "pitch": 90, "targetY": 0.72, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 27, "clip": "Fishing_Cast",         "yaw": -28, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 28, "clip": "Fishing_Reeling",      "yaw": -28, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 29, "clip": "Fishing_Catch",        "yaw": -20, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 30, "clip": "Sit_Chair_Down",       "yaw": -12, "pitch": 90, "targetY": 1.02, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 31, "clip": "Sit_Floor_Down",       "yaw": -16, "pitch": 90, "targetY": 0.98, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 32, "clip": "Sit_Floor_StandUp",    "yaw": -16, "pitch": 90, "targetY": 0.98, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 33, "clip": "Dodge_Left",                "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 34, "clip": "Dodge_Right",               "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 35, "clip": "Running_Strafe_Left",       "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 36, "clip": "Running_Strafe_Right",      "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 37, "clip": "Melee_2H_Attack_Spin",      "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 38, "clip": "Skeletons_Taunt",           "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 39, "clip": "Skeletons_Walking",         "yaw": -18, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 40, "clip": "Ranged_Magic_Raise",        "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 41, "clip": "Ranged_Magic_Spellcasting", "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 42, "clip": "Ranged_Magic_Shoot",        "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 43, "clip": "Melee_Unarmed_Attack_Kick", "yaw": -15, "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 44, "clip": "Death_A",                   "yaw": -36, "pitch": 82, "targetY": 0.78, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 45, "clip": "Sit_Chair_StandUp",         "yaw": -12, "pitch": 90, "targetY": 1.02, "radius": 5.05, "frames": 12, "cols": 4},
    {"row": 46, "clip": "Sit_Ups",                   "yaw": -45, "pitch": 86, "targetY": 0.72, "radius": 5.05, "frames": 16, "cols": 4},
    {"row": 47, "clip": "Dance_SideSlide",           "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 48, "clip": "Dance_BounceGroove",        "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 49, "clip": "Dance_WaveRhythm",          "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 50, "clip": "Dance_SpinPop",             "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
    {"row": 51, "clip": "Dance_PopLock",             "yaw": 0,   "pitch": 90, "targetY": 1.00, "radius": 5.05, "frames": 24, "cols": 6},
]

COMP_STRUCT = {5120: "b", 5121: "B", 5122: "h", 5123: "H", 5125: "I", 5126: "f"}
TYPE_COUNTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def read_accessor(gltf: dict, bin_data: bytes, acc_idx: int) -> List[Tuple[float, ...]]:
    acc = gltf["accessors"][acc_idx]
    bv = gltf["bufferViews"][acc["bufferView"]]
    comp_fmt = COMP_STRUCT[acc["componentType"]]
    n_comp = TYPE_COUNTS[acc["type"]]
    stride = bv.get("byteStride") or (struct.calcsize(comp_fmt) * n_comp)
    base = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
    out = []
    for i in range(acc["count"]):
        off = base + i * stride
        vals = struct.unpack_from("<" + comp_fmt * n_comp, bin_data, off)
        out.append(vals)
    return out


def slerp(q1, q2, t: float):
    x1, y1, z1, w1 = q1
    x2, y2, z2, w2 = q2
    dot = x1 * x2 + y1 * y2 + z1 * z2 + w1 * w2
    if dot < 0.0:
        dot = -dot
        x2, y2, z2, w2 = -x2, -y2, -z2, -w2
    if dot > 0.9995:
        rx = x1 + t * (x2 - x1)
        ry = y1 + t * (y2 - y1)
        rz = z1 + t * (z2 - z1)
        rw = w1 + t * (w2 - w1)
        n = math.sqrt(rx * rx + ry * ry + rz * rz + rw * rw) or 1.0
        return (rx / n, ry / n, rz / n, rw / n)
    theta0 = math.acos(max(-1.0, min(1.0, dot)))
    theta = theta0 * t
    s0 = math.sin(theta0 - theta) / math.sin(theta0)
    s1 = math.sin(theta) / math.sin(theta0)
    return (s0 * x1 + s1 * x2, s0 * y1 + s1 * y2, s0 * z1 + s1 * z2, s0 * w1 + s1 * w2)


def mat_mul(a, b):
    res = [0.0] * 16
    for r in range(4):
        for c in range(4):
            res[r * 4 + c] = (
                a[r * 4 + 0] * b[0 * 4 + c]
                + a[r * 4 + 1] * b[1 * 4 + c]
                + a[r * 4 + 2] * b[2 * 4 + c]
                + a[r * 4 + 3] * b[3 * 4 + c]
            )
    return res


def trs_mat(t, q, s):
    x, y, z, w = q
    xx, yy, zz = x * x, y * y, z * z
    xy, xz, yz = x * y, x * z, y * z
    wx, wy, wz = w * x, w * y, w * z
    sx, sy, sz = s
    return [
        (1 - 2 * (yy + zz)) * sx, (2 * (xy - wz)) * sy, (2 * (xz + wy)) * sz, t[0],
        (2 * (xy + wz)) * sx, (1 - 2 * (xx + zz)) * sy, (2 * (yz - wx)) * sz, t[1],
        (2 * (xz - wy)) * sx, (2 * (yz + wx)) * sy, (1 - 2 * (xx + yy)) * sz, t[2],
        0.0, 0.0, 0.0, 1.0,
    ]


def sample_track(times, values, t: float, is_quat: bool):
    if len(times) == 1 or t <= times[0][0]:
        return values[0]
    if t >= times[-1][0]:
        return values[-1]
    lo, hi = 0, len(times) - 1
    while hi - lo > 1:
        mid = (lo + hi) // 2
        if times[mid][0] <= t:
            lo = mid
        else:
            hi = mid
    t0, t1 = times[lo][0], times[hi][0]
    alpha = (t - t0) / (t1 - t0) if t1 > t0 else 0.0
    if is_quat:
        return slerp(values[lo], values[hi], alpha)
    return tuple(values[lo][k] + alpha * (values[hi][k] - values[lo][k]) for k in range(len(values[lo])))


def project_point(world_pt, yaw_deg: float, pitch_deg: float, target_y: float, radius: float, fov_deg: float = 32.0):
    yaw = math.radians(yaw_deg)
    pitch = math.radians(pitch_deg)
    cx = math.sin(yaw) * math.sin(pitch) * radius
    cy = target_y + math.cos(pitch) * radius
    cz = math.cos(yaw) * math.sin(pitch) * radius

    # Camera forward vector looking at (0, target_y, 0)
    fx, fy, fz = -cx, target_y - cy, -cz
    fl = math.sqrt(fx * fx + fy * fy + fz * fz)
    fx, fy, fz = fx / fl, fy / fl, fz / fl
    # right = forward x worldUp(0,1,0)
    rx, ry, rz = -fz, 0.0, fx
    rl = math.sqrt(rx * rx + ry * ry + rz * rz) or 1.0
    rx, ry, rz = rx / rl, ry / rl, rz / rl
    # true up = right x forward
    ux = ry * fz - rz * fy
    uy = rz * fx - rx * fz
    uz = rx * fy - ry * fx

    dx, dy, dz = world_pt[0] - cx, world_pt[1] - cy, world_pt[2] - cz
    vx = dx * rx + dy * ry + dz * rz
    vy = dx * ux + dy * uy + dz * uz
    vz = dx * fx + dy * fy + dz * fz
    if vz <= 0.01:
        vz = 0.01
    half_tan = math.tan(math.radians(fov_deg) * 0.5)
    ndc_x = vx / (vz * half_tan)
    ndc_y = vy / (vz * half_tan)
    return (round(ndc_x * 0.5, 4), round(-ndc_y * 0.5, 4))


def build_bone_tracks(glb_path: str, out_json: str) -> None:
    with open(glb_path, "rb") as f:
        f.read(12)
        c0_len, _ = struct.unpack("<I4s", f.read(8))
        gltf = json.loads(f.read(c0_len).decode("utf-8"))
        c1_len, _ = struct.unpack("<I4s", f.read(8))
        bin_data = f.read(c1_len)

    nodes = gltf["nodes"]
    name_to_idx = {n.get("name"): i for i, n in enumerate(nodes) if n.get("name")}
    parents = [-1] * len(nodes)
    for i, n in enumerate(nodes):
        for ch in n.get("children", []):
            parents[ch] = i

    def world_pos_map(local_mats):
        worlds = {}
        def compute(idx):
            if idx in worlds:
                return worlds[idx]
            p = parents[idx]
            if p == -1:
                worlds[idx] = local_mats[idx]
            else:
                worlds[idx] = mat_mul(compute(p), local_mats[idx])
            return worlds[idx]
        for idx in range(len(nodes)):
            compute(idx)
        return worlds

    # Pre-decode animations
    clips = {}
    for anim in gltf["animations"]:
        channels = {}
        max_t = 0.0
        for ch in anim["channels"]:
            smp = anim["samplers"][ch["sampler"]]
            ts = read_accessor(gltf, bin_data, smp["input"])
            vs = read_accessor(gltf, bin_data, smp["output"])
            if ts:
                max_t = max(max_t, ts[-1][0])
            channels.setdefault(ch["target"]["node"], {})[ch["target"]["path"]] = (ts, vs)
        clips[anim["name"]] = (max_t or 1.0, channels)

    def eval_pose(clip_name: str, frac: float):
        dur, channels = clips[clip_name]
        t = frac * dur
        local_mats = []
        for i, n in enumerate(nodes):
            tr = tuple(n.get("translation", [0.0, 0.0, 0.0]))
            rt = tuple(n.get("rotation", [0.0, 0.0, 0.0, 1.0]))
            sc = tuple(n.get("scale", [1.0, 1.0, 1.0]))
            ch = channels.get(i)
            if ch:
                if "translation" in ch:
                    tr = sample_track(ch["translation"][0], ch["translation"][1], t, False)
                if "rotation" in ch:
                    rt = sample_track(ch["rotation"][0], ch["rotation"][1], t, True)
                if "scale" in ch:
                    sc = sample_track(ch["scale"][0], ch["scale"][1], t, False)
            local_mats.append(trs_mat(tr, rt, sc))
        return world_pos_map(local_mats)

    idx_hand_r = name_to_idx["handslot.r"]
    idx_hand_l = name_to_idx["handslot.l"]
    idx_wrist_r = name_to_idx["wrist.r"]
    idx_head = name_to_idx["head"]

    def pt_from_mat(m):
        return (m[3], m[7], m[11])

    # Baseline wrist angle on Idle_A f=0
    rest_w = eval_pose("Idle_A", 0.0)
    rw_p0 = project_point(pt_from_mat(rest_w[idx_wrist_r]), 0, 90, 1.00, 5.05)
    rh_p0 = project_point(pt_from_mat(rest_w[idx_hand_r]), 0, 90, 1.00, 5.05)
    rest_angle = math.degrees(math.atan2(rh_p0[1] - rw_p0[1], rh_p0[0] - rw_p0[0]))

    tracks_out = {"version": 1, "cellSize": 384, "rows": {}}
    for spec in ROW_SPECS:
        r_idx = spec["row"]
        cnt = spec["frames"]
        hand_r_arr, hand_l_arr, head_arr = [], [], []
        for f_idx in range(cnt):
            frac = f_idx / float(cnt) if cnt > 1 else 0.0
            worlds = eval_pose(spec["clip"], frac)
            hr = project_point(pt_from_mat(worlds[idx_hand_r]), spec["yaw"], spec["pitch"], spec["targetY"], spec["radius"])
            hl = project_point(pt_from_mat(worlds[idx_hand_l]), spec["yaw"], spec["pitch"], spec["targetY"], spec["radius"])
            hd = project_point(pt_from_mat(worlds[idx_head]), spec["yaw"], spec["pitch"], spec["targetY"], spec["radius"])
            wr = project_point(pt_from_mat(worlds[idx_wrist_r]), spec["yaw"], spec["pitch"], spec["targetY"], spec["radius"])

            dx_arm, dy_arm = hr[0] - wr[0], hr[1] - wr[1]
            if math.hypot(dx_arm, dy_arm) > 0.002:
                ang = math.degrees(math.atan2(dy_arm, dx_arm)) - rest_angle
                ang = round(((ang + 540.0) % 360.0) - 180.0, 2)
            else:
                ang = 0.0

            hand_r_arr.append([hr[0], hr[1], ang])
            hand_l_arr.append([hl[0], hl[1], 0.0])
            head_arr.append([hd[0], hd[1], 0.0])

        tracks_out["rows"][str(r_idx)] = {
            "clip": spec["clip"],
            "frames": cnt,
            "cols": spec["cols"],
            "handR": hand_r_arr,
            "handL": hand_l_arr,
            "head": head_arr,
        }

    with open(out_json, "w", encoding="utf-8") as f:
        json.dump(tracks_out, f, separators=(",", ":"))
    print(f"Extracted true GLB FK tracks for {len(ROW_SPECS)} rows -> {out_json} ({os.path.getsize(out_json) / 1024:.1f} KB)")
    for k in ("0", "6", "16", "17", "20", "29"):
        r = tracks_out["rows"][k]
        print(f"  Row {k:>2} ({r['clip']}): handR[0]={r['handR'][0]} mid={r['handR'][len(r['handR'])//2]} | head[0]={r['head'][0]}")


if __name__ == "__main__":
    build_bone_tracks(
        "/data/data/com.termux/files/home/DosCom/app/src/main/assets/DosCom.glb",
        "/data/data/com.termux/files/home/DosCom/app/src/main/assets/prop_motion_tracks.json",
    )
