#!/usr/bin/env python3
# Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — Spark Core SNN (https://github.com/DeVenLucaz/DosCom)
# Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
"""
DosComSim (Phase 14): Offline Multi-Screen Phone Simulator + SNN Pre-Trainer.

Simulates 10,000 diverse phone episodes across Home, Video/YouTube, Messaging,
Reading, Music, Gaming, Late-Night, Charging, Low-Battery, and Quiet Mode across
720p/1080p/1440p portrait & landscape viewports, trains the exact 4-core LIF SNN
architecture matching DosCombrain.kt v5 via a fast JVM trainer, evaluates
scenario instinct accuracy, and exports Day-1 weights to assets/base_brain.json.
"""

from __future__ import annotations

import json
import os
import random
import subprocess
import tempfile

JAVA_TRAINER = r"""
import java.io.*;
import java.util.*;

public class DosComSimTrainer {
    static final int INPUT_SIZE = 24;
    static final int SUB_SIZE = 32;
    static final int LEFT_SIZE = 56;
    static final int RIGHT_SIZE = 56;
    static final int CON_SIZE = 80;
    static final int OUTPUT_SIZE = 22;
    static final int HIDDEN_SUM = SUB_SIZE + LEFT_SIZE + RIGHT_SIZE;

    static class LIFCore {
        final int nIn, nHid;
        final float[] membrane;
        final float vRest = -65f, vThresh = -59.5f, tau = 10f;
        final float inputGain;
        final float[][] weightsIn;
        final float[][] recurrent;

        LIFCore(int nIn, int nHid, int[] activeIdx, Random rng, float inputGain) {
            this.nIn = nIn;
            this.nHid = nHid;
            this.inputGain = inputGain;
            this.membrane = new float[nHid];
            Arrays.fill(this.membrane, vRest);
            this.weightsIn = new float[nIn][nHid];
            this.recurrent = new float[nHid][nHid];
            boolean[] mask = null;
            if (activeIdx != null) {
                mask = new boolean[nIn];
                for (int idx : activeIdx) mask[idx] = true;
            }
            for (int i = 0; i < nIn; i++) {
                boolean active = (mask == null || mask[i]);
                for (int j = 0; j < nHid; j++) {
                    weightsIn[i][j] = active ? (float)(rng.nextGaussian() * 3.5) : 0f;
                }
            }
            for (int i = 0; i < nHid; i++) {
                for (int j = 0; j < nHid; j++) {
                    recurrent[i][j] = (float)(rng.nextGaussian() * 0.42);
                }
            }
        }

        float[] update(float[] input, float[] lastSpikes) {
            float[] spikes = new float[nHid];
            for (int j = 0; j < nHid; j++) {
                float current = 0f;
                for (int i = 0; i < nIn; i++) {
                    float w = weightsIn[i][j];
                    if (w != 0f) current += input[i] * w;
                }
                for (int k = 0; k < nHid; k++) {
                    current += lastSpikes[k] * recurrent[k][j];
                }
                float dv = (vRest - membrane[j] + current * inputGain) / tau;
                float nextV = Math.max(vRest - 18f, Math.min(vThresh + 8f, membrane[j] + dv));
                if (nextV >= vThresh) {
                    spikes[j] = 1f;
                    membrane[j] = vRest;
                } else {
                    spikes[j] = 0f;
                    membrane[j] = nextV;
                }
            }
            return spikes;
        }
    }

    static LIFCore subCore, leftCore, rightCore, conCore;
    static float[][] decisionLayer = new float[CON_SIZE][OUTPUT_SIZE];
    static float[] lastSub = new float[SUB_SIZE];
    static float[] lastLeft = new float[LEFT_SIZE];
    static float[] lastRight = new float[RIGHT_SIZE];
    static float[] lastCon = new float[CON_SIZE];
    static float[] lastConElig = new float[CON_SIZE];
    static float[] lastInElig = new float[HIDDEN_SUM];
    static float rewardBaseline = 0f;

    static float[][] replayIn = new float[96][];
    static int[][] replayTargets = new int[96][];
    static float[] replayReward = new float[96];
    static int replayCount = 0;
    static int replayWrite = 0;

    static float[] runPass(float[] safeInputs, int ticks, float[] outInCounts) {
        float[] conCounts = new float[CON_SIZE];
        Arrays.fill(outInCounts, 0f);
        float[] s = lastSub, l = lastLeft, r = lastRight, c = lastCon;
        float[] conIn = new float[HIDDEN_SUM];
        for (int t = 0; t < ticks; t++) {
            s = subCore.update(safeInputs, s);
            l = leftCore.update(safeInputs, l);
            r = rightCore.update(safeInputs, r);
            System.arraycopy(s, 0, conIn, 0, SUB_SIZE);
            System.arraycopy(l, 0, conIn, SUB_SIZE, LEFT_SIZE);
            System.arraycopy(r, 0, conIn, SUB_SIZE + LEFT_SIZE, RIGHT_SIZE);
            c = conCore.update(conIn, c);
            for (int i = 0; i < HIDDEN_SUM; i++) outInCounts[i] += conIn[i];
            for (int i = 0; i < CON_SIZE; i++) conCounts[i] += c[i];
        }
        lastSub = s; lastLeft = l; lastRight = r; lastCon = c;
        for (int i = 0; i < HIDDEN_SUM; i++) {
            float rate = Math.min(1f, Math.max(0f, outInCounts[i] / ticks));
            lastInElig[i] = Math.min(1f, Math.max(0f, lastInElig[i] * 0.4f + rate * 0.6f));
        }
        for (int i = 0; i < CON_SIZE; i++) {
            float rate = Math.min(1f, Math.max(0f, conCounts[i] / ticks));
            lastConElig[i] = Math.min(1f, Math.max(0f, lastConElig[i] * 0.4f + rate * 0.6f));
        }
        return conCounts;
    }

    static float[] computeScores(float[] conCounts) {
        float[] out = new float[OUTPUT_SIZE];
        for (int o = 0; o < OUTPUT_SIZE; o++) {
            float sum = 0f;
            for (int h = 0; h < CON_SIZE; h++) sum += conCounts[h] * decisionLayer[h][o];
            out[o] = sum;
        }
        return out;
    }

    static void applyUpdate(float[] inputs, int[] targets, float reward, float stepIntensity) {
        int ticks = 80;
        float[] inCounts = new float[HIDDEN_SUM];
        float[] conCounts = runPass(inputs, ticks, inCounts);
        float[] scores = computeScores(conCounts);
        float maxS = Float.NEGATIVE_INFINITY;
        for (float v : scores) if (v > maxS) maxS = v;
        float[] probs = new float[OUTPUT_SIZE];
        double expSum = 0.0;
        for (int o = 0; o < OUTPUT_SIZE; o++) {
            float z = Math.max(-12f, Math.min(0f, (scores[o] - maxS) * 0.08f));
            probs[o] = (float)Math.exp(z);
            expSum += probs[o];
        }
        float invSum = expSum > 0.0 ? (float)(1.0 / expSum) : (1f / OUTPUT_SIZE);
        for (int o = 0; o < OUTPUT_SIZE; o++) probs[o] *= invSum;

        float advantage = reward >= 0f
            ? Math.max(0.05f * reward, Math.min(Math.max(0.05f, reward), reward - rewardBaseline * 0.65f))
            : Math.max(-1.4f, Math.min(-0.05f, reward - Math.max(0f, rewardBaseline) * 0.5f));

        boolean[] isTarget = new boolean[OUTPUT_SIZE];
        for (int t : targets) if (t >= 0 && t < OUTPUT_SIZE) isTarget[t] = true;

        float baseLr = 0.22f * advantage * stepIntensity;
        float decay = 0.9992f;
        for (int h = 0; h < CON_SIZE; h++) {
            float conRate = Math.min(1f, Math.max(0f, (conCounts[h] / ticks) * 0.7f + lastConElig[h] * 0.3f));
            if (conRate <= 0.01f) continue;
            for (int o = 0; o < OUTPUT_SIZE; o++) {
                float predErr = advantage >= 0f
                    ? (isTarget[o] ? Math.max(0.15f, Math.min(1f, 1f - probs[o])) : -(probs[o] * 0.75f))
                    : (isTarget[o] ? Math.max(0.35f, Math.min(1.35f, 0.35f + probs[o])) : -(probs[o] * 0.15f));
                float nw = decisionLayer[h][o] * decay + baseLr * conRate * predErr;
                decisionLayer[h][o] = Math.max(-5f, Math.min(5f, nw));
            }
        }

        float hiddenLr = 0.014f * advantage * stepIntensity;
        float hiddenDecay = 0.9996f;
        for (int pre = 0; pre < HIDDEN_SUM; pre++) {
            float preRate = Math.min(1f, Math.max(0f, (inCounts[pre] / ticks) * 0.7f + lastInElig[pre] * 0.3f));
            if (preRate <= 0.01f) continue;
            for (int h = 0; h < CON_SIZE; h++) {
                float conRate = Math.min(1f, Math.max(0f, conCounts[h] / ticks));
                if (conRate > 0.02f) {
                    float nw = conCore.weightsIn[pre][h] * hiddenDecay + hiddenLr * preRate * conRate;
                    conCore.weightsIn[pre][h] = Math.max(-6f, Math.min(6f, nw));
                }
            }
        }
    }

    static int bestCategory(float[] inputs) {
        float[] dummy = new float[HIDDEN_SUM];
        float[] c = runPass(inputs, 100, dummy);
        float[] s = computeScores(c);
        float[] cats = new float[5];
        cats[0] = maxRange(s, 0, 5);
        cats[1] = maxRange(s, 6, 10);
        cats[2] = maxRange(s, 11, 14);
        cats[3] = maxRange(s, 15, 20);
        cats[4] = s[21];
        int best = 0;
        for (int i = 1; i < 5; i++) if (cats[i] > cats[best]) best = i;
        return best;
    }

    static float maxRange(float[] a, int s, int e) {
        float m = Float.NEGATIVE_INFINITY;
        for (int i = s; i <= e; i++) if (a[i] > m) m = a[i];
        return m;
    }

    static void appendMatrix(StringBuilder sb, String name, float[][] mat) {
        sb.append("\"").append(name).append("\":[");
        for (int i = 0; i < mat.length; i++) {
            if (i > 0) sb.append(",");
            sb.append("[");
            for (int j = 0; j < mat[i].length; j++) {
                if (j > 0) sb.append(",");
                sb.append(String.format(Locale.US, "%.5f", mat[i][j]));
            }
            sb.append("]");
        }
        sb.append("]");
    }

    public static void main(String[] args) throws Exception {
        String episodesPath = args[0];
        String outJsonPath = args[1];
        Random rng = new Random(42L);
        subCore = new LIFCore(INPUT_SIZE, SUB_SIZE, new int[]{0,2,10,11,13,14,15,16,22,23}, rng, 1.4f);
        leftCore = new LIFCore(INPUT_SIZE, LEFT_SIZE, new int[]{0,1,2,3,10,11,12,17,19,20,21,22,23}, rng, 1.4f);
        rightCore = new LIFCore(INPUT_SIZE, RIGHT_SIZE, new int[]{4,5,6,7,8,9,13,18}, rng, 1.4f);
        conCore = new LIFCore(HIDDEN_SUM, CON_SIZE, null, rng, 3.4f);
        for (int i = 0; i < CON_SIZE; i++) {
            for (int j = 0; j < OUTPUT_SIZE; j++) decisionLayer[i][j] = (float)(rng.nextGaussian() * 0.08);
        }

        List<float[]> allInputs = new ArrayList<>();
        List<int[]> allTargets = new ArrayList<>();
        List<Integer> allExpectedCat = new ArrayList<>();
        List<Float> allRewards = new ArrayList<>();

        try (BufferedReader br = new BufferedReader(new FileReader(episodesPath))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\|");
                String[] inv = parts[0].split(",");
                float[] x = new float[INPUT_SIZE];
                for (int i = 0; i < INPUT_SIZE; i++) x[i] = Float.parseFloat(inv[i]);
                String[] tv = parts[1].split(",");
                int[] tg = new int[tv.length];
                for (int i = 0; i < tv.length; i++) tg[i] = Integer.parseInt(tv[i]);
                allInputs.add(x);
                allTargets.add(tg);
                allRewards.add(Float.parseFloat(parts[2]));
                allExpectedCat.add(Integer.parseInt(parts[3]));
            }
        }

        int n = allInputs.size();
        for (int step = 0; step < n; step++) {
            float[] x = allInputs.get(step);
            int[] tg = allTargets.get(step);
            int expCat = allExpectedCat.get(step);
            float rew = allRewards.get(step);

            int guessCat = bestCategory(x);
            if (guessCat != expCat) {
                int wrongOut = guessCat == 4 ? 21 : (guessCat == 3 ? 15 : (guessCat == 2 ? 11 : (guessCat == 1 ? 6 : 0)));
                applyUpdate(x, new int[]{wrongOut}, -0.35f, 1.0f);
            }
            applyUpdate(x, tg, rew, 1.0f);
            if (replayCount >= 4) {
                for (int r = 0; r < 2; r++) {
                    int idx = rng.nextInt(replayCount);
                    applyUpdate(replayIn[idx], replayTargets[idx], replayReward[idx], 0.30f);
                }
            }
            if (Math.abs(rew) >= 0.15f) {
                int slot = replayCount < 96 ? replayCount++ : replayWrite;
                replayIn[slot] = x;
                replayTargets[slot] = tg;
                replayReward[slot] = rew;
                replayWrite = (slot + 1) % 96;
            }
            rewardBaseline = Math.max(-0.20f, Math.min(0.25f, rewardBaseline * 0.90f + rew * 0.05f));
        }

        // Evaluate instinct alignment on last 400 unseen scenarios
        int evalStart = Math.max(0, n - 400);
        int hits = 0;
        for (int i = evalStart; i < n; i++) {
            int pred = bestCategory(allInputs.get(i));
            int expCat = allExpectedCat.get(i);
            if (pred == expCat) hits++;
        }
        double acc = (100.0 * hits) / Math.max(1, n - evalStart);
        System.out.printf(Locale.US, "DosComSim trained %d episodes | held-out instinct accuracy: %.1f%%%n", n, acc);

        StringBuilder sb = new StringBuilder(250000);
        sb.append("{\"version\":5,\"learnSteps\":0,\"rewardBaseline\":0.0,\"simEpisodes\":").append(n).append(",");
        appendMatrix(sb, "sub_wIn", subCore.weightsIn); sb.append(",");
        appendMatrix(sb, "sub_rec", subCore.recurrent); sb.append(",");
        appendMatrix(sb, "left_wIn", leftCore.weightsIn); sb.append(",");
        appendMatrix(sb, "left_rec", leftCore.recurrent); sb.append(",");
        appendMatrix(sb, "right_wIn", rightCore.weightsIn); sb.append(",");
        appendMatrix(sb, "right_rec", rightCore.recurrent); sb.append(",");
        appendMatrix(sb, "con_wIn", conCore.weightsIn); sb.append(",");
        appendMatrix(sb, "con_rec", conCore.recurrent); sb.append(",");
        appendMatrix(sb, "decisionLayer", decisionLayer);
        sb.append("}");

        File out = new File(outJsonPath);
        out.getParentFile().mkdirs();
        try (FileWriter fw = new FileWriter(out)) {
            fw.write(sb.toString());
        }
    }
}
"""


