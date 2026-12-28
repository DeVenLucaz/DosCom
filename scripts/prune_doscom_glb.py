#!/usr/bin/env python3
"""
Prunes unused combat/gun/bow/skeleton/death animation clips from DosCom.glb
while repacking binary bufferViews cleanly (4-byte aligned) and regenerating
animation_map.json.
"""

from __future__ import annotations

import copy
import json
import os
import struct
import sys

KEEP_ANIMATIONS = [
    # Core active companion clips (37)
    "Idle_A",
    "Idle_B",
    "Walking_A",
    "Running_A",
    "Sneaking",
    "Waving",
    "Cheering",
    "Interact",
    "PickUp",
    "Throw",
    "Crouching",
    "Dodge_Backward",
    "Hit_A",
    "Jump_Idle",
    "Jump_Land",
    "Lie_Down",
    "Lie_Idle",
    "Lie_StandUp",
    "Push_Ups",
    "Sit_Floor_Down",
    "Sit_Floor_Idle",
    "Sit_Floor_StandUp",
    "Sit_Ups",
    "Melee_1H_Attack_Chop",
    "Melee_Unarmed_Attack_Punch_A",
    "Ranged_Magic_Spellcasting",
    "Fishing_Cast",
    "Fishing_Idle",
    "Fishing_Catch",
    "Dig",
    "Digging",
    "Hammer",
    "Hammering",
    "Pickaxing",
    "Working_A",
    "Working_B",
    "Chop",
    # Curated newly wired / expressive companion clips (39)
    "Sit_Chair_Down",
    "Sit_Chair_Idle",
    "Sit_Chair_StandUp",
    "Crawling",
    "Walking_B",
    "Walking_C",
    "Walking_Backwards",
    "Running_B",
    "Jump_Start",
    "Jump_Full_Short",
    "Jump_Full_Long",
    "Spawn_Air",
    "Spawn_Ground",
    "Dodge_Forward",
    "Dodge_Left",
    "Dodge_Right",
    "Hit_B",
    "Use_Item",
    "Holding_A",
    "Holding_B",
    "Holding_C",
    "Fishing_Bite",
    "Fishing_Tug",
    "Fishing_Struggling",
    "Fishing_Reeling",
    "Ranged_Magic_Raise",
    "Ranged_Magic_Shoot",
    "Ranged_Magic_Spellcasting_Long",
    "Ranged_Magic_Summon",
    "Chopping",
    "Lockpick",
    "Lockpicking",
    "Pickaxe",
    "Saw",
    "Sawing",
    "Work_A",
    "Work_B",
    "Work_C",
    "Working_C",
    # Curated dance, spin, martial-art & comedy clips restored for v5.3.0 (10)
    "Running_Strafe_Left",
    "Running_Strafe_Right",
    "Melee_2H_Attack_Spin",
    "Melee_2H_Attack_Spinning",
    "Melee_1H_Attack_Jump_Chop",
    "Melee_1H_Attack_Slice_Horizontal",
    "Melee_Unarmed_Attack_Kick",
    "Skeletons_Taunt",
    "Skeletons_Walking",
    "Death_A",
]


def pad4(data: bytes, fill: bytes) -> bytes:
    rem = len(data) % 4
    return data if rem == 0 else data + fill * (4 - rem)


def read_glb(path: str) -> tuple[dict, bytes]:
    with open(path, "rb") as f:
        magic, version, length = struct.unpack("<4sII", f.read(12))
        if magic != b"glTF" or version != 2:
            raise ValueError(f"Unsupported GLB header: magic={magic!r}, version={version}")
        c0_len, c0_type = struct.unpack("<I4s", f.read(8))
        if c0_type != b"JSON":
            raise ValueError(f"Expected JSON chunk first, got {c0_type!r}")
        gltf = json.loads(f.read(c0_len).decode("utf-8"))
        c1_len, c1_type = struct.unpack("<I4s", f.read(8))
        if c1_type != b"BIN\x00":
            raise ValueError(f"Expected BIN chunk second, got {c1_type!r}")
        bin_data = f.read(c1_len)
    return gltf, bin_data


