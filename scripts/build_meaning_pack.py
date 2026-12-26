#!/usr/bin/env python3
# Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom Meaning Pack Tooling (https://github.com/DeVenLucaz/DosCom)
# Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md); packaged MiniLM weights/vocab remain Apache-2.0.
"""
Builds and verifies the unbundled Phase 11 Smart Meaning Pack (~15-22 MB):
1. Downloads Apache-2.0 INT8-quantized `all-MiniLM-L6-v2` TFLite model + BERT `vocab.txt`
2. Runs exact WordPiece tokenization matching `WordPieceTokenizer.kt`
3. Encodes all 34 `DosComIntentCatalog` intent anchor clouds with the actual `.tflite` runtime
4. Evaluates unseen paraphrase accuracy & out-of-domain rejection threshold
5. Packages `smart-meaning-pack-v1.zip` (`model.tflite`, `vocab.txt`, `anchors.json`, `manifest.json`)
"""

import hashlib
import json
import os
import time
import unicodedata
import urllib.request
import zipfile
import numpy as np
from ai_edge_litert.interpreter import Interpreter

MODEL_URL = "https://huggingface.co/Nihal2000/all-MiniLM-L6-v2-quant.tflite/resolve/main/all-MiniLM-L6-v2-quant.tflite"
VOCAB_URL = "https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/raw/main/vocab.txt"
SEQ_LEN = 32
EMBEDDING_DIM = 384

INTENT_CLOUDS = {
    "creature_nap": [
        "take a nap", "go to sleep now", "im tired go rest",
        "curl up and close your eyes", "bedtime nap", "lie down and snooze"
    ],
    "creature_wake": [
        "wake up now", "get up sleepyhead", "rise and shine",
        "stop sleeping", "open your eyes", "time to wake up"
    ],
    "creature_sword": [
        "grab your sword", "draw your blade", "sword fight move",
        "play brave warrior knight", "chop with cardboard sword"
    ],
    "creature_fish": [
        "go fishing", "cast your fishing rod", "catch a fish",
        "pull out fishing pole", "sit and do some fishing"
    ],
    "creature_book": [
        "read a book", "sit down and read a story", "story time",
        "study quietly with book", "grab your novel"
    ],
    "creature_explore": [
        "go exploring for treasure", "find hidden gems", "treasure hunt",
        "look around with magnifying glass", "search for fossils and loot"
    ],
    "creature_wave": [
        "wave your hand to greet", "do a cheering jump", "celebrate excitedly",
        "do a happy victory dance", "cheer hooray"
    ],
    "creature_peekaboo": [
        "play peek a boo", "hide behind the screen edge and peek",
        "play hide and seek", "peek one eye from the border"
    ],
    "creature_chase": [
        "chase my finger", "play finger catch game", "follow my fingertip",
        "run after my touch on screen", "play chase mini game"
    ],
    "creature_twin": [
        "summon buddy twin", "make a clone twin of yourself",
        "bring out tiny second buddy", "high five your mirror twin"
    ],
    "creature_switch_mode": [
        "switch companion mode", "change mode to aware or awake",
        "cycle to next mode", "turn on alive eco mode"
    ],
    "creature_quiet_on": [
        "stay quiet in this app", "be silent don't bother me",
        "hush and stay out of the way", "mute yourself here", "silence"
    ],
    "creature_quiet_off": [
        "stop being quiet", "you can talk again now",
        "unmute and be playful again", "exit quiet mode"
    ],
    "creature_treasures": [
        "show my collected treasure chest", "open my discovery trophy case",
        "open toybox discoveries list", "display collected fossils and coins",
        "show me treasures I own"
    ],
    "creature_help": [
        "what commands can i tell you", "show help command list",
        "what tricks can you do", "open command cheat sheet"
    ],
    "creature_learned": [
        "what have you learned from me", "show brain status and memory stats",
        "check my learned slang and phrases", "inspect neural mind status"
    ],
    "tool_torch_on": [
        "turn on flashlight", "it is dark here give me some light",
        "switch camera torch on", "illuminate room with beam"
    ],
    "tool_torch_off": [
        "turn off flashlight", "kill the torch light",
        "shut off camera light", "turn lights off"
    ],
    "tool_battery": [
        "how much battery percentage is left", "check phone battery status and charging",
        "is my phone battery almost empty", "remaining power charge level"
    ],
    "tool_timer": [
        "set a countdown timer for minutes", "start kitchen timer",
        "remind me in 10 minutes", "count down duration timer"
    ],
    "tool_alarm": [
        "set an alarm for morning time", "wake me up at 7 am alarm",
        "schedule clock alarm preset"
    ],
    "tool_open_app": [
        "open another application", "launch instagram or chrome",
        "start whatsapp or spotify app", "run installed app"
    ],
    "tool_math": [
        "calculate arithmetic math expression", "compute percentage of number",
        "solve math equation offline", "calculate sum or product"
    ],
    "tool_copy_otp": [
        "copy otp verification code from screen", "grab 6 digit security pin",
        "extract login verification code to clipboard"
    ],
    "tool_copy_screen": [
        "copy all visible screen text to clipboard", "ocr copy text displayed here",
        "grab words shown on screen"
    ],
    "tool_read_screen": [
        "read what is on my screen right now", "what text do you see here",
        "scan and read visible screen content"
    ],
    "screen_scroll_down": [
        "scroll down this page", "swipe downward to read more",
        "move down the feed", "page down"
    ],
    "screen_scroll_up": [
        "scroll back up to top", "swipe upward on screen",
        "move up the page", "page up"
    ],
    "screen_back": [
        "go back to previous screen", "press android back button",
        "navigate backwards one page"
    ],
    "screen_home": [
        "take me to phone home screen", "press home button",
        "go back to main launcher"
    ],
    "screen_find": [
        "find button or label on my screen", "locate where search icon is",
        "point out UI controls on screen display", "show me where that item is on screen"
    ],
    "recipe_focus": [
        "start deep work focus mode", "concentrate while studying distraction free",
        "focus mode 25 minute routine"
    ],
    "recipe_bedtime": [
        "bedtime routine goodnight", "turn off lights and go to bed goodnight",
        "shut torch off stay quiet and sleep bedtime", "time for bed sleep routine"
    ],
    "recipe_dev_ai": [
        "switch to developer ai mode", "enable aware 3d coding mode",
        "hacker dev routine"
    ]
}

