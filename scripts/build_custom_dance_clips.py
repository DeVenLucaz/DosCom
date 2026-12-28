#!/usr/bin/env python3
"""
Authors 5 bespoke musical dance animations directly onto DosCom.glb's 23-bone rig
using anatomically verified reference poses (Idle_A, Cheering, Waving, Running_Strafe_Left/Right)
layered with clean hip bounces, chest/head rhythms, and smooth 360 pirouettes.
Appends/updates Dance_SideSlide, Dance_BounceGroove, Dance_WaveRhythm, Dance_SpinPop,
and Dance_PopLock in DosCom.glb and updates animation_map.json.
"""

from __future__ import annotations

import copy
import json
import math
import os
import struct
from typing import Dict, List, Tuple

COMP_STRUCT = {5120: "b", 5121: "B", 5122: "h", 5123: "H", 5125: "I", 5126: "f"}
TYPE_COUNTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}

CUSTOM_NAMES = [
    "Dance_SideSlide",
    "Dance_BounceGroove",
    "Dance_WaveRhythm",
    "Dance_SpinPop",
    "Dance_PopLock",
]


def pad4(data: bytes, fill: bytes) -> bytes:
    rem = len(data) % 4
    return data if rem == 0 else data + fill * (4 - rem)


def read_glb(path: str) -> tuple[dict, bytes]:
    with open(path, "rb") as f:
        magic, version, _ = struct.unpack("<4sII", f.read(12))
        if magic != b"glTF" or version != 2:
            raise ValueError(f"Unsupported GLB header: {magic!r}, v{version}")
        c0_len, _ = struct.unpack("<I4s", f.read(8))
        gltf = json.loads(f.read(c0_len).decode("utf-8"))
        c1_len, _ = struct.unpack("<I4s", f.read(8))
        bin_data = f.read(c1_len)
    return gltf, bin_data


def read_accessor(gltf: dict, bin_data: bytes, acc_idx: int) -> List[Tuple[float, ...]]:
    acc = gltf["accessors"][acc_idx]
    bv = gltf["bufferViews"][acc["bufferView"]]
    fmt = "<" + COMP_STRUCT[acc["componentType"]] * TYPE_COUNTS[acc["type"]]
    sz = struct.calcsize(fmt)
    stride = bv.get("byteStride") or sz
    base = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
    return [struct.unpack_from(fmt, bin_data, base + i * stride) for i in range(acc["count"])]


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
    v0, v1 = values[lo], values[hi]
    return tuple(v0[k] + alpha * (v1[k] - v0[k]) for k in range(len(v0)))


def q_mul(a, b):
    return (
        a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
        a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
        a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
        a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2],
    )


def q_norm(q):
    n = math.sqrt(sum(c * c for c in q)) or 1.0
    return tuple(c / n for c in q)


def q_axis_deg(axis: Tuple[float, float, float], deg: float):
    rad = math.radians(deg) * 0.5
    s = math.sin(rad)
    c = math.cos(rad)
    ax, ay, az = axis
    l = math.sqrt(ax * ax + ay * ay + az * az) or 1.0
    return (ax / l * s, ay / l * s, az / l * s, c)


def q_mirror_x(q):
    # Exact quaternion reflection across X=0 (YZ mirror plane)
    return (q[0], -q[1], -q[2], q[3])


def smooth_step(edge0: float, edge1: float, x: float) -> float:
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0))) if edge1 > edge0 else 0.0
    return t * t * (3.0 - 2.0 * t)


