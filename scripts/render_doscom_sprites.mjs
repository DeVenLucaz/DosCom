#!/usr/bin/env node
/**
 * Renders 2x-SSAA 2D sprite sheets (384x384 per cell, up to 24 frames 6x4)
 * directly from DosCom.glb using Three.js (RoomEnvironment + ACESFilmic) inside
 * headless Chromium, and exports frame-synced bone motion tracks for PropGripTable.
 */

import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { chromium } from 'playwright';
import sharp from 'sharp';

const ROOT = process.cwd();
const ASSETS_DIR = path.join(ROOT, 'app/src/main/assets');
const SPRITES_OUT = path.join(ROOT, 'rendered_sprites/sprites');
const TRACKS_OUT = path.join(ROOT, 'rendered_sprites/prop_motion_tracks.json');

const CELL = 384;
const SSAA = 2;
const RENDER_SIZE = CELL * SSAA; // 768x768 per frame before 2x Lanczos SSAA

const ROW_SPECS = [
  // r00..r19: upgraded existing rows (24 frames for smooth locomotion & hero poses)
  { row: 0,  clip: 'Idle_A',               yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 1,  clip: 'Idle_B',               yaw: -10, pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 2,  clip: 'Walking_A',            yaw: 90,  pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 3,  clip: 'Walking_A',            yaw: -90, pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 4,  clip: 'Running_A',            yaw: 90,  pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 5,  clip: 'Running_A',            yaw: -90, pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 6,  clip: 'Waving',               yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 7,  clip: 'Cheering',             yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 8,  clip: 'Sit_Floor_Idle',       yaw: -16, pitch: 90, targetY: 0.96, radius: 5.05, cols: 4, rows: 4 },
  { row: 9,  clip: 'Lie_Idle',             yaw: -52, pitch: 76, targetY: 0.65, radius: 4.95, cols: 4, rows: 3 },
  { row: 10, clip: 'Jump_Idle',            yaw: 0,   pitch: 90, targetY: 1.08, radius: 5.05, cols: 4, rows: 4 },
  { row: 11, clip: 'Dodge_Backward',       yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 12, clip: 'Working_A',            yaw: -20, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 13, clip: 'Push_Ups',             yaw: -45, pitch: 86, targetY: 0.72, radius: 5.05, cols: 4, rows: 4 },
  { row: 14, clip: 'Interact',             yaw: 70,  pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 15, clip: 'Interact',             yaw: -70, pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 16, clip: 'Melee_1H_Attack_Chop', yaw: -15, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 17, clip: 'Fishing_Idle',         yaw: -30, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 18, clip: 'Sneaking',             yaw: 90,  pitch: 90, targetY: 0.96, radius: 5.05, cols: 6, rows: 4 },
  { row: 19, clip: 'Sneaking',             yaw: -90, pitch: 90, targetY: 0.96, radius: 5.05, cols: 6, rows: 4 },
  // r20..r32: missing Shimeji/companion rows from Phase 13 roadmap
  { row: 20, clip: 'Sit_Chair_Idle',       yaw: -12, pitch: 90, targetY: 1.04, radius: 5.05, cols: 4, rows: 4 },
  { row: 21, clip: 'Lie_Down',             yaw: -45, pitch: 80, targetY: 0.78, radius: 5.00, cols: 4, rows: 4 },
  { row: 22, clip: 'Lie_StandUp',          yaw: -40, pitch: 82, targetY: 0.84, radius: 5.00, cols: 4, rows: 4 },
  { row: 23, clip: 'Jump_Start',           yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 3 },
  { row: 24, clip: 'Jump_Land',            yaw: 0,   pitch: 90, targetY: 0.98, radius: 5.05, cols: 4, rows: 3 },
  { row: 25, clip: 'Crawling',             yaw: 90,  pitch: 90, targetY: 0.72, radius: 5.05, cols: 6, rows: 4 },
  { row: 26, clip: 'Crawling',             yaw: -90, pitch: 90, targetY: 0.72, radius: 5.05, cols: 6, rows: 4 },
  { row: 27, clip: 'Fishing_Cast',         yaw: -28, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 28, clip: 'Fishing_Reeling',      yaw: -28, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 29, clip: 'Fishing_Catch',        yaw: -20, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 30, clip: 'Sit_Chair_Down',       yaw: -12, pitch: 90, targetY: 1.02, radius: 5.05, cols: 4, rows: 3 },
  { row: 31, clip: 'Sit_Floor_Down',       yaw: -16, pitch: 90, targetY: 0.98, radius: 5.05, cols: 4, rows: 3 },
  { row: 32, clip: 'Sit_Floor_StandUp',    yaw: -16, pitch: 90, targetY: 0.98, radius: 5.05, cols: 4, rows: 3 },
  // r33..r46: dedicated v5.3.0 dance, shuffle, spin, magic, kick, sit-ups & play-dead 2D rows
  { row: 33, clip: 'Dodge_Left',                yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 34, clip: 'Dodge_Right',               yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 35, clip: 'Running_Strafe_Left',       yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 36, clip: 'Running_Strafe_Right',      yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 37, clip: 'Melee_2H_Attack_Spin',      yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 38, clip: 'Skeletons_Taunt',           yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 39, clip: 'Skeletons_Walking',         yaw: -18, pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 40, clip: 'Ranged_Magic_Raise',        yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 41, clip: 'Ranged_Magic_Spellcasting', yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 42, clip: 'Ranged_Magic_Shoot',        yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 43, clip: 'Melee_Unarmed_Attack_Kick', yaw: -15, pitch: 90, targetY: 1.00, radius: 5.05, cols: 4, rows: 4 },
  { row: 44, clip: 'Death_A',                   yaw: -36, pitch: 82, targetY: 0.78, radius: 5.05, cols: 4, rows: 4 },
  { row: 45, clip: 'Sit_Chair_StandUp',         yaw: -12, pitch: 90, targetY: 1.02, radius: 5.05, cols: 4, rows: 3 },
  { row: 46, clip: 'Sit_Ups',                   yaw: -45, pitch: 86, targetY: 0.72, radius: 5.05, cols: 4, rows: 4 },
  // r47..r51: 5 bespoke musical dance clips authored in v5.4.0
  { row: 47, clip: 'Dance_SideSlide',           yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 48, clip: 'Dance_BounceGroove',        yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 49, clip: 'Dance_WaveRhythm',          yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 50, clip: 'Dance_SpinPop',             yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
  { row: 51, clip: 'Dance_PopLock',             yaw: 0,   pitch: 90, targetY: 1.00, radius: 5.05, cols: 6, rows: 4 },
];

function buildServerHtml() {
  return `<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<style>body{margin:0;background:transparent;overflow:hidden}</style>
<script type="importmap">
{
  "imports": {
    "three": "/node_modules/three/build/three.module.js",
    "three/addons/": "/node_modules/three/examples/jsm/"
  }
}
</script>
</head>
<body>
<canvas id="c" width="${RENDER_SIZE}" height="${RENDER_SIZE}"></canvas>
<script type="module">
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

const canvas = document.getElementById('c');
const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
renderer.setSize(${RENDER_SIZE}, ${RENDER_SIZE}, false);
renderer.setPixelRatio(1);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.05;
renderer.setClearColor(0x000000, 0);

const scene = new THREE.Scene();
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
scene.environmentIntensity = 0.55;

// Soft cosmic satin lighting without harsh chrome glare streaks
const hemiLight = new THREE.HemisphereLight(0x5b94ff, 0x0b1733, 0.85);
scene.add(hemiLight);
const keyLight = new THREE.DirectionalLight(0xcfe4ff, 0.55);
keyLight.position.set(-1.8, 3.6, 4.5);
scene.add(keyLight);
const rimLight = new THREE.DirectionalLight(0x74b9ff, 0.35);
rimLight.position.set(2.5, 2.0, -3.5);
scene.add(rimLight);

const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 50);

const loader = new GLTFLoader();
const gltf = await loader.loadAsync('/assets/DosCom.glb');
const model = gltf.scene;
scene.add(model);

let bodyMesh = null;
let faceMesh = null;
let origBodyMat = null;
let origFaceMat = null;
const byCleanName = new Map();

model.traverse((obj) => {
  if (obj.name) {
    byCleanName.set(obj.name, obj);
    byCleanName.set(obj.name.replace(/\./g, ''), obj);
  }
  if (obj.isMesh) {
    obj.frustumCulled = false;
    const n = (obj.name || '').toLowerCase();
    const mName = (obj.material?.name || '').toLowerCase();
    if (n.includes('face') || mName.includes('eye')) {
      faceMesh = obj;
      origFaceMat = obj.material;
    } else if (n.includes('body') || mName.includes('skin')) {
      bodyMesh = obj;
      origBodyMat = obj.material;
      // Soften metallic clearcoat glare while boosting deep cosmic blue richness
      if (obj.material && obj.material.isMeshStandardMaterial) {
        obj.material.roughness = Math.max(0.36, obj.material.roughness);
        obj.material.metalness = Math.min(0.08, obj.material.metalness);
        obj.material.emissiveIntensity = Math.max(0.82, obj.material.emissiveIntensity || 0.75);
      }
    }
  }
});

const depthMaskMat = new THREE.MeshBasicMaterial({ colorWrite: false, depthWrite: true });
const whiteEyeMat = new THREE.MeshBasicMaterial({ color: 0xffffff, toneMapped: false });

const mixer = new THREE.AnimationMixer(model);
const clipMap = new Map(gltf.animations.map((a) => [a.name, a]));

function findBone(name) {
  return byCleanName.get(name) || byCleanName.get(name.replace(/\./g, '')) || model.getObjectByName(name) || model.getObjectByName(name.replace(/\./g, ''));
}

const bones = {
  handR: findBone('handslot.r') || findBone('hand.r'),
  handL: findBone('handslot.l') || findBone('hand.l'),
  wristR: findBone('wrist.r'),
  wristL: findBone('wrist.l'),
  head: findBone('head'),
  hips: findBone('hips'),
};
if (!bones.handR || !bones.handL || !bones.head) {
  throw new Error('Failed to resolve bones: ' + JSON.stringify(Object.keys(bones).filter(k => !bones[k])));
}

const tmpV = new THREE.Vector3();
const tmpW = new THREE.Vector3();

function projectNode(node) {
  if (!node) return [0, 0];
  node.getWorldPosition(tmpV);
  tmpV.project(camera);
  return [+(tmpV.x * 0.5).toFixed(4), +(-tmpV.y * 0.5).toFixed(4)];
}

function projectAngle(fromNode, toNode) {
  if (!fromNode || !toNode) return 0;
  fromNode.getWorldPosition(tmpV).project(camera);
  toNode.getWorldPosition(tmpW).project(camera);
  const dx = (tmpW.x - tmpV.x) * 0.5;
  const dy = -(tmpW.y - tmpV.y) * 0.5;
  if (Math.hypot(dx, dy) < 0.002) return 0;
  return +((Math.atan2(dy, dx) * 180) / Math.PI).toFixed(2);
}

window.__doscom = {
  clipDuration(name) {
    return clipMap.get(name)?.duration || 1.0;
  },
  setupPose(spec, frameIdx, totalFrames) {
    mixer.stopAllAction();
    const clip = clipMap.get(spec.clip);
    if (!clip) throw new Error('Missing clip: ' + spec.clip);
    const action = mixer.clipAction(clip);
    action.reset();
    action.play();
    const t = totalFrames > 1 ? (frameIdx / totalFrames) * clip.duration : 0;
    mixer.setTime(t);

    const yawRad = (spec.yaw * Math.PI) / 180;
    const pitchRad = (spec.pitch * Math.PI) / 180;
    const sinP = Math.sin(pitchRad);
    const cx = Math.sin(yawRad) * sinP * spec.radius;
    const cy = spec.targetY + Math.cos(pitchRad) * spec.radius;
    const cz = Math.cos(yawRad) * sinP * spec.radius;
    camera.position.set(cx, cy, cz);
    camera.lookAt(0, spec.targetY, 0);
    camera.updateMatrixWorld(true);
    model.updateMatrixWorld(true);

    const handRPos = projectNode(bones.handR);
    const handLPos = projectNode(bones.handL);
    const headPos = projectNode(bones.head);
    const handRAngle = projectAngle(bones.wristR, bones.handR);
    const handLAngle = projectAngle(bones.wristL, bones.handL);
    return { handRPos, handLPos, headPos, handRAngle, handLAngle };
  },
  renderPass(mode) {
    if (mode === 'body') {
      if (bodyMesh) { bodyMesh.visible = true; bodyMesh.material = origBodyMat; }
      if (faceMesh) { faceMesh.visible = false; }
    } else {
      if (bodyMesh) { bodyMesh.visible = true; bodyMesh.material = depthMaskMat; }
      if (faceMesh) { faceMesh.visible = true; faceMesh.material = whiteEyeMat; }
    }
    renderer.clear();
    renderer.render(scene, camera);
    return canvas.toDataURL('image/png').split(',')[1];
  }
};
window.__doscomReady = true;
</script>
</body>
</html>`;
}

function startStaticServer() {
  const html = buildServerHtml();
  return new Promise((resolve) => {
    const server = http.createServer((req, res) => {
      if (req.url === '/' || req.url === '/index.html') {
        res.writeHead(200, { 'Content-Type': 'text/html' });
        res.end(html);
        return;
      }
      const rel = req.url.split('?')[0].replace(/^\/+/, '');
      let filePath = null;
      if (rel.startsWith('assets/')) {
        filePath = path.join(ASSETS_DIR, rel.slice('assets/'.length));
      } else if (rel.startsWith('node_modules/')) {
        filePath = path.join(ROOT, rel);
      }
      if (!filePath || !fs.existsSync(filePath)) {
        res.writeHead(404);
        res.end('Not found');
        return;
      }
      const ext = path.extname(filePath);
      const mime = ext === '.js' ? 'application/javascript' : ext === '.glb' ? 'model/gltf-binary' : 'application/octet-stream';
      res.writeHead(200, { 'Content-Type': mime });
      fs.createReadStream(filePath).pipe(res);
    });
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, url: `http://127.0.0.1:${addr.port}/index.html` });
    });
  });
}