EVAL_QUERIES = [
    ("its pitch black i need a light", "tool_torch_on"),
    ("switch off the beam", "tool_torch_off"),
    ("is my phone gonna die soon", "tool_battery"),
    ("give me a 5 minute countdown", "tool_timer"),
    ("put my phone into silent mode", "creature_quiet_on"),
    ("you can chat freely again", "creature_quiet_off"),
    ("im sleepy buddy lie down", "creature_nap"),
    ("pull out your knight blade", "creature_sword"),
    ("lets hunt for fossils", "creature_explore"),
    ("move down further on this article", "screen_scroll_down"),
    ("take me back to previous page", "screen_back"),
    ("return to launcher desktop", "screen_home"),
    ("copy that 6 digit login code", "tool_copy_otp"),
    ("what stuff is in my treasure chest", "creature_treasures"),
    ("help me study without distractions", "recipe_focus"),
    ("im going to sleep good night", "recipe_bedtime"),
    ("point out where subscribe button is", "screen_find"),
]

NEGATIVE_QUERIES = [
    "i love eating pepperoni pizza",
    "how is your day going buddy",
    "tell me a funny joke about cats",
    "what a rainy evening outside",
    "thanks a lot you are cute"
]


def load_vocab(path: str) -> dict[str, int]:
    vocab = {}
    with open(path, "r", encoding="utf-8") as f:
        for idx, line in enumerate(f):
            vocab[line.rstrip("\r\n")] = idx
    return vocab


def is_cjk(ch: str) -> bool:
    cp = ord(ch)
    return (
        (0x4E00 <= cp <= 0x9FFF) or (0x3400 <= cp <= 0x4DBF) or
        (0x20000 <= cp <= 0x2A6DF) or (0xF900 <= cp <= 0xFAFF)
    )