def prune_glb(glb_path: str, map_path: str) -> None:
    orig_size = os.path.getsize(glb_path)
    gltf, bin_data = read_glb(glb_path)

    keep_set = set(KEEP_ANIMATIONS)
    orig_anims = gltf.get("animations", [])
    found_names = {a["name"] for a in orig_anims}
    missing = [n for n in KEEP_ANIMATIONS if n not in found_names]
    if missing:
        raise ValueError(f"Missing expected clips in {glb_path}: {missing}")

    kept_anims = [copy.deepcopy(a) for a in orig_anims if a["name"] in keep_set]
    old_accessors = gltf.get("accessors", [])
    old_bvs = gltf.get("bufferViews", [])

    # Collect all accessor indices we still need
    used_acc: set[int] = set()
    for mesh in gltf.get("meshes", []):
        for prim in mesh.get("primitives", []):
            used_acc.update(prim.get("attributes", {}).values())
            if "indices" in prim:
                used_acc.add(prim["indices"])
            for tgt in prim.get("targets", []):
                used_acc.update(tgt.values())
    for skin in gltf.get("skins", []):
        if "inverseBindMatrices" in skin:
            used_acc.add(skin["inverseBindMatrices"])
    for anim in kept_anims:
        for sampler in anim.get("samplers", []):
            used_acc.add(sampler["input"])
            used_acc.add(sampler["output"])

    # Collect all bufferViews we still need
    used_bv: set[int] = set()
    for img in gltf.get("images", []):
        if "bufferView" in img:
            used_bv.add(img["bufferView"])
    for acc_idx in used_acc:
        acc = old_accessors[acc_idx]
        if "bufferView" in acc:
            used_bv.add(acc["bufferView"])
        sparse = acc.get("sparse")
        if sparse:
            used_bv.add(sparse["indices"]["bufferView"])
            used_bv.add(sparse["values"]["bufferView"])

    # Repack bufferViews cleanly on 4-byte alignment
    new_bvs = []
    old_to_new_bv: dict[int, int] = {}
    new_bin_parts = bytearray()
    for old_idx in sorted(used_bv):
        bv = copy.deepcopy(old_bvs[old_idx])
        src_off = bv.get("byteOffset", 0)
        src_len = bv["byteLength"]
        while len(new_bin_parts) % 4 != 0:
            new_bin_parts.append(0)
        new_off = len(new_bin_parts)
        new_bin_parts.extend(bin_data[src_off : src_off + src_len])
        bv["byteOffset"] = new_off
        old_to_new_bv[old_idx] = len(new_bvs)
        new_bvs.append(bv)

    while len(new_bin_parts) % 4 != 0:
        new_bin_parts.append(0)

    # Remap accessors
    new_accessors = []
    old_to_new_acc: dict[int, int] = {}
    for old_idx in sorted(used_acc):
        acc = copy.deepcopy(old_accessors[old_idx])
        if "bufferView" in acc:
            acc["bufferView"] = old_to_new_bv[acc["bufferView"]]
        if "sparse" in acc:
            acc["sparse"]["indices"]["bufferView"] = old_to_new_bv[acc["sparse"]["indices"]["bufferView"]]
            acc["sparse"]["values"]["bufferView"] = old_to_new_bv[acc["sparse"]["values"]["bufferView"]]
        old_to_new_acc[old_idx] = len(new_accessors)
        new_accessors.append(acc)

    new_gltf = copy.deepcopy(gltf)
    for mesh in new_gltf.get("meshes", []):
        for prim in mesh.get("primitives", []):
            prim["attributes"] = {k: old_to_new_acc[v] for k, v in prim.get("attributes", {}).items()}
            if "indices" in prim:
                prim["indices"] = old_to_new_acc[prim["indices"]]
            for tgt in prim.get("targets", []):
                for k, v in list(tgt.items()):
                    tgt[k] = old_to_new_acc[v]
    for skin in new_gltf.get("skins", []):
        if "inverseBindMatrices" in skin:
            skin["inverseBindMatrices"] = old_to_new_acc[skin["inverseBindMatrices"]]
    for img in new_gltf.get("images", []):
        if "bufferView" in img:
            img["bufferView"] = old_to_new_bv[img["bufferView"]]
    for anim in kept_anims:
        for sampler in anim.get("samplers", []):
            sampler["input"] = old_to_new_acc[sampler["input"]]
            sampler["output"] = old_to_new_acc[sampler["output"]]

    new_gltf["animations"] = kept_anims
    new_gltf["accessors"] = new_accessors
    new_gltf["bufferViews"] = new_bvs
    new_gltf["buffers"] = [{"byteLength": len(new_bin_parts)}]

    json_bytes = pad4(json.dumps(new_gltf, separators=(",", ":"), ensure_ascii=False).encode("utf-8"), b" ")
    bin_bytes = pad4(bytes(new_bin_parts), b"\x00")
    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_bytes)

    tmp_glb = glb_path + ".tmp"
    with open(tmp_glb, "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, total_len))
        f.write(struct.pack("<I4s", len(json_bytes), b"JSON"))
        f.write(json_bytes)
        f.write(struct.pack("<I4s", len(bin_bytes), b"BIN\x00"))
        f.write(bin_bytes)

    # Validate round-trip before replacing
    check_gltf, check_bin = read_glb(tmp_glb)
    assert len(check_bin) == len(bin_bytes)
    assert len(check_gltf["animations"]) == len(KEEP_ANIMATIONS)
    assert len(check_gltf["meshes"]) == len(gltf.get("meshes", []))
    assert len(check_gltf["skins"]) == len(gltf.get("skins", []))
    for anim in check_gltf["animations"]:
        for ch in anim["channels"]:
            assert 0 <= ch["sampler"] < len(anim["samplers"])
            assert 0 <= ch["target"]["node"] < len(check_gltf["nodes"])
        for smp in anim["samplers"]:
            for idx_key in ("input", "output"):
                acc = check_gltf["accessors"][smp[idx_key]]
                bv = check_gltf["bufferViews"][acc["bufferView"]]
                assert bv["byteOffset"] + bv["byteLength"] <= len(check_bin)

    os.replace(tmp_glb, glb_path)
    kept_map = {a["name"]: "DosCom.glb" for a in check_gltf["animations"]}
    with open(map_path, "w", encoding="utf-8") as f:
        json.dump(kept_map, f, indent=2)
        f.write("\n")

    new_size = os.path.getsize(glb_path)
    print(
        f"Pruned DosCom.glb: animations {len(orig_anims)} -> {len(kept_anims)}, "
        f"accessors {len(old_accessors)} -> {len(new_accessors)}, "
        f"size {orig_size / (1024 * 1024):.2f} MB -> {new_size / (1024 * 1024):.2f} MB "
        f"({(1 - new_size / orig_size) * 100:.1f}% reduction)"
    )


if __name__ == "__main__":
    root = "/data/data/com.termux/files/home/DosCom/app/src/main/assets"
    prune_glb(os.path.join(root, "DosCom.glb"), os.path.join(root, "animation_map.json"))