def build_dance_clips(glb_path: str, map_path: str) -> None:
    gltf, bin_data = read_glb(glb_path)
    nodes = gltf["nodes"]
    name_to_idx = {n["name"]: i for i, n in enumerate(nodes) if "name" in n}

    # Remove any prior custom dance clips so script stays idempotent
    base_anims = [a for a in gltf.get("animations", []) if a["name"] not in CUSTOM_NAMES]

    def sample_clip_pose(clip_name: str, frac: float) -> Dict[str, Dict[str, Tuple[float, ...]]]:
        anim = next(a for a in base_anims if a["name"] == clip_name)
        chans = {}
        max_t = 0.0
        for ch in anim["channels"]:
            smp = anim["samplers"][ch["sampler"]]
            ts = read_accessor(gltf, bin_data, smp["input"])
            vs = read_accessor(gltf, bin_data, smp["output"])
            if ts:
                max_t = max(max_t, ts[-1][0])
            nname = nodes[ch["target"]["node"]].get("name")
            if nname:
                chans.setdefault(nname, {})[ch["target"]["path"]] = (ts, vs)
        t = frac * (max_t or 1.0)
        pose = {}
        for n in nodes:
            nm = n.get("name")
            if not nm:
                continue
            r = tuple(n.get("rotation", [0.0, 0.0, 0.0, 1.0]))
            tr = tuple(n.get("translation", [0.0, 0.0, 0.0]))
            if nm in chans:
                if "rotation" in chans[nm]:
                    r = sample_track(chans[nm]["rotation"][0], chans[nm]["rotation"][1], t, True)
                if "translation" in chans[nm]:
                    tr = sample_track(chans[nm]["translation"][0], chans[nm]["translation"][1], t, False)
            pose[nm] = {"rotation": r, "translation": tr}
        return pose

    pose_idle = sample_clip_pose("Idle_A", 0.0)
    pose_cheer = sample_clip_pose("Cheering", 0.45)
    pose_wave_r = sample_clip_pose("Waving", 0.35)
    pose_strafe_l = sample_clip_pose("Running_Strafe_Left", 0.25)
    pose_strafe_r = sample_clip_pose("Running_Strafe_Right", 0.25)

    # Symmetric left-arm wave mirrored cleanly from Waving right arm
    pose_wave_l = copy.deepcopy(pose_idle)
    for src, dst in [
        ("upperarm.r", "upperarm.l"),
        ("lowerarm.r", "lowerarm.l"),
        ("wrist.r", "wrist.l"),
    ]:
        pose_wave_l[dst]["rotation"] = q_mirror_x(pose_wave_r[src]["rotation"])

    # Clean mid-bounce squat legs derived from Cheering knee-bend without altering arms
    squat_bones = ("upperleg.l", "lowerleg.l", "foot.l", "upperleg.r", "lowerleg.r", "foot.r")
    arm_l_bones = ("upperarm.l", "lowerarm.l", "wrist.l")
    arm_r_bones = ("upperarm.r", "lowerarm.r", "wrist.r")
    leg_bones = ("upperleg.l", "lowerleg.l", "upperleg.r", "lowerleg.r")

    hips_y0 = pose_idle["hips"]["translation"][1]
    hips_x0 = pose_idle["hips"]["translation"][0]
    hips_z0 = pose_idle["hips"]["translation"][2]

    def slerp_group(out, bones, src_pose, amt: float):
        if amt <= 0.001:
            return
        for b in bones:
            out[b]["rotation"] = slerp(out[b]["rotation"], src_pose[b]["rotation"], max(0.0, min(1.0, amt)))

    def rot_local(out, bone: str, axis, deg: float):
        out[bone]["rotation"] = q_norm(q_mul(q_axis_deg(axis, deg), out[bone]["rotation"]))

    def make_empty_frame():
        return {
            b: {
                "rotation": pose_idle[b]["rotation"],
                "translation": pose_idle[b]["translation"],
            }
            for b in (
                "hips", "spine", "chest", "head",
                "upperarm.l", "lowerarm.l", "wrist.l",
                "upperarm.r", "lowerarm.r", "wrist.r",
                "upperleg.l", "lowerleg.l", "foot.l",
                "upperleg.r", "lowerleg.r", "foot.r",
            )
        }

    # 1. Dance_SideSlide (1.60s, faces front, hops & steps left -> right)
    def eval_sideslide(p: float):
        f = make_empty_frame()
        bounce = abs(math.sin(p * math.pi * 2.0))
        slide = math.sin(p * math.pi * 2.0)  # +1 right, -1 left
        f["hips"]["translation"] = (hips_x0 + slide * 0.09, hips_y0 - 0.048 * bounce, hips_z0)
        if slide >= 0:
            slerp_group(f, leg_bones, pose_strafe_r, abs(slide) * 0.52)
        else:
            slerp_group(f, leg_bones, pose_strafe_l, abs(slide) * 0.52)
        slerp_group(f, squat_bones, pose_cheer, bounce * 0.35)
        slerp_group(f, arm_l_bones, pose_wave_l, 0.28 + 0.22 * max(0.0, -slide))
        slerp_group(f, arm_r_bones, pose_wave_r, 0.28 + 0.22 * max(0.0, slide))
        rot_local(f, "hips", (0, 0, 1), -slide * 6.5)
        rot_local(f, "chest", (0, 0, 1), slide * 7.5)
        rot_local(f, "head", (0, 0, 1), slide * 6.0)
        rot_local(f, "head", (1, 0, 0), 6.0 * bounce)
        return f

    # 2. Dance_BounceGroove (1.20s, rhythmic double knee bounce + head bob + upbeat arm pump)
    def eval_bouncegroove(p: float):
        f = make_empty_frame()
        b = 0.5 - 0.5 * math.cos(p * math.pi * 4.0)  # 2 clean beats per cycle
        sway = math.sin(p * math.pi * 2.0)
        f["hips"]["translation"] = (hips_x0, hips_y0 - 0.068 * b, hips_z0)
        slerp_group(f, squat_bones, pose_cheer, 0.78 * b)
        slerp_group(f, arm_l_bones, pose_cheer, 0.42 + 0.28 * b)
        slerp_group(f, arm_r_bones, pose_cheer, 0.42 + 0.28 * b)
        rot_local(f, "spine", (0, 0, 1), sway * 5.0)
        rot_local(f, "chest", (1, 0, 0), 8.0 * b)
        rot_local(f, "head", (1, 0, 0), 10.0 * b)
        rot_local(f, "head", (0, 0, 1), sway * 11.0)
        return f

    # 3. Dance_WaveRhythm (1.60s, alternating left/right raised arms + shoulder twist + tap)
    def eval_waverhythm(p: float):
        f = make_empty_frame()
        s = math.sin(p * math.pi * 2.0)  # -1 left up, +1 right up
        b = abs(math.sin(p * math.pi * 2.0))
        f["hips"]["translation"] = (hips_x0 + s * 0.04, hips_y0 - 0.042 * b, hips_z0)
        slerp_group(f, squat_bones, pose_cheer, 0.45 * b)
        slerp_group(f, arm_l_bones, pose_wave_l, 0.15 + 0.78 * max(0.0, -s))
        slerp_group(f, arm_r_bones, pose_wave_r, 0.15 + 0.78 * max(0.0, s))
        rot_local(f, "hips", (0, 1, 0), s * 11.0)
        rot_local(f, "chest", (0, 1, 0), s * 14.0)
        rot_local(f, "head", (0, 1, 0), -s * 12.0)  # Keep eyes smiling toward viewer
        rot_local(f, "head", (0, 0, 1), s * 9.0)
        return f

    # 4. Dance_SpinPop (1.40s, happy 360 pirouette + arms-out cheer landing)
    def eval_spinpop(p: float):
        f = make_empty_frame()
        if p <= 0.72:
            sp = smooth_step(0.0, 0.72, p)
            yaw = 360.0 * sp
            lift = math.sin(sp * math.pi)
            f["hips"]["translation"] = (hips_x0, hips_y0 + 0.06 * lift, hips_z0)
            rot_local(f, "hips", (0, 1, 0), yaw)
            slerp_group(f, arm_l_bones, pose_cheer, 0.55 + 0.25 * lift)
            slerp_group(f, arm_r_bones, pose_cheer, 0.55 + 0.25 * lift)
            slerp_group(f, squat_bones, pose_cheer, 0.25 * lift)
        else:
            bp = (p - 0.72) / 0.28
            drop = math.sin(bp * math.pi)
            f["hips"]["translation"] = (hips_x0, hips_y0 - 0.065 * drop, hips_z0)
            slerp_group(f, squat_bones, pose_cheer, 0.75 * drop)
            slerp_group(f, arm_l_bones, pose_cheer, 0.55 + 0.40 * drop)
            slerp_group(f, arm_r_bones, pose_cheer, 0.55 + 0.40 * drop)
            rot_local(f, "head", (1, 0, 0), -6.0 * drop)
        return f

    # 5. Dance_PopLock (1.60s, crisp 4-beat isolation pops back to start)
    def eval_poplock(p: float):
        f = make_empty_frame()
        # 4 sharp rhythmic beats via smoothstep ramps
        b1 = smooth_step(0.02, 0.14, p) * (1.0 - smooth_step(0.24, 0.34, p))
        b2 = smooth_step(0.27, 0.39, p) * (1.0 - smooth_step(0.49, 0.59, p))
        b3 = smooth_step(0.52, 0.64, p) * (1.0 - smooth_step(0.74, 0.84, p))
        b4 = smooth_step(0.77, 0.87, p) * (1.0 - smooth_step(0.90, 0.99, p))
        f["hips"]["translation"] = (hips_x0, hips_y0 - 0.062 * b4 - 0.025 * b3, hips_z0)
        slerp_group(f, arm_l_bones, pose_wave_l, 0.85 * b1 + 0.85 * b3)
        slerp_group(f, arm_r_bones, pose_wave_r, 0.85 * b2 + 0.85 * b3)
        slerp_group(f, squat_bones, pose_cheer, 0.35 * (b1 + b2) + 0.80 * b4)
        rot_local(f, "chest", (0, 0, 1), 10.0 * b1 - 10.0 * b2)
        rot_local(f, "head", (0, 0, 1), 15.0 * b1 - 15.0 * b2)
        rot_local(f, "head", (1, 0, 0), -9.0 * b3 + 12.0 * b4)
        return f

    specs = [
        ("Dance_SideSlide", 1.60, 49, eval_sideslide),
        ("Dance_BounceGroove", 1.20, 37, eval_bouncegroove),
        ("Dance_WaveRhythm", 1.60, 49, eval_waverhythm),
        ("Dance_SpinPop", 1.40, 43, eval_spinpop),
        ("Dance_PopLock", 1.60, 49, eval_poplock),
    ]

    animated_bones = [
        "hips", "spine", "chest", "head",
        "upperarm.l", "lowerarm.l", "wrist.l",
        "upperarm.r", "lowerarm.r", "wrist.r",
        "upperleg.l", "lowerleg.l", "foot.l",
        "upperleg.r", "lowerleg.r", "foot.r",
    ]

    new_bin = bytearray(bin_data)
    new_bvs = list(gltf.get("bufferViews", []))
    new_accs = list(gltf.get("accessors", []))
    created_anims = []

    def append_acc(values, acc_type: str):
        while len(new_bin) % 4 != 0:
            new_bin.append(0)
        off = len(new_bin)
        if acc_type == "SCALAR":
            for v in values:
                new_bin.extend(struct.pack("<f", float(v)))
            vmin, vmax = [float(min(values))], [float(max(values))]
        else:
            n_comp = 3 if acc_type == "VEC3" else 4
            for v in values:
                new_bin.extend(struct.pack("<" + "f" * n_comp, *[float(c) for c in v]))
            vmin = [float(min(v[k] for v in values)) for k in range(n_comp)]
            vmax = [float(max(v[k] for v in values)) for k in range(n_comp)]
        bv_idx = len(new_bvs)
        new_bvs.append({"buffer": 0, "byteOffset": off, "byteLength": len(new_bin) - off})
        acc_idx = len(new_accs)
        acc = {
            "bufferView": bv_idx,
            "componentType": 5126,
            "count": len(values),
            "type": acc_type,
        }
        if acc_type == "SCALAR":
            acc["min"] = vmin
            acc["max"] = vmax
        new_accs.append(acc)
        return acc_idx

    for cname, dur, n_keys, fn in specs:
        times = [(i / float(n_keys - 1)) * dur for i in range(n_keys)]
        time_acc = append_acc(times, "SCALAR")
        frames = [fn(i / float(n_keys - 1)) for i in range(n_keys)]

        samplers = []
        channels = []

        # Hips translation track
        hips_tr = [fr["hips"]["translation"] for fr in frames]
        tr_acc = append_acc(hips_tr, "VEC3")
        samplers.append({"input": time_acc, "interpolation": "LINEAR", "output": tr_acc})
        channels.append({"sampler": len(samplers) - 1, "target": {"node": name_to_idx["hips"], "path": "translation"}})

        for bone in animated_bones:
            rots = [fr[bone]["rotation"] for fr in frames]
            r_acc = append_acc(rots, "VEC4")
            samplers.append({"input": time_acc, "interpolation": "LINEAR", "output": r_acc})
            channels.append({"sampler": len(samplers) - 1, "target": {"node": name_to_idx[bone], "path": "rotation"}})

        created_anims.append({"name": cname, "channels": channels, "samplers": samplers})

    gltf["animations"] = base_anims + created_anims
    gltf["accessors"] = new_accs
    gltf["bufferViews"] = new_bvs
    gltf["buffers"] = [{"byteLength": len(new_bin)}]

    # Compact through clean repack so buffer size stays minimal
    json_bytes = pad4(json.dumps(gltf, separators=(",", ":"), ensure_ascii=False).encode("utf-8"), b" ")
    bin_bytes = pad4(bytes(new_bin), b"\x00")
    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_bytes)

    tmp_glb = glb_path + ".tmp"
    with open(tmp_glb, "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, total_len))
        f.write(struct.pack("<I4s", len(json_bytes), b"JSON"))
        f.write(json_bytes)
        f.write(struct.pack("<I4s", len(bin_bytes), b"BIN\x00"))
        f.write(bin_bytes)
    os.replace(tmp_glb, glb_path)

    anim_map = {a["name"]: "DosCom.glb" for a in gltf["animations"]}
    with open(map_path, "w", encoding="utf-8") as f:
        json.dump(anim_map, f, indent=2)
        f.write("\n")

    print(
        f"Added 5 custom dance clips ({len(gltf['animations'])} total) -> "
        f"{glb_path} ({os.path.getsize(glb_path) / (1024 * 1024):.2f} MB)"
    )


if __name__ == "__main__":
    root = "/data/data/com.termux/files/home/DosCom/app/src/main/assets"
    build_dance_clips(os.path.join(root, "DosCom.glb"), os.path.join(root, "animation_map.json"))
