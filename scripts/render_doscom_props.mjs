#!/usr/bin/env node
/**
 * Renders all 26 PropType assets as 2x-SSAA 3D vinyl/anodized PBR models using the
 * exact same Three.js RoomEnvironment + ACESFilmic cosmic lighting rig as DosCom,
 * then packs a 6x5 256px WebP atlas (`toy_props_sheet.webp`) + composite preview.
 */

import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { chromium } from 'playwright';
import sharp from 'sharp';

const ROOT = process.cwd();
const ASSETS_DIR = path.join(ROOT, 'app/src/main/assets');
const OUT_SHEET = path.join(ROOT, 'rendered_sprites/toy_props_sheet.webp');
const OUT_PREVIEW = path.join(ROOT, 'rendered_sprites/props_on_doscom_preview.png');

const PROP_COLS = 6;
const PROP_ROWS = 5;
const CELL = 256;
const SSAA = 2;
const RENDER_SIZE = CELL * SSAA; // 512x512 -> 256x256 Lanczos3 SSAA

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
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

const canvas = document.getElementById('c');
const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
renderer.setSize(${RENDER_SIZE}, ${RENDER_SIZE}, false);
renderer.setPixelRatio(1);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.08;
renderer.setClearColor(0x000000, 0);

const scene = new THREE.Scene();
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
scene.environmentIntensity = 0.62;

// Exact DosCom cosmic lighting rig so props belong to the same 3D light world
const hemiLight = new THREE.HemisphereLight(0x6da6ff, 0x0d1b3a, 0.95);
scene.add(hemiLight);
const keyLight = new THREE.DirectionalLight(0xdaf0ff, 0.72);
keyLight.position.set(-1.8, 3.6, 4.5);
scene.add(keyLight);
const rimLight = new THREE.DirectionalLight(0x64d2ff, 0.48);
rimLight.position.set(2.6, 2.2, -3.2);
scene.add(rimLight);
const fillLight = new THREE.DirectionalLight(0xffffff, 0.25);
fillLight.position.set(1.6, -1.2, 3.0);
scene.add(fillLight);

const camera = new THREE.PerspectiveCamera(30, 1, 0.1, 40);
camera.position.set(0, 0, 3.9);
camera.lookAt(0, 0, 0);

// Curated PBR cosmic vinyl-toy palette (high clarity against DosCom's #0B1733 obsidian hood)
const M = {
  slate: new THREE.MeshStandardMaterial({ color: 0x263859, roughness: 0.36, metalness: 0.22 }),
  navy: new THREE.MeshStandardMaterial({ color: 0x162440, roughness: 0.40, metalness: 0.25 }),
  titanium: new THREE.MeshStandardMaterial({ color: 0xd5e2f5, roughness: 0.28, metalness: 0.45 }),
  chrome: new THREE.MeshStandardMaterial({ color: 0xeef6ff, roughness: 0.18, metalness: 0.75 }),
  gold: new THREE.MeshStandardMaterial({ color: 0xf4be42, roughness: 0.30, metalness: 0.42 }),
  brass: new THREE.MeshStandardMaterial({ color: 0xd89f38, roughness: 0.34, metalness: 0.45 }),
  cyan: new THREE.MeshStandardMaterial({ color: 0x00e5ff, roughness: 0.25, metalness: 0.15, emissive: 0x00aacc, emissiveIntensity: 0.55 }),
  teal: new THREE.MeshStandardMaterial({ color: 0x1ec8d6, roughness: 0.36, metalness: 0.14 }),
  coral: new THREE.MeshStandardMaterial({ color: 0xee566a, roughness: 0.36, metalness: 0.10 }),
  crimson: new THREE.MeshStandardMaterial({ color: 0xc23146, roughness: 0.38, metalness: 0.12 }),
  tangerine: new THREE.MeshStandardMaterial({ color: 0xf58238, roughness: 0.38, metalness: 0.08 }),
  cream: new THREE.MeshStandardMaterial({ color: 0xf3ead8, roughness: 0.52, metalness: 0.04 }),
  parchment: new THREE.MeshStandardMaterial({ color: 0xe9d8b8, roughness: 0.62, metalness: 0.02 }),
  walnut: new THREE.MeshStandardMaterial({ color: 0xa4693e, roughness: 0.50, metalness: 0.06 }),
  bamboo: new THREE.MeshStandardMaterial({ color: 0xd4a46a, roughness: 0.48, metalness: 0.05 }),
  leather: new THREE.MeshStandardMaterial({ color: 0x7c4c32, roughness: 0.48, metalness: 0.08 }),
  mint: new THREE.MeshStandardMaterial({ color: 0x6ce6c8, roughness: 0.36, metalness: 0.10 }),
  emerald: new THREE.MeshStandardMaterial({ color: 0x2de09d, roughness: 0.22, metalness: 0.12, emissive: 0x0d7a50, emissiveIntensity: 0.35 }),
  amethyst: new THREE.MeshStandardMaterial({ color: 0xb662ff, roughness: 0.18, metalness: 0.15, emissive: 0x5c1fa8, emissiveIntensity: 0.38 }),
  lensDark: new THREE.MeshStandardMaterial({ color: 0x0c2344, roughness: 0.10, metalness: 0.22, emissive: 0x08345c, emissiveIntensity: 0.40 }),
  lensGlass: new THREE.MeshStandardMaterial({ color: 0x9ceeff, roughness: 0.12, metalness: 0.12, emissive: 0x2299bb, emissiveIntensity: 0.28, transparent: true, opacity: 0.84 }),
  frosting: new THREE.MeshStandardMaterial({ color: 0xff9ec4, roughness: 0.42, metalness: 0.04 }),
  rock: new THREE.MeshStandardMaterial({ color: 0x5e6b82, roughness: 0.72, metalness: 0.08, flatShading: true }),
  stoneWarm: new THREE.MeshStandardMaterial({ color: 0xd98057, roughness: 0.52, metalness: 0.06 }),
  flame: new THREE.MeshStandardMaterial({ color: 0xffd15c, roughness: 0.2, emissive: 0xff8c1a, emissiveIntensity: 0.9 }),
  blackSpot: new THREE.MeshStandardMaterial({ color: 0x161c28, roughness: 0.35, metalness: 0.10 }),
};