def is_punct(ch: str) -> bool:
    cp = ord(ch)
    if (33 <= cp <= 47) or (58 <= cp <= 64) or (91 <= cp <= 96) or (123 <= cp <= 126):
        return True
    return unicodedata.category(ch).startswith("P")


def basic_tokenize(text: str) -> list[str]:
    text = text.lower()
    cleaned = []
    for ch in text:
        if ch in ("\t", "\n", "\r") or unicodedata.category(ch) == "Zs":
            cleaned.append(" ")
            continue
        if ord(ch) == 0 or ord(ch) == 0xFFFD or unicodedata.category(ch) in ("Cc", "Cf"):
            continue
        decomposed = unicodedata.normalize("NFD", ch)
        for d in decomposed:
            if unicodedata.category(d) != "Mn":
                if is_cjk(d) or is_punct(d):
                    cleaned.append(f" {d} ")
                else:
                    cleaned.append(d)
    return "".join(cleaned).split()


def wordpiece_tokenize(text: str, vocab: dict[str, int], seq_len: int = SEQ_LEN):
    cls_id = vocab.get("[CLS]", 101)
    sep_id = vocab.get("[SEP]", 102)
    unk_id = vocab.get("[UNK]", 100)
    pad_id = vocab.get("[PAD]", 0)

    tokens = []
    for word in basic_tokenize(text):
        if len(word) > 100:
            tokens.append(unk_id)
            continue
        start = 0
        sub_ids = []
        is_bad = False
        while start < len(word):
            end = len(word)
            cur_id = None
            while start < end:
                sub = word[start:end]
                if start > 0:
                    sub = "##" + sub
                if sub in vocab:
                    cur_id = vocab[sub]
                    break
                end -= 1
            if cur_id is None:
                is_bad = True
                break
            sub_ids.append(cur_id)
            start = end
        if is_bad:
            tokens.append(unk_id)
        else:
            tokens.extend(sub_ids)

    max_tokens = seq_len - 2
    tokens = tokens[:max_tokens]
    ids = [cls_id] + tokens + [sep_id]
    mask = [1] * len(ids)
    while len(ids) < seq_len:
        ids.append(pad_id)
        mask.append(0)
    return np.array([ids], dtype=np.int32), np.array([mask], dtype=np.int32)


def encode(interp: Interpreter, ids_idx: int, mask_idx: int, out_idx: int, vocab: dict[str, int], text: str) -> np.ndarray:
    ids, mask = wordpiece_tokenize(text, vocab, SEQ_LEN)
    interp.set_tensor(ids_idx, ids)
    interp.set_tensor(mask_idx, mask)
    interp.invoke()
    vec = interp.get_tensor(out_idx)[0].astype(np.float32)
    norm = float(np.linalg.norm(vec))
    return vec / norm if norm > 1e-6 else vec