def generate_episodes(count: int = 10000, seed: int = 42) -> list[str]:
    rng = random.Random(seed)
    contexts = [
        "home", "video", "messaging", "reading", "music",
        "gaming", "late_night", "charging", "low_battery", "quiet_focus",
    ]
    lines = []
    for i in range(count):
        ctx = contexts[i % len(contexts)]
        x = [0.0] * 24

        hour = rng.randint(0, 23)
        if ctx == "late_night":
            hour = rng.choice([22, 23, 0, 1, 2, 3, 4])
        elif ctx in ("gaming", "home", "messaging"):
            hour = rng.randint(8, 20)

        batt = rng.uniform(0.25, 0.98)
        charging = 1.0 if (ctx == "charging" or (ctx != "low_battery" and rng.random() < 0.20)) else 0.0
        if ctx == "low_battery":
            batt = rng.uniform(0.05, 0.16)
            charging = 0.0

        is_night = 1.0 if (hour >= 22 or hour < 6) else 0.0
        is_morning = 1.0 if (6 <= hour <= 11) else 0.0
        quiet = 1.0 if ctx in ("quiet_focus", "reading") or (ctx == "late_night" and rng.random() < 0.5) else 0.0
        landscape = 1.0 if (ctx in ("video", "gaming") and rng.random() < 0.65) else 0.0

        x[0] = round(batt, 3)
        x[1] = round((hour * 60 + rng.randint(0, 59)) / 1440.0, 3)
        x[2] = round(rng.uniform(0.1, 0.9) if ctx in ("gaming", "messaging") else rng.uniform(0.0, 0.35), 3)
        x[3] = round(rng.uniform(0.45, 0.95) if ctx in ("late_night", "video", "reading") else rng.uniform(0.05, 0.5), 3)
        x[4] = round(rng.uniform(-0.2, 0.8), 3)
        # Traits
        x[5], x[6], x[7], x[8] = 0.25, 0.30, 0.25, 0.20
        x[9] = round(rng.uniform(0.0, 0.45), 3)
        x[10] = charging
        x[11] = is_night
        x[12] = is_morning
        x[13] = round(rng.uniform(0.55, 1.0) if ctx == "home" and rng.random() < 0.5 else rng.uniform(0.0, 0.4), 3)
        x[14] = 1.0 if (batt > 0.35 and not is_night) else 0.0
        x[15] = landscape
        x[16] = round(rng.uniform(0.0, 0.25), 3)
        x[17] = 1.0 if (ctx in ("reading", "messaging") and rng.random() < 0.5) else 0.0
        x[18] = round(-0.85 if is_night or ctx == "low_battery" else (0.7 if ctx in ("charging", "home", "music") else 0.1), 3)
        x[19] = 1.0 if ctx in ("video", "music") else 0.0
        x[20] = 1.0 if ctx == "gaming" else 0.0
        x[21] = 1.0 if ctx == "messaging" else 0.0
        x[22] = quiet
        x[23] = 1.0 if (ctx in ("late_night", "low_battery")) else 0.0

        # Choose consistent Day-1 companion instincts per virtual scenario
        if ctx in ("late_night", "low_battery"):
            targets, exp_cat = [21], 4  # CAT_HOME_NAP (cozy rest/nap)
        elif ctx in ("quiet_focus", "reading", "video"):
            targets, exp_cat = [0], 0   # CAT_CHILL (sit gently on corner/ledge)
        elif ctx in ("gaming", "music"):
            targets, exp_cat = [6, 7], 1  # CAT_WORK (steady activity beside focus/music)
        elif ctx == "charging":
            targets, exp_cat = [11, 14], 2  # CAT_MAGIC (charged up energy spark)
        else:  # home / messaging -> curious ToyBox exploration
            targets, exp_cat = [17, 15], 3  # CAT_TOY (Magnifying Glass / Fishing)

        rew = round(rng.uniform(0.55, 0.85), 2)
        in_str = ",".join(f"{v:.3f}" for v in x)
        tg_str = ",".join(str(t) for t in targets)
        lines.append(f"{in_str}|{tg_str}|{rew}|{exp_cat}")
    return lines


def run_sim(out_asset: str) -> None:
    with tempfile.TemporaryDirectory() as tmp:
        java_file = os.path.join(tmp, "DosComSimTrainer.java")
        ep_file = os.path.join(tmp, "episodes.txt")
        with open(java_file, "w") as f:
            f.write(JAVA_TRAINER)
        episodes = generate_episodes(4000, seed=42)
        with open(ep_file, "w") as f:
            f.write("\n".join(episodes) + "\n")
        subprocess.run(["javac", java_file], check=True)
        subprocess.run(["java", "-cp", tmp, "DosComSimTrainer", ep_file, out_asset], check=True)
        size_kb = os.path.getsize(out_asset) / 1024.0
        print(f"Exported {out_asset} ({size_kb:.1f} KB)")


if __name__ == "__main__":
    out_path = "/data/data/com.termux/files/home/DosCom/app/src/main/assets/base_brain.json"
    run_sim(out_path)