function canvasTex(w, h, drawFn) {
  const cv = document.createElement('canvas');
  cv.width = w; cv.height = h;
  const ctx = cv.getContext('2d');
  drawFn(ctx, w, h);
  const tex = new THREE.CanvasTexture(cv);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function addMesh(parent, geom, mat, pos = [0,0,0], rot = [0,0,0], scale = [1,1,1]) {
  const m = new THREE.Mesh(geom, mat);
  m.position.set(pos[0], pos[1], pos[2]);
  m.rotation.set(rot[0], rot[1], rot[2]);
  m.scale.set(scale[0], scale[1], scale[2]);
  parent.add(m);
  return m;
}

function buildProp(idx) {
  const g = new THREE.Group();
  switch (idx) {
    case 0: { // FISHING_ROD (grip near bottom-left)
      const rodCurve = new THREE.QuadraticBezierCurve3(
        new THREE.Vector3(-0.68, -0.70, 0),
        new THREE.Vector3(-0.05, 0.15, 0.06),
        new THREE.Vector3(0.68, 0.76, 0)
      );
      addMesh(g, new THREE.TubeGeometry(rodCurve, 24, 0.045, 14, false), M.bamboo);
      // Grip & teal vinyl handle
      addMesh(g, new THREE.CylinderGeometry(0.075, 0.082, 0.44, 18), M.teal, [-0.52, -0.52, 0], [0, 0, -0.76]);
      addMesh(g, new THREE.SphereGeometry(0.086, 16, 12), M.gold, [-0.69, -0.69, 0]);
      // Spinning reel
      addMesh(g, new THREE.CylinderGeometry(0.15, 0.15, 0.11, 20), M.teal, [-0.28, -0.34, 0.08], [Math.PI/2, 0, 0]);
      addMesh(g, new THREE.CylinderGeometry(0.08, 0.08, 0.14, 16), M.gold, [-0.28, -0.34, 0.08], [Math.PI/2, 0, 0]);
      // Line & gold bobber
      const lineCurve = new THREE.QuadraticBezierCurve3(
        new THREE.Vector3(0.68, 0.76, 0),
        new THREE.Vector3(0.65, 0.18, 0.04),
        new THREE.Vector3(0.56, -0.22, 0.04)
      );
      addMesh(g, new THREE.TubeGeometry(lineCurve, 16, 0.012, 8, false), M.chrome);
      addMesh(g, new THREE.SphereGeometry(0.13, 18, 16), M.gold, [0.56, -0.28, 0.04]);
      addMesh(g, new THREE.SphereGeometry(0.13, 18, 16, 0, Math.PI*2, 0, Math.PI*0.5), M.coral, [0.56, -0.28, 0.04]);
      // Hook curve
      const hookCurve = new THREE.CatmullRomCurve3([
        new THREE.Vector3(0.56, -0.41, 0.04),
        new THREE.Vector3(0.56, -0.56, 0.04),
        new THREE.Vector3(0.47, -0.58, 0.04),
        new THREE.Vector3(0.45, -0.49, 0.04),
      ]);
      addMesh(g, new THREE.TubeGeometry(hookCurve, 12, 0.016, 8, false), M.chrome);
      break;
    }
    case 1: { // TREASURE_MAP
      const mapTex = canvasTex(512, 384, (ctx, w, h) => {
        ctx.fillStyle = '#ead9b8';
        ctx.fillRect(0, 0, w, h);
        // Subtle parchment borders & compass rose + cyan dashed cosmic trail
        ctx.strokeStyle = '#c4a678';
        ctx.lineWidth = 8;
        ctx.strokeRect(18, 18, w - 36, h - 36);
        ctx.strokeStyle = '#3c6e8c';
        ctx.lineWidth = 10;
        ctx.setLineDash([18, 14]);
        ctx.beginPath();
        ctx.moveTo(75, 290);
        ctx.bezierCurveTo(180, 120, 290, 310, 395, 115);
        ctx.stroke();
        ctx.setLineDash([]);
        // Red X mark
        ctx.strokeStyle = '#d9455a';
        ctx.lineCap = 'round';
        ctx.lineWidth = 18;
        ctx.beginPath(); ctx.moveTo(368, 88); ctx.lineTo(422, 142); ctx.stroke();
        ctx.beginPath(); ctx.moveTo(422, 88); ctx.lineTo(368, 142); ctx.stroke();
      });
      const parchmentMat = new THREE.MeshStandardMaterial({ map: mapTex, roughness: 0.56, metalness: 0.02 });
      const sheet = new RoundedBoxGeometry(1.38, 1.04, 0.08, 4, 0.03);
      addMesh(g, sheet, parchmentMat, [0, 0, 0], [-0.14, 0.22, 0.08]);
      addMesh(g, new THREE.CylinderGeometry(0.11, 0.11, 1.12, 20), M.parchment, [-0.67, 0.03, 0.15], [0, 0, 0.08]);
      addMesh(g, new THREE.CylinderGeometry(0.11, 0.11, 1.12, 20), M.parchment, [0.65, -0.02, -0.14], [0, 0, 0.08]);
      addMesh(g, new THREE.CylinderGeometry(0.06, 0.06, 1.16, 16), M.walnut, [-0.67, 0.03, 0.15], [0, 0, 0.08]);
      addMesh(g, new THREE.CylinderGeometry(0.06, 0.06, 1.16, 16), M.walnut, [0.65, -0.02, -0.14], [0, 0, 0.08]);
      break;
    }
    case 2: { // MAGNIFYING_GLASS (grip bottom-left)
      const gSub = new THREE.Group();
      addMesh(gSub, new THREE.TorusGeometry(0.46, 0.09, 20, 40), M.gold, [0.22, 0.24, 0]);
      addMesh(gSub, new THREE.SphereGeometry(0.42, 28, 24), M.lensGlass, [0.22, 0.24, 0], [0, 0, 0], [1, 1, 0.22]);
      addMesh(gSub, new THREE.CylinderGeometry(0.075, 0.095, 0.72, 18), M.walnut, [-0.30, -0.28, 0], [0, 0, -Math.PI * 0.25]);
      addMesh(gSub, new THREE.CylinderGeometry(0.088, 0.088, 0.12, 18), M.gold, [-0.07, -0.05, 0], [0, 0, -Math.PI * 0.25]);
      addMesh(gSub, new THREE.SphereGeometry(0.096, 16, 12), M.gold, [-0.55, -0.53, 0]);
      gSub.rotation.set(0.10, -0.18, 0);
      g.add(gSub);
      break;
    }
    case 3: { // CARDBOARD_SWORD (Cosmic Satin Toy Sword, grip bottom-left)
      const sub = new THREE.Group();
      const shape = new THREE.Shape();
      shape.moveTo(-0.15, 0);
      shape.lineTo(0.15, 0);
      shape.lineTo(0.12, 0.92);
      shape.lineTo(0, 1.18);
      shape.lineTo(-0.12, 0.92);
      shape.closePath();
      const bladeGeom = new THREE.ExtrudeGeometry(shape, { depth: 0.08, bevelEnabled: true, bevelThickness: 0.03, bevelSize: 0.03, bevelSegments: 3 });
      bladeGeom.translate(0, 0, -0.04);
      addMesh(sub, bladeGeom, M.titanium, [0, 0.05, 0]);
      // Center cyan energy fuller stripe
      addMesh(sub, new RoundedBoxGeometry(0.045, 0.72, 0.145, 3, 0.02), M.cyan, [0, 0.48, 0]);
      // Crossguard
      addMesh(sub, new RoundedBoxGeometry(0.56, 0.13, 0.19, 4, 0.05), M.gold, [0, 0.02, 0]);
      // Handle & pommel
      addMesh(sub, new THREE.CylinderGeometry(0.068, 0.072, 0.44, 18), M.coral, [0, -0.22, 0]);
      addMesh(sub, new THREE.SphereGeometry(0.105, 18, 14), M.gold, [0, -0.46, 0]);
      sub.rotation.set(0.12, 0.18, -Math.PI * 0.25);
      sub.position.set(-0.08, -0.08, 0);
      g.add(sub);
      break;
    }
    case 4: { // BINOCULARS (3D tubes + glowing cyan objective optics)
      const sub = new THREE.Group();
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.CylinderGeometry(0.24, 0.19, 0.78, 24), M.tangerine, [s * 0.34, 0, 0], [Math.PI * 0.5, 0, 0]);
        addMesh(sub, new THREE.TorusGeometry(0.24, 0.045, 14, 28), M.teal, [s * 0.34, 0, 0.38]);
        addMesh(sub, new THREE.CylinderGeometry(0.21, 0.21, 0.05, 22), M.lensDark, [s * 0.34, 0, 0.36], [Math.PI * 0.5, 0, 0]);
        addMesh(sub, new THREE.SphereGeometry(0.18, 18, 14), M.lensGlass, [s * 0.34, 0, 0.37], [0,0,0], [1,1,0.35]);
        addMesh(sub, new THREE.CylinderGeometry(0.19, 0.19, 0.14, 20), M.slate, [s * 0.34, 0, -0.35], [Math.PI * 0.5, 0, 0]);
      }
      addMesh(sub, new RoundedBoxGeometry(0.46, 0.15, 0.34, 3, 0.04), M.slate, [0, 0.02, 0.05]);
      addMesh(sub, new THREE.CylinderGeometry(0.08, 0.08, 0.24, 16), M.gold, [0, 0.14, 0.05], [Math.PI * 0.5, 0, 0]);
      sub.rotation.set(0.26, 0.16, 0);
      g.add(sub);
      break;
    }
    case 5: { // BOOK (open angled hardback with faint page lines, cyan bookmark emblem & crisp covers)
      const pageTex = canvasTex(256, 320, (ctx, w, h) => {
        ctx.fillStyle = '#f3ead8';
        ctx.fillRect(0, 0, w, h);
        ctx.fillStyle = '#c8bfb0';
        for (let y = 44; y < h - 36; y += 26) {
          ctx.fillRect(28, y, w - 56, 6);
        }
        ctx.fillStyle = '#00bcd4';
        ctx.fillRect(28, 22, 42, 10);
      });
      const pageMat = new THREE.MeshStandardMaterial({ map: pageTex, roughness: 0.56, metalness: 0.02 });
      const sub = new THREE.Group();
      for (const s of [-1, 1]) {
        const tilt = s * -0.26;
        addMesh(sub, new RoundedBoxGeometry(0.66, 0.86, 0.06, 3, 0.02), M.crimson, [s * 0.34, 0, -0.04], [0, tilt, 0]);
        addMesh(sub, new RoundedBoxGeometry(0.58, 0.78, 0.12, 3, 0.025), pageMat, [s * 0.31, 0.01, 0.03], [0, tilt, 0]);
      }
      addMesh(sub, new THREE.CylinderGeometry(0.06, 0.06, 0.86, 16), M.crimson, [0, 0, -0.10]);
      addMesh(sub, new RoundedBoxGeometry(0.08, 0.38, 0.03, 2, 0.01), M.gold, [0.16, -0.38, 0.10], [0.1, 0, 0.12]);
      sub.rotation.set(0.38, 0.22, -0.08);
      g.add(sub);
      break;
    }
    case 6: { // BOOMBOX (sleek cosmic retro-futuristic speaker)
      const sub = new THREE.Group();
      addMesh(sub, new RoundedBoxGeometry(1.48, 0.90, 0.48, 5, 0.08), M.teal, [0, -0.08, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.38, 0.78, 0.08, 3, 0.03), M.slate, [0, -0.08, 0.21]);
      // Carrying handle
      addMesh(sub, new RoundedBoxGeometry(0.11, 0.24, 0.10, 3, 0.03), M.titanium, [-0.46, 0.44, 0]);
      addMesh(sub, new RoundedBoxGeometry(0.11, 0.24, 0.10, 3, 0.03), M.titanium, [0.46, 0.44, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.04, 0.11, 0.12, 3, 0.04), M.titanium, [0, 0.54, 0]);
      // Twin subwoofers with cyan glow rings
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.TorusGeometry(0.24, 0.045, 16, 28), M.titanium, [s * 0.44, -0.12, 0.25]);
        addMesh(sub, new THREE.TorusGeometry(0.17, 0.024, 12, 24), M.cyan, [s * 0.44, -0.12, 0.26]);
        addMesh(sub, new THREE.CylinderGeometry(0.20, 0.10, 0.08, 20), M.navy, [s * 0.44, -0.12, 0.23], [Math.PI * 0.5, 0, 0]);
        addMesh(sub, new THREE.SphereGeometry(0.08, 14, 12), M.gold, [s * 0.44, -0.12, 0.27]);
      }
      // Cassette deck & top LED bar
      addMesh(sub, new RoundedBoxGeometry(0.40, 0.24, 0.06, 2, 0.02), M.navy, [0, -0.10, 0.24]);
      addMesh(sub, new RoundedBoxGeometry(0.26, 0.10, 0.05, 2, 0.015), M.cyan, [0, 0.16, 0.25]);
      addMesh(sub, new RoundedBoxGeometry(0.16, 0.08, 0.05, 2, 0.02), M.coral, [-0.14, 0.39, 0.06]);
      addMesh(sub, new RoundedBoxGeometry(0.16, 0.08, 0.05, 2, 0.02), M.gold, [0.14, 0.39, 0.06]);
      sub.rotation.set(0.14, -0.24, 0.04);
      g.add(sub);
      break;
    }
    case 7: { // ABACUS
      const sub = new THREE.Group();
      addMesh(sub, new RoundedBoxGeometry(0.11, 1.06, 0.16, 3, 0.03), M.walnut, [-0.58, 0, 0]);
      addMesh(sub, new RoundedBoxGeometry(0.11, 1.06, 0.16, 3, 0.03), M.walnut, [0.58, 0, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.28, 0.11, 0.16, 3, 0.03), M.walnut, [0, 0.48, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.28, 0.11, 0.16, 3, 0.03), M.walnut, [0, -0.48, 0]);
      const beadMats = [M.coral, M.gold, M.emerald, M.cyan];
      const offsets = [[-0.36, -0.20, 0.28, 0.41], [-0.40, -0.05, 0.22, 0.38], [-0.34, -0.18, 0.14, 0.32], [-0.38, -0.24, 0.05, 0.38]];
      for (let r = 0; r < 4; r++) {
        const y = 0.27 - r * 0.18;
        addMesh(sub, new THREE.CylinderGeometry(0.022, 0.022, 1.06, 12), M.chrome, [0, y, 0], [0, 0, Math.PI * 0.5]);
        for (let b = 0; b < 4; b++) {
          addMesh(sub, new THREE.SphereGeometry(0.075, 16, 12), beadMats[r], [offsets[r][b], y, 0], [0, 0, 0], [0.85, 1.15, 1.05]);
        }
      }
      sub.rotation.set(0.14, -0.22, 0.04);
      g.add(sub);
      break;
    }
    case 8: { // TINY_CAKE
      const sub = new THREE.Group();
      addMesh(sub, new THREE.CylinderGeometry(0.46, 0.34, 0.44, 24), M.gold, [0, -0.28, 0]);
      addMesh(sub, new THREE.SphereGeometry(0.48, 24, 18), M.frosting, [0, 0.02, 0], [0, 0, 0], [1.0, 0.65, 1.0]);
      addMesh(sub, new THREE.SphereGeometry(0.32, 20, 16), M.frosting, [0, 0.22, 0], [0, 0, 0], [1.0, 0.72, 1.0]);
      // Candle + glowing flame
      addMesh(sub, new THREE.CylinderGeometry(0.055, 0.055, 0.36, 14), M.cream, [0, 0.48, 0]);
      addMesh(sub, new THREE.SphereGeometry(0.08, 14, 14), M.flame, [0, 0.73, 0], [0, 0, 0], [0.75, 1.35, 0.75]);
      // Colorful sprinkles
      const spr = [M.cyan, M.gold, M.coral, M.emerald];
      for (let i = 0; i < 6; i++) {
        const a = (i / 6) * Math.PI * 2;
        addMesh(sub, new THREE.CapsuleGeometry(0.025, 0.06, 4, 8), spr[i % 4], [Math.cos(a) * 0.31, 0.16, Math.sin(a) * 0.31], [a, 0.5, i]);
      }
      sub.rotation.set(0.24, -0.20, 0);
      g.add(sub);
      break;
    }
    case 9: { // GIFT_BOX
      const sub = new THREE.Group();
      addMesh(sub, new RoundedBoxGeometry(0.96, 0.84, 0.96, 4, 0.05), M.coral, [0, -0.10, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.06, 0.22, 1.06, 4, 0.04), M.crimson, [0, 0.30, 0]);
      addMesh(sub, new RoundedBoxGeometry(0.20, 1.06, 1.08, 3, 0.02), M.gold, [0, -0.02, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.08, 1.06, 0.20, 3, 0.02), M.gold, [0, -0.02, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.16, 0.045, 12, 24), M.gold, [-0.14, 0.50, 0], [0.3, 0.2, 0.4]);
      addMesh(sub, new THREE.TorusGeometry(0.16, 0.045, 12, 24), M.gold, [0.14, 0.50, 0], [0.3, -0.2, -0.4]);
      sub.rotation.set(0.26, -0.42, 0.05);
      g.add(sub);
      break;
    }
    case 10: { // PARTY_HAT (tall conical cap angled to perch cleanly over pointed head)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.ConeGeometry(0.56, 1.24, 32), M.teal, [0, 0, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.37, 0.055, 12, 28), M.gold, [0, -0.16, 0], [Math.PI * 0.5, 0, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.55, 0.065, 14, 32), M.gold, [0, -0.58, 0], [Math.PI * 0.5, 0, 0]);
      addMesh(sub, new THREE.SphereGeometry(0.17, 18, 16), M.coral, [0, 0.64, 0]);
      sub.rotation.set(0.16, 0, -0.12);
      g.add(sub);
      break;
    }
    case 11: { // PILOT_HAT (open-arch aviator cap clearing DosCom's glowing eyes + brass/cyan goggles)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.SphereGeometry(0.62, 28, 20, 0, Math.PI * 2, 0, Math.PI * 0.50), M.leather, [0, 0.10, 0]);
      for (const s of [-1, 1]) {
        addMesh(sub, new RoundedBoxGeometry(0.16, 0.54, 0.40, 4, 0.07), M.leather, [s * 0.58, -0.06, -0.06], [0, 0, s * 0.16]);
        addMesh(sub, new THREE.CylinderGeometry(0.095, 0.095, 0.06, 16), M.brass, [s * 0.64, -0.02, -0.04], [0, 0, Math.PI * 0.5]);
      }
      addMesh(sub, new RoundedBoxGeometry(1.16, 0.13, 0.15, 3, 0.05), M.cream, [0, 0.14, 0.52]);
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.TorusGeometry(0.20, 0.048, 14, 24), M.brass, [s * 0.24, 0.33, 0.54], [-0.26, s * 0.18, 0]);
        addMesh(sub, new THREE.SphereGeometry(0.17, 16, 14), M.lensGlass, [s * 0.24, 0.33, 0.54], [0, 0, 0], [1, 1, 0.35]);
      }
      addMesh(sub, new RoundedBoxGeometry(0.14, 0.06, 0.06, 2, 0.02), M.brass, [0, 0.33, 0.57]);
      sub.rotation.set(0.14, 0.06, 0);
      g.add(sub);
      break;
    }
    case 12: { // SUNGLASSES (bold curved wide-set frames matching DosCom's eyes)
      const sub = new THREE.Group();
      for (const s of [-1, 1]) {
        addMesh(sub, new RoundedBoxGeometry(0.68, 0.48, 0.09, 4, 0.10), M.coral, [s * 0.44, 0, 0.12], [0, s * -0.15, s * -0.04]);
        addMesh(sub, new RoundedBoxGeometry(0.58, 0.37, 0.105, 4, 0.08), M.lensDark, [s * 0.44, 0, 0.13], [0, s * -0.15, s * -0.04]);
        addMesh(sub, new RoundedBoxGeometry(0.08, 0.08, 0.52, 2, 0.02), M.titanium, [s * 0.74, 0.06, -0.14], [0, s * 0.12, 0]);
      }
      addMesh(sub, new RoundedBoxGeometry(0.28, 0.08, 0.09, 3, 0.03), M.coral, [0, 0.08, 0.15]);
      sub.rotation.set(0.08, 0, 0);
      g.add(sub);
      break;
    }
    case 13: { // DETECTIVE_HAT (3D deerstalker cap with front & back peaks)
      const sub = new THREE.Group();
      const tweedTex = canvasTex(256, 256, (ctx, w, h) => {
        ctx.fillStyle = '#c5a47e'; ctx.fillRect(0,0,w,h);
        ctx.strokeStyle = '#755336'; ctx.lineWidth = 4;
        for (let i = 0; i < w; i += 24) {
          ctx.beginPath(); ctx.moveTo(i,0); ctx.lineTo(i,h); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(0,i); ctx.lineTo(w,i); ctx.stroke();
        }
      });
      const tweed = new THREE.MeshStandardMaterial({ map: tweedTex, roughness: 0.65, metalness: 0.02 });
      addMesh(sub, new THREE.SphereGeometry(0.62, 24, 18, 0, Math.PI * 2, 0, Math.PI * 0.55), tweed, [0, -0.08, 0], [0, 0, 0], [1.02, 0.85, 1.05]);
      addMesh(sub, new THREE.CylinderGeometry(0.46, 0.54, 0.14, 24), tweed, [-0.30, -0.06, 0.34], [0.22, -0.4, 0.25], [1.0, 0.4, 0.72]);
      addMesh(sub, new THREE.CylinderGeometry(0.46, 0.54, 0.14, 24), tweed, [0.30, -0.06, -0.34], [-0.22, -0.4, -0.25], [1.0, 0.4, 0.72]);
      addMesh(sub, new THREE.TorusGeometry(0.10, 0.035, 10, 18), M.walnut, [-0.07, 0.46, 0], [0.4, 0, 0.4]);
      addMesh(sub, new THREE.TorusGeometry(0.10, 0.035, 10, 18), M.walnut, [0.07, 0.46, 0], [0.4, 0, -0.4]);
      sub.rotation.set(0.18, 0.28, 0);
      g.add(sub);
      break;
    }
    case 14: { // PIRATE_HAT (swept winged tricorne brim + gold trim + crisp silver star badge)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.SphereGeometry(0.46, 22, 16, 0, Math.PI * 2, 0, Math.PI * 0.48), M.navy, [0, 0.02, -0.02]);
      // Winged crimson upturned brim with arched silhouette
      addMesh(sub, new RoundedBoxGeometry(1.48, 0.44, 0.18, 4, 0.09), M.crimson, [0, 0.12, 0.20], [-0.14, 0, 0]);
      addMesh(sub, new RoundedBoxGeometry(1.52, 0.09, 0.22, 3, 0.03), M.gold, [0, 0.33, 0.18], [-0.14, 0, 0]);
      addMesh(sub, new THREE.OctahedronGeometry(0.15, 0), M.chrome, [0, 0.14, 0.33], [0, 0, 0.4], [1, 1, 0.45]);
      sub.rotation.set(0.14, 0, 0);
      g.add(sub);
      break;
    }
    case 15: { // OVERSIZED_GLASSES (wide turquoise & gold circular lenses fitted for DosCom's eyes)
      const sub = new THREE.Group();
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.TorusGeometry(0.32, 0.055, 16, 36), M.cyan, [s * 0.42, 0, 0.12], [0, s * -0.14, 0]);
        addMesh(sub, new THREE.TorusGeometry(0.28, 0.025, 12, 32), M.gold, [s * 0.42, 0, 0.15], [0, s * -0.14, 0]);
        addMesh(sub, new THREE.SphereGeometry(0.29, 22, 16), M.lensGlass, [s * 0.42, 0, 0.11], [0, s * -0.14, 0], [1, 1, 0.16]);
        addMesh(sub, new RoundedBoxGeometry(0.06, 0.06, 0.50, 2, 0.02), M.gold, [s * 0.72, 0.04, -0.12], [0, s * 0.12, 0]);
      }
      addMesh(sub, new THREE.TorusGeometry(0.12, 0.035, 12, 20, Math.PI), M.gold, [0, 0.02, 0.14], [0, 0, 0]);
      sub.rotation.set(0.10, 0, 0);
      g.add(sub);
      break;
    }
    case 16: { // PARTY_HORN
      const sub = new THREE.Group();
      addMesh(sub, new THREE.ConeGeometry(0.34, 1.05, 28, 1, true), M.coral, [0, 0, 0], [0, 0, Math.PI * 0.72]);
      addMesh(sub, new THREE.TorusGeometry(0.34, 0.045, 12, 28), M.gold, [0.42, 0.29, 0], [Math.PI * 0.5, 0.72, 0]);
      addMesh(sub, new THREE.CylinderGeometry(0.07, 0.08, 0.18, 16), M.gold, [-0.46, -0.32, 0], [0, 0, Math.PI * 0.72]);
      // Ribbon streamers bursting out
      addMesh(sub, new RoundedBoxGeometry(0.34, 0.05, 0.05, 2, 0.02), M.cyan, [0.64, 0.42, 0.05], [0, 0, 0.45]);
      addMesh(sub, new RoundedBoxGeometry(0.30, 0.05, 0.05, 2, 0.02), M.gold, [0.58, 0.56, -0.04], [0, 0, 0.92]);
      sub.rotation.set(0.14, 0.20, 0);
      g.add(sub);
      break;
    }
    case 17: { // TINY_PHONE
      const sub = new THREE.Group();
      addMesh(sub, new RoundedBoxGeometry(0.84, 1.38, 0.12, 4, 0.08), M.mint, [0, 0, 0]);
      addMesh(sub, new RoundedBoxGeometry(0.72, 1.12, 0.04, 3, 0.04), M.navy, [0, 0.03, 0.05]);
      addMesh(sub, new RoundedBoxGeometry(0.64, 1.00, 0.02, 2, 0.02), M.cyan, [0, 0.03, 0.065]);
      addMesh(sub, new THREE.CylinderGeometry(0.065, 0.065, 0.04, 16), M.coral, [0, -0.56, 0.06], [Math.PI * 0.5, 0, 0]);
      sub.rotation.set(0.14, -0.26, 0.08);
      g.add(sub);
      break;
    }
    case 18: { // UMBRELLA
      const sub = new THREE.Group();
      addMesh(sub, new THREE.SphereGeometry(0.76, 28, 16, 0, Math.PI * 2, 0, Math.PI * 0.44), M.tangerine, [0, 0.06, 0], [0, 0, 0], [1.05, 0.72, 1.05]);
      // Scalloped cream panels
      for (let i = 0; i < 4; i++) {
        addMesh(sub, new THREE.SphereGeometry(0.765, 10, 12, i * Math.PI * 0.5, Math.PI * 0.25, 0, Math.PI * 0.44), M.cream, [0, 0.06, 0], [0, 0, 0], [1.05, 0.72, 1.05]);
      }
      addMesh(sub, new THREE.CylinderGeometry(0.04, 0.04, 1.15, 14), M.chrome, [0, -0.05, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.14, 0.042, 12, 20, Math.PI * 1.15), M.walnut, [-0.14, -0.60, 0], [0, 0, Math.PI * 0.95]);
      addMesh(sub, new THREE.ConeGeometry(0.05, 0.14, 12), M.gold, [0, 0.62, 0]);
      sub.position.set(0.04, 0.06, 0);
      sub.rotation.set(0.14, 0.15, -0.10);
      g.add(sub);
      break;
    }
    case 19: { // FLASHLIGHT (angled +45°, yellow/teal cosmic vinyl body + bright cyan/warm lens)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.CylinderGeometry(0.19, 0.17, 0.72, 22), M.gold, [0, -0.22, 0]);
      addMesh(sub, new THREE.CylinderGeometry(0.28, 0.19, 0.28, 22), M.teal, [0, 0.24, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.28, 0.045, 12, 24), M.titanium, [0, 0.37, 0], [Math.PI * 0.5, 0, 0]);
      addMesh(sub, new THREE.CylinderGeometry(0.24, 0.24, 0.06, 22), M.cyan, [0, 0.36, 0]);
      addMesh(sub, new RoundedBoxGeometry(0.08, 0.18, 0.08, 2, 0.02), M.cyan, [0.18, -0.06, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.08, 0.025, 10, 16), M.titanium, [0, -0.61, 0]);
      sub.rotation.set(0.20, 0.25, -Math.PI * 0.25);
      sub.position.set(-0.04, -0.04, 0);
      g.add(sub);
      break;
    }
    case 20: { // DISCOVERY_FOSSIL (smooth sculpted ivory bone)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.CapsuleGeometry(0.13, 0.76, 12, 18), M.cream, [0, 0, 0], [0, 0, Math.PI * 0.5]);
      for (const sx of [-0.46, 0.46]) {
        addMesh(sub, new THREE.SphereGeometry(0.17, 16, 14), M.cream, [sx, 0.13, 0]);
        addMesh(sub, new THREE.SphereGeometry(0.17, 16, 14), M.cream, [sx, -0.13, 0]);
      }
      sub.rotation.set(0.16, 0.20, 0.65);
      g.add(sub);
      break;
    }
    case 21: { // DISCOVERY_COIN (gold coin with raised star emblem)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.CylinderGeometry(0.62, 0.62, 0.16, 32), M.gold, [0, 0, 0], [Math.PI * 0.5, 0, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.56, 0.06, 14, 32), M.brass, [0, 0, 0.06]);
      addMesh(sub, new THREE.TorusGeometry(0.56, 0.06, 14, 32), M.brass, [0, 0, -0.06]);
      addMesh(sub, new THREE.OctahedronGeometry(0.28, 0), M.chrome, [0, 0, 0.09], [0, 0, 0.4], [1, 1, 0.35]);
      sub.rotation.set(0.18, -0.28, 0);
      g.add(sub);
      break;
    }
    case 22: { // DISCOVERY_ROCK (faceted slate rock with glowing amethyst & emerald crystals)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.DodecahedronGeometry(0.50, 0), M.rock, [0, -0.06, 0], [0.3, 0.5, 0.2], [1.1, 0.9, 0.95]);
      addMesh(sub, new THREE.ConeGeometry(0.16, 0.56, 6), M.amethyst, [0.22, 0.36, 0.10], [0.2, 0, -0.42]);
      addMesh(sub, new THREE.ConeGeometry(0.14, 0.48, 6), M.emerald, [-0.28, 0.28, 0.18], [0.25, 0, 0.52]);
      addMesh(sub, new THREE.ConeGeometry(0.12, 0.40, 6), M.cyan, [-0.10, 0.44, -0.10], [-0.1, 0, 0.12]);
      sub.rotation.set(0.15, -0.2, 0);
      g.add(sub);
      break;
    }
    case 23: { // DISCOVERY_ARTIFACT (laced cosmic clay amphora vase)
      const sub = new THREE.Group();
      const pts = [
        new THREE.Vector2(0.0, -0.58), new THREE.Vector2(0.30, -0.58),
        new THREE.Vector2(0.46, -0.15), new THREE.Vector2(0.42, 0.18),
        new THREE.Vector2(0.22, 0.42), new THREE.Vector2(0.32, 0.56),
        new THREE.Vector2(0.26, 0.58)
      ];
      addMesh(sub, new THREE.LatheGeometry(pts, 28), M.stoneWarm);
      addMesh(sub, new THREE.TorusGeometry(0.44, 0.045, 12, 28), M.gold, [0, 0.02, 0], [Math.PI * 0.5, 0, 0]);
      addMesh(sub, new THREE.TorusGeometry(0.42, 0.04, 12, 28), M.teal, [0, -0.20, 0], [Math.PI * 0.5, 0, 0]);
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.TorusGeometry(0.16, 0.04, 10, 20), M.stoneWarm, [s * 0.42, 0.22, 0]);
      }
      sub.rotation.set(0.18, -0.24, 0);
      g.add(sub);
      break;
    }
    case 24: { // DISCOVERY_BUG (glossy vinyl ladybug)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.SphereGeometry(0.48, 24, 16, 0, Math.PI * 2, 0, Math.PI * 0.55), M.coral, [0, -0.06, 0], [0, 0, 0], [1.0, 0.9, 1.15]);
      addMesh(sub, new THREE.SphereGeometry(0.26, 20, 16), M.blackSpot, [0, -0.04, 0.44]);
      addMesh(sub, new THREE.SphereGeometry(0.08, 12, 10), M.blackSpot, [-0.18, 0.22, 0.06]);
      addMesh(sub, new THREE.SphereGeometry(0.09, 12, 10), M.blackSpot, [0.18, 0.20, -0.08]);
      addMesh(sub, new THREE.SphereGeometry(0.07, 12, 10), M.blackSpot, [-0.12, 0.16, -0.26]);
      for (const s of [-1, 1]) {
        addMesh(sub, new THREE.CapsuleGeometry(0.02, 0.16, 6, 8), M.blackSpot, [s * 0.14, 0.12, 0.64], [0.7, 0, s * -0.4]);
      }
      sub.rotation.set(0.32, 0.45, 0);
      g.add(sub);
      break;
    }
    case 25: { // DISCOVERY_GEM (faceted radiant amethyst crystal gem)
      const sub = new THREE.Group();
      addMesh(sub, new THREE.CylinderGeometry(0.42, 0.62, 0.30, 8), M.amethyst, [0, 0.34, 0]);
      addMesh(sub, new THREE.ConeGeometry(0.62, 0.78, 8), M.amethyst, [0, -0.20, 0], [Math.PI, 0, 0]);
      addMesh(sub, new THREE.OctahedronGeometry(0.28, 0), M.cyan, [0, 0.12, 0]);
      sub.rotation.set(0.22, 0.35, 0.10);
      g.add(sub);
      break;
    }
  }
  return g;
}