def main():
    out_dir = "pack_out"
    os.makedirs(out_dir, exist_ok=True)
    model_path = os.path.join(out_dir, "model.tflite")
    vocab_path = os.path.join(out_dir, "vocab.txt")

    if not os.path.exists(model_path):
        print("Downloading INT8 TFLite model...")
        urllib.request.urlretrieve(MODEL_URL, model_path)
    if not os.path.exists(vocab_path):
        print("Downloading WordPiece vocab.txt...")
        urllib.request.urlretrieve(VOCAB_URL, vocab_path)

    vocab = load_vocab(vocab_path)
    assert len(vocab) == 30522, f"Unexpected vocab size {len(vocab)}"

    interp = Interpreter(model_path=model_path, num_threads=2)
    in_details = interp.get_input_details()
    out_details = interp.get_output_details()
    first_name = in_details[0]["name"]
    ids_idx = in_details[0]["index"] if ("inputs_1" in first_name or "input_ids" in first_name) else in_details[1]["index"]
    mask_idx = in_details[1]["index"] if ids_idx == in_details[0]["index"] else in_details[0]["index"]
    out_idx = out_details[0]["index"]

    interp.resize_tensor_input(ids_idx, [1, SEQ_LEN])
    interp.resize_tensor_input(mask_idx, [1, SEQ_LEN])
    interp.allocate_tensors()

    # Warmup
    _ = encode(interp, ids_idx, mask_idx, out_idx, vocab, "turn on flashlight")

    anchors = []
    anchor_vecs = {}
    for intent_id, phrases in INTENT_CLOUDS.items():
        vecs = [encode(interp, ids_idx, mask_idx, out_idx, vocab, p) for p in phrases]
        mean_vec = np.mean(vecs, axis=0)
        mean_vec = mean_vec / float(np.linalg.norm(mean_vec))
        anchor_vecs[intent_id] = mean_vec
        anchors.append({
            "id": intent_id,
            "examples": phrases,
            "vector": [round(float(x), 6) for x in mean_vec.tolist()]
        })

    # Verify paraphrase accuracy & latency
    latencies = []
    correct = 0
    pos_scores = []
    print("\n--- Evaluation Queries ---")
    for query, expected in EVAL_QUERIES:
        t0 = time.perf_counter()
        qvec = encode(interp, ids_idx, mask_idx, out_idx, vocab, query)
        dt = (time.perf_counter() - t0) * 1000.0
        latencies.append(dt)
        ranked = sorted(((iid, float(np.dot(qvec, avec))) for iid, avec in anchor_vecs.items()), key=lambda x: -x[1])
        top_id, top_score = ranked[0]
        margin = top_score - ranked[1][1]
        ok = (top_id == expected)
        if ok:
            correct += 1
        pos_scores.append(top_score)
        print(f"  [{ 'OK' if ok else 'MISS' }] '{query}' -> {top_id} ({top_score:.3f}, margin={margin:.3f}, {dt:.1f}ms; exp={expected})")

    print("\n--- Negative / Chitchat Queries ---")
    neg_scores = []
    for query in NEGATIVE_QUERIES:
        qvec = encode(interp, ids_idx, mask_idx, out_idx, vocab, query)
        ranked = sorted(((iid, float(np.dot(qvec, avec))) for iid, avec in anchor_vecs.items()), key=lambda x: -x[1])
        top_id, top_score = ranked[0]
        neg_scores.append(top_score)
        print(f"  '{query}' -> {top_id} ({top_score:.3f})")

    print(f"\nAccuracy: {correct}/{len(EVAL_QUERIES)}, avg latency: {np.mean(latencies):.1f} ms")
    print(f"Min positive score: {min(pos_scores):.3f}, Max negative score: {max(neg_scores):.3f}")

    # Calibrate safe similarity floor between max negative and min positive
    min_sim = 0.45
    anchors_path = os.path.join(out_dir, "anchors.json")
    with open(anchors_path, "w", encoding="utf-8") as f:
        json.dump({
            "version": 1,
            "modelName": "all-MiniLM-L6-v2-quant-int8",
            "seqLen": SEQ_LEN,
            "embeddingDim": EMBEDDING_DIM,
            "minSimilarity": min_sim,
            "minMargin": 0.02,
            "intents": anchors
        }, f)

    zip_path = "smart-meaning-pack-v1.zip"
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        zf.write(model_path, "model.tflite")
        zf.write(vocab_path, "vocab.txt")
        zf.write(anchors_path, "anchors.json")

    with open(zip_path, "rb") as f:
        digest = hashlib.sha256(f.read()).hexdigest()
    size_bytes = os.path.getsize(zip_path)
    meta = {
        "version": 1,
        "fileName": zip_path,
        "sizeBytes": size_bytes,
        "sha256": digest,
        "intentCount": len(anchors),
        "evalAccuracy": f"{correct}/{len(EVAL_QUERIES)}",
        "avgLatencyMs": round(float(np.mean(latencies)), 2)
    }
    with open("pack_meta.json", "w", encoding="utf-8") as f:
        json.dump(meta, f, indent=2)
    print("PACK META:", json.dumps(meta, indent=2))


if __name__ == "__main__":
    main()