async function compositeRowSheet(frameBuffers, cols, rows, outPath, quality) {
  const sheetW = cols * CELL;
  const sheetH = rows * CELL;
  const composites = [];
  for (let i = 0; i < frameBuffers.length; i++) {
    const resized = await sharp(frameBuffers[i])
      .resize(CELL, CELL, { kernel: sharp.kernel.lanczos3 })
      .png()
      .toBuffer();
    const col = i % cols;
    const row = Math.floor(i / cols);
    composites.push({ input: resized, left: col * CELL, top: row * CELL });
  }
  await sharp({
    create: { width: sheetW, height: sheetH, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } }
  })
    .composite(composites)
    .webp({ quality, alphaQuality: 95, effort: 5 })
    .toFile(outPath);
}

async function main() {
  fs.mkdirSync(SPRITES_OUT, { recursive: true });
  const { server, url } = await startStaticServer();
  const browser = await chromium.launch({
    headless: true,
    args: [
      '--use-gl=angle',
      '--use-angle=swiftshader',
      '--enable-webgl',
      '--ignore-gpu-blocklist',
      '--no-sandbox'
    ]
  });

  try {
    const page = await browser.newPage({ viewport: { width: RENDER_SIZE, height: RENDER_SIZE } });
    page.on('pageerror', (err) => { console.error('PAGEERROR:', err); });
    await page.goto(url, { waitUntil: 'networkidle' });
    await page.waitForFunction(() => window.__doscomReady === true, { timeout: 60000 });

    const filterEnv = (process.env.ROWS_FILTER || '').trim();
    const filterSet = filterEnv
      ? new Set(filterEnv.split(',').map((s) => parseInt(s.trim(), 10)).filter((n) => !Number.isNaN(n)))
      : null;
    const activeSpecs = filterSet ? ROW_SPECS.filter((s) => filterSet.has(s.row)) : ROW_SPECS;

    const tracks = { version: 1, cellSize: CELL, rows: {} };
    let restHandRAngle = 0;

    for (const spec of activeSpecs) {
      const total = spec.cols * spec.rows;
      const bodyFrames = [];
      const eyeFrames = [];
      const handR = [];
      const handL = [];
      const head = [];

      for (let f = 0; f < total; f++) {
        const boneSample = await page.evaluate(
          ({ s, idx, cnt }) => window.__doscom.setupPose(s, idx, cnt),
          { s: spec, idx: f, cnt: total }
        );
        if (spec.row === 0 && f === 0) {
          restHandRAngle = boneSample.handRAngle;
        }
        const b64Body = await page.evaluate(() => window.__doscom.renderPass('body'));
        const b64Eyes = await page.evaluate(() => window.__doscom.renderPass('eyes'));
        bodyFrames.push(Buffer.from(b64Body, 'base64'));
        eyeFrames.push(Buffer.from(b64Eyes, 'base64'));

        const relAngle = +((boneSample.handRAngle - restHandRAngle + 540) % 360 - 180).toFixed(2);
        handR.push([boneSample.handRPos[0], boneSample.handRPos[1], relAngle]);
        handL.push([boneSample.handLPos[0], boneSample.handLPos[1], 0]);
        head.push([boneSample.headPos[0], boneSample.headPos[1], 0]);
      }

      const tag = String(spec.row).padStart(2, '0');
      const bodyPath = path.join(SPRITES_OUT, `body_r${tag}.webp`);
      const eyesPath = path.join(SPRITES_OUT, `eyes_r${tag}.webp`);
      await compositeRowSheet(bodyFrames, spec.cols, spec.rows, bodyPath, 72);
      await compositeRowSheet(eyeFrames, spec.cols, spec.rows, eyesPath, 78);

      tracks.rows[String(spec.row)] = {
        clip: spec.clip,
        frames: total,
        cols: spec.cols,
        handR,
        handL,
        head
      };
      console.log(`Rendered row r${tag} (${spec.clip}, ${total} frames ${spec.cols}x${spec.rows})`);
    }

    fs.writeFileSync(TRACKS_OUT, JSON.stringify(tracks, null, 2) + '\n');
    console.log('Saved bone tracks to', TRACKS_OUT);

    // Build a visual 5-row dance storyboard preview (6 key frames per bespoke dance)
    const previewTiles = [];
    for (let d = 0; d < 5; d++) {
      const rIdx = 47 + d;
      const bodyFile = path.join(SPRITES_OUT, `body_r${rIdx}.webp`);
      const eyesFile = path.join(SPRITES_OUT, `eyes_r${rIdx}.webp`);
      if (fs.existsSync(bodyFile) && fs.existsSync(eyesFile)) {
        for (let col = 0; col < 6; col++) {
          const idx = col * 4;
          const bx = (idx % 6) * CELL;
          const by = Math.floor(idx / 6) * CELL;
          const bPart = await sharp(bodyFile).extract({ left: bx, top: by, width: CELL, height: CELL }).png().toBuffer();
          const ePart = await sharp(eyesFile).extract({ left: bx, top: by, width: CELL, height: CELL }).png().toBuffer();
          const comp384 = await sharp(bPart).composite([{ input: ePart }]).png().toBuffer();
          const tile = await sharp(comp384).resize(256, 256).png().toBuffer();
          previewTiles.push({ input: tile, left: col * 256, top: d * 256 });
        }
      }
    }
    if (previewTiles.length > 0) {
      await sharp({
        create: { width: 6 * 256, height: 5 * 256, channels: 4, background: { r: 10, g: 16, b: 32, alpha: 255 } }
      })
        .composite(previewTiles)
        .png()
        .toFile(path.join(ROOT, 'rendered_sprites/dance_preview.png'));
      console.log('Saved 5-dance storyboard preview');
    }
  } finally {
    await browser.close();
    server.close();
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