const root = new THREE.Group();
scene.add(root);
const fitBox = new THREE.Box3();
const fitSize = new THREE.Vector3();
const fitCenter = new THREE.Vector3();

window.__props = {
  renderProp(idx) {
    while (root.children.length > 0) root.remove(root.children[0]);
    const prop = buildProp(idx);
    root.add(prop);
    root.updateMatrixWorld(true);
    fitBox.setFromObject(prop);
    fitBox.getSize(fitSize);
    fitBox.getCenter(fitCenter);
    const maxDim = Math.max(fitSize.x, fitSize.y, 0.001);
    const normScale = 1.66 / maxDim; // ~79.5% of frustum width/height at z=3.9 (fov 30)
    prop.position.set(-fitCenter.x * normScale, -fitCenter.y * normScale, -fitCenter.z * normScale);
    prop.scale.setScalar(normScale);
    renderer.clear();
    renderer.render(scene, camera);
    return canvas.toDataURL('image/png').split(',')[1];
  }
};
window.__propsReady = true;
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
      if (rel.startsWith('node_modules/')) {
        filePath = path.join(ROOT, rel);
      } else if (rel.startsWith('assets/')) {
        filePath = path.join(ASSETS_DIR, rel.slice('assets/'.length));
      }
      if (!filePath || !fs.existsSync(filePath)) {
        res.writeHead(404);
        res.end('Not found');
        return;
      }
      const ext = path.extname(filePath);
      const mime = ext === '.js' ? 'application/javascript' : 'application/octet-stream';
      res.writeHead(200, { 'Content-Type': mime });
      fs.createReadStream(filePath).pipe(res);
    });
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, url: `http://127.0.0.1:${addr.port}/index.html` });
    });
  });
}

async function main() {
  fs.mkdirSync(path.dirname(OUT_SHEET), { recursive: true });
  const { server, url } = await startStaticServer();
  const browser = await chromium.launch({
    headless: true,
    args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-webgl', '--ignore-gpu-blocklist', '--no-sandbox']
  });

  try {
    const page = await browser.newPage({ viewport: { width: RENDER_SIZE, height: RENDER_SIZE } });
    page.on('pageerror', (err) => console.error('PROP PAGEERROR:', err));
    await page.goto(url, { waitUntil: 'networkidle' });
    await page.waitForFunction(() => window.__propsReady === true, { timeout: 60000 });

    const composites = [];
    const cells = [];
    for (let i = 0; i < 26; i++) {
      const b64 = await page.evaluate((idx) => window.__props.renderProp(idx), i);
      const rawBuf = Buffer.from(b64, 'base64');
      const resized = await sharp(rawBuf)
        .resize(CELL, CELL, { kernel: sharp.kernel.lanczos3 })
        .png()
        .toBuffer();
      cells.push(resized);
      composites.push({
        input: resized,
        left: (i % PROP_COLS) * CELL,
        top: Math.floor(i / PROP_COLS) * CELL
      });
      console.log(`Rendered 3D prop #${i}`);
    }

    await sharp({
      create: {
        width: PROP_COLS * CELL,
        height: PROP_ROWS * CELL,
        channels: 4,
        background: { r: 0, g: 0, b: 0, alpha: 0 }
      }
    })
      .composite(composites)
      .webp({ quality: 88, alphaQuality: 98, effort: 5 })
      .toFile(OUT_SHEET);
    console.log('Saved 3D-matched prop sheet to', OUT_SHEET);

    // Build a quick visual contact sheet preview of DosCom wearing key props
    const idleSheet = fs.existsSync(path.join(ROOT, 'rendered_sprites/sprites/body_r00.webp'))
      ? path.join(ROOT, 'rendered_sprites/sprites/body_r00.webp')
      : path.join(ASSETS_DIR, 'sprites/body_r00.webp');
    const eyesSheet = fs.existsSync(path.join(ROOT, 'rendered_sprites/sprites/eyes_r00.webp'))
      ? path.join(ROOT, 'rendered_sprites/sprites/eyes_r00.webp')
      : path.join(ASSETS_DIR, 'sprites/eyes_r00.webp');
    if (fs.existsSync(idleSheet) && fs.existsSync(eyesSheet)) {
      const baseBody = await sharp(idleSheet).extract({ left: 0, top: 0, width: 384, height: 384 }).png().toBuffer();
      const baseEyes = await sharp(eyesSheet).extract({ left: 0, top: 0, width: 384, height: 384 }).png().toBuffer();
      const charOnly = await sharp(baseBody).composite([{ input: baseEyes }]).png().toBuffer();

      const samples = [
        { name: 'SUNGLASSES', idx: 12, ox: 0.0, oy: -0.188, scale: 0.45, px: 0.5, py: 0.5 },
        { name: 'OVERSIZED', idx: 15, ox: 0.0, oy: -0.188, scale: 0.47, px: 0.5, py: 0.5 },
        { name: 'BINOCULARS', idx: 4, ox: 0.0, oy: -0.188, scale: 0.40, px: 0.5, py: 0.5 },
        { name: 'PARTY_HAT', idx: 10, ox: 0.0, oy: -0.425, scale: 0.30, px: 0.5, py: 0.5 },
        { name: 'PILOT_HAT', idx: 11, ox: 0.0, oy: -0.338, scale: 0.44, px: 0.5, py: 0.5 },
        { name: 'DETECTIVE', idx: 13, ox: 0.0, oy: -0.355, scale: 0.43, px: 0.5, py: 0.5 },
        { name: 'PIRATE_HAT', idx: 14, ox: 0.0, oy: -0.365, scale: 0.47, px: 0.5, py: 0.5 },
        { name: 'BOOMBOX', idx: 6, ox: 0.275, oy: 0.230, scale: 0.34, px: 0.5, py: 0.5 },
        { name: 'SWORD', idx: 3, ox: 0.195, oy: 0.055, scale: 0.38, px: 0.24, py: 0.78 },
        { name: 'FLASHLIGHT', idx: 19, ox: 0.195, oy: 0.055, scale: 0.30, px: 0.26, py: 0.68 },
        { name: 'BOOK', idx: 5, ox: 0.175, oy: 0.080, scale: 0.30, px: 0.5, py: 0.5 },
        { name: 'FISHING_ROD', idx: 0, ox: 0.205, oy: 0.045, scale: 0.44, px: 0.24, py: 0.78 },
      ];

      const tiles = [];
      for (let i = 0; i < samples.length; i++) {
        const s = samples[i];
        const drawSize = 384 * 0.725;
        const propPx = Math.round(drawSize * s.scale);
        const cx = 192;
        const cy = 192;
        const left = Math.round(cx + s.ox * drawSize - s.px * propPx);
        const top = Math.round(cy + s.oy * drawSize - s.py * propPx);
        const resizedProp = await sharp(cells[s.idx]).resize(propPx, propPx).png().toBuffer();
        const combined = await sharp(charOnly)
          .composite([{ input: resizedProp, left: Math.max(0, left), top: Math.max(0, top) }])
          .png()
          .toBuffer();
        tiles.push({ input: combined, left: (i % 4) * 384, top: Math.floor(i / 4) * 384 });
      }
      await sharp({
        create: { width: 4 * 384, height: 3 * 384, channels: 4, background: { r: 10, g: 16, b: 32, alpha: 255 } }
      })
        .composite(tiles)
        .png()
        .toFile(OUT_PREVIEW);
      console.log('Saved visual fit preview to', OUT_PREVIEW);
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
