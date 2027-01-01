// 홈 장면 — 이번 달이 달 하나, 가지 하나로 보인다.
// 가지의 마디 하나가 하루이고, 꽃은 그날 쓴 만큼 크다. 달의 밝은 넓이가 더 쓸 수 있는 돈이다.
// 안드로이드의 ui/scene/MoonScene.kt 와 같은 좌표·규칙을 쓴다. 한쪽을 고치면 다른 쪽도 고친다.

export interface SceneDay {
  /** 그날 쓴 돈 */
  spent: number;
  /** 그날 들어온 돈 */
  income: number;
  /** 그날 나갈 고정지출이 있는지(앞날만) */
  planned: boolean;
}
export interface SceneModel {
  days: SceneDay[];
  /** 오늘이 몇 번째 날인지(0부터). 지난 달이면 days.length, 오지 않은 달이면 -1 */
  today: number;
  /** 달에서 밝은 몫과 고정지출 몫(0~1). 나머지가 쓴 몫이다 */
  free: number;
  reserved: number;
  month: number;
  birds: { color: number; sings: boolean }[];
  eggs: number[];
  dark: boolean;
}

/** 그림(scene_ring) 안의 좌표. 단위는 원본 픽셀이다. */
export const G = {
  w: 1244, h: 1024, cx: 507.5, cy: 518.7, r: 447.9,
  from: 47, to: 308,
  moonX: 506, moonY: 474, moonR: 322,
  nestX: 527, nestY: 782, nestFront: [290, 700, 430, 300] as const,
  /** 너비 1 이 몇 단위인지: 화면 폭에 맞출 때 쓴다 */
  fit: 1165, top: -150, bottom: 1000,
};

/** 마디(0부터)의 각도. 6시에서 시계 방향으로 잰다. */
export function dayAngle(i: number, n: number): number {
  return n <= 1 ? G.from : G.from + ((G.to - G.from) * i) / (n - 1);
}
export function dayPoint(i: number, n: number): [number, number] {
  const t = (dayAngle(i, n) * Math.PI) / 180;
  return [G.cx - Math.sin(t) * G.r, G.cy + Math.cos(t) * G.r];
}
/** 누른 자리에서 가장 가까운 날. 고리에서 멀면 -1 */
export function dayAt(x: number, y: number, n: number): number {
  const dx = x - G.cx, dy = y - G.cy, d = Math.hypot(dx, dy);
  if (d < G.r - 110 || d > G.r + 150) return -1;
  const a = ((Math.atan2(-dx, dy) * 180) / Math.PI + 360) % 360;
  const step = (G.to - G.from) / Math.max(1, n - 1);
  const i = Math.round((a - G.from) / step);
  return i < 0 || i >= n ? -1 : i;
}

/** 꽃 크기의 기준이 되는 금액. 월세 한 번에 나머지가 다 작아지지 않게 가장 큰 날 대신 위쪽 날을 쓴다. */
export function sizeRef(days: SceneDay[]): number {
  const v = days.map((d) => d.spent).filter((x) => x > 0).sort((a, b) => a - b);
  if (!v.length) return 1;
  return Math.max(1, v[Math.min(v.length - 1, Math.floor(v.length * 0.8))]);
}
/** 0~1.2. 넓이가 금액에 비례하도록 제곱근을 쓴다. */
export const bloom = (spent: number, ref: number) => Math.min(1.2, Math.sqrt(spent / ref));

/** 쓴 날의 꽃: 시트의 칸, 크기 배율, 핀 정도. */
export function bloomCell(spent: number, ref: number, i: number): { col: number; row: number; k: number; b: number } {
  const b = bloom(spent, ref);
  if (b > 0.72) return { row: 0, col: Math.floor((jitter(i, 2) + 1) * 1.4999), k: 0.62 + 0.42 * b, b };
  return b > 0.42 ? { row: 1, col: 0, k: 0.72 + 0.5 * b, b } : { row: 1, col: 1, k: 0.7 + 0.5 * b, b };
}

/** 같은 날이면 늘 같은 값이 나오는 흩뜨리기(-1~1) */
export function jitter(i: number, salt: number): number {
  const s = Math.sin(i * 12.9898 + salt * 78.233) * 43758.5453;
  return (s - Math.floor(s)) * 2 - 1;
}

const art = import.meta.glob('./art/*.webp', { eager: true, query: '?url', import: 'default' }) as Record<string, string>;
export const artUrl = (name: string) => art[`./art/${name}.webp`];
const cache = new Map<string, Promise<HTMLImageElement>>();
export function loadArt(name: string): Promise<HTMLImageElement> {
  let p = cache.get(name);
  if (!p) {
    p = new Promise((ok, no) => {
      const i = new Image();
      i.onload = () => ok(i);
      i.onerror = () => { cache.delete(name); no(new Error(name)); };
      i.src = artUrl(name);
    });
    cache.set(name, p);
  }
  return p;
}

export interface Art {
  ring: HTMLImageElement; light: HTMLImageElement; nest: HTMLImageElement; moon: HTMLImageElement;
  gold: HTMLImageElement; flower: HTMLImageElement; birds: HTMLImageElement[];
}
export async function loadScene(m: SceneModel): Promise<Art> {
  const [ring, light, nest, moon, gold, flower, ...birds] = await Promise.all([
    loadArt('scene_ring'), loadArt('scene_ring_light'), loadArt('scene_nest_front'), loadArt('scene_moon'),
    loadArt('scene_gold'), loadArt('scene_flower_' + String(m.month).padStart(2, '0')),
    ...m.birds.map((b) => loadArt('scene_bird_' + (b.color % 6))),
  ]);
  return { ring, light, nest, moon, gold, flower, birds };
}

const layer = (w: number, h: number) => {
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.round(w)); c.height = Math.max(1, Math.round(h));
  return c;
};

/** 달 표면의 높낮이를 흉내 낸 값(밝기)으로 밝고 어두운 경계를 거칠게 만든다. */
let relief: Float32Array | null = null;
const MASK = 200;
function moonRelief(moon: HTMLImageElement): Float32Array {
  if (relief) return relief;
  const c = layer(MASK, MASK), g = c.getContext('2d', { willReadFrequently: true })!;
  g.drawImage(moon, 0, 0, MASK, MASK);
  const d = g.getImageData(0, 0, MASK, MASK).data;
  relief = new Float32Array(MASK * MASK);
  for (let i = 0; i < relief.length; i++) relief[i] = d[i * 4 + 1] / 255 - 0.75;
  return relief;
}
/** 왼쪽부터 f 만큼의 넓이가 밝은 달의 가림판 */
function phaseMask(f: number, moon: HTMLImageElement, soft: number): HTMLCanvasElement {
  const c = layer(MASK, MASK), g = c.getContext('2d')!, im = g.createImageData(MASK, MASK), rel = moonRelief(moon);
  const k = 2 * Math.min(1, Math.max(0, f)) - 1;
  for (let y = 0, i = 0; y < MASK; y++) {
    const v = ((y + 0.5) / MASK) * 2 - 1, half = Math.sqrt(Math.max(0, 1 - v * v));
    for (let x = 0; x < MASK; x++, i++) {
      const u = ((x + 0.5) / MASK) * 2 - 1;
      const e = f >= 1 ? 1 : f <= 0 ? 0 : (k * half - u + rel[i] * 0.10) / soft + 0.5;
      im.data[i * 4 + 3] = 255 * Math.min(1, Math.max(0, e));
    }
  }
  g.putImageData(im, 0, 0);
  return c;
}

const tints = new WeakMap<HTMLImageElement, Map<string, HTMLCanvasElement>>();
/** 그림에 색을 곱한다(밤에는 푸르게 가라앉힌다). 같은 그림·같은 색은 한 번만 만든다. */
function tinted(img: HTMLImageElement, color: string): HTMLCanvasElement {
  const made = tints.get(img) ?? new Map<string, HTMLCanvasElement>();
  tints.set(img, made);
  const had = made.get(color);
  if (had) return had;
  const c = layer(img.width, img.height), g = c.getContext('2d')!;
  g.drawImage(img, 0, 0);
  g.globalCompositeOperation = 'multiply'; g.fillStyle = color; g.fillRect(0, 0, c.width, c.height);
  g.globalCompositeOperation = 'destination-in'; g.drawImage(img, 0, 0);
  made.set(color, c);
  return c;
}

export const TONE = {
  dark: { ring: '#6f8a92', flower: '#dfe3ee', bird: '#cfd6e2', nest: '#8b8f8c', light: 0.95, shade: '#0c2f36', mid: '#6d8f92', glow: '255,233,180', glowA: 0.34 },
  light: { ring: '#f4e6dc', flower: '#ffffff', bird: '#ffffff', nest: '#fff4ea', light: 0.55, shade: '#7fb0b3', mid: '#c9d2c4', glow: '255,246,222', glowA: 0.75 },
};

/** 새가 앉는 자리(발이 닿는 점). 둥지 안은 둘(셋)까지, 나머지는 굵은 가지 위. */
export function perches(n: number): { x: number; y: number; nest: boolean; flip: boolean }[] {
  const nest = (x: number, flip: boolean) => ({ x, y: 836, nest: true, flip });
  const limb = (x: number, y: number, flip: boolean) => ({ x, y, nest: false, flip });
  const out = n <= 1 ? [nest(500, true)] : n <= 4 ? [nest(434, true), nest(624, false)] : [nest(430, true), nest(528, true), nest(626, false)];
  for (const p of [limb(800, 872, false), limb(912, 850, false), limb(1010, 838, false)]) if (out.length < n) out.push(p);
  return out.slice(0, n);
}

const ease = (t: number) => 1 - Math.pow(1 - Math.min(1, Math.max(0, t)), 3);
const back = (t: number) => { const u = Math.min(1, Math.max(0, t)) - 1; return 1 + 2.2 * u * u * u + 1.2 * u * u; };

/**
 * 장면을 그린다. 원점은 그림 좌표이고 s 는 단위당 픽셀이다.
 * p 는 피어나는 정도(0~1), pick 은 손가락이 닿은 날(-1 이면 없음).
 */
export function drawScene(g: CanvasRenderingContext2D, a: Art, m: SceneModel, s: number, p: number, pick = -1) {
  const t = m.dark ? TONE.dark : TONE.light, n = m.days.length;
  const open = ease(p / 0.8), free = 1 - (1 - m.free) * open, res = m.reserved * open;
  g.save(); g.scale(s, s);

  // 달무리
  const lit = 0.45 + 0.55 * free, hx = G.moonX - (1 - free) * G.moonR * 0.35;
  const halo = g.createRadialGradient(hx, G.moonY, G.moonR * 0.7, hx, G.moonY, G.moonR * 2.1);
  halo.addColorStop(0, `rgba(${t.glow},${t.glowA * lit})`);
  halo.addColorStop(0.25, `rgba(${t.glow},${t.glowA * lit * 0.5})`);
  halo.addColorStop(0.55, `rgba(${t.glow},${t.glowA * lit * 0.14})`);
  halo.addColorStop(1, `rgba(${t.glow},0)`);
  g.fillStyle = halo; g.fillRect(G.moonX - G.moonR * 2.6, G.moonY - G.moonR * 2.3, G.moonR * 5.2, G.moonR * 4.6);

  // 달: 어두운 바탕(쓴 몫) 위에 고정지출 몫, 그 위에 밝은 몫
  const d = Math.round(G.moonR * 2 * s), mx = G.moonX - G.moonR, my = G.moonY - G.moonR, D = G.moonR * 2;
  const part = (mask: HTMLCanvasElement | null, color: string | null, alpha: number) => {
    const c = layer(d, d), q = c.getContext('2d')!;
    q.drawImage(a.moon, 0, 0, d, d);
    if (color) { q.globalCompositeOperation = 'multiply'; q.fillStyle = color; q.fillRect(0, 0, d, d); q.globalCompositeOperation = 'destination-in'; q.drawImage(a.moon, 0, 0, d, d); }
    if (mask) { q.globalCompositeOperation = 'destination-in'; q.drawImage(mask, 0, 0, d, d); }
    g.globalAlpha = alpha; g.drawImage(c, mx, my, D, D); g.globalAlpha = 1;
  };
  part(null, t.shade, m.dark ? 1 : 0.62);
  if (res > 0.004) part(phaseMask(free + res, a.moon, 0.035), t.mid, m.dark ? 0.9 : 0.9);
  part(phaseMask(free, a.moon, 0.05), null, 1);

  // 가지
  g.drawImage(tinted(a.ring, t.ring), 0, 0);
  g.globalCompositeOperation = 'lighter'; g.globalAlpha = t.light * lit; g.drawImage(a.light, 0, 0);
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;

  // 새와 알
  const spots = perches(m.birds.length), bt = m.birds.map((_, i) => tinted(a.birds[i], t.bird));
  const bird = (i: number) => {
    const q = spots[i], size = 240, pose = m.birds[i].sings ? 1 : 0;
    const flip = pose === 1 ? !q.flip : q.flip; // 노래하는 그림은 원래 오른쪽을 본다
    g.save(); g.translate(q.x, q.y + 4); if (flip) g.scale(-1, 1);
    g.drawImage(bt[i], pose * 256, 0, 256, 256, -size / 2, -size, size, size); g.restore();
  };
  spots.forEach((q, i) => { if (q.nest) bird(i); });
  const gold = tinted(a.gold, m.dark ? '#e9e4da' : '#ffffff'), eggs = m.eggs.slice(0, 3);
  eggs.forEach((e, i) => {
    const x = G.nestX + (i - (eggs.length - 1) / 2) * 62, k = e >= 1 ? 2 : e >= 0.34 ? 1 : 0;
    g.drawImage(gold, k * 200, 0, 200, 200, x - 58, 752 - (i === 1 && eggs.length === 3 ? 6 : 0), 116, 116);
  });
  const [nx, ny, nw, nh] = G.nestFront;
  g.drawImage(tinted(a.nest, t.ring), nx, ny, nw, nh);

  // 하루하루
  const ref = sizeRef(m.days), fl = tinted(a.flower, t.flower);
  const order = m.days.map((_, i) => i).sort((x, y) => m.days[x].spent - m.days[y].spent);
  for (const i of order) {
    const day = m.days[i], [x, y] = dayPoint(i, n), th = (dayAngle(i, n) * Math.PI) / 180;
    const past = i <= m.today, grow = back((p * 1.35 - (i / n) * 0.75) / 0.6);
    // 바깥을 보되 위로 조금 더 자란다
    let ux = -Math.sin(th), uy = Math.cos(th) - (Math.abs(ux) > 0.6 ? 0.95 : 0.6); const L = Math.hypot(ux, uy) || 1; ux /= L; uy /= L;
    let rot = Math.atan2(ux, -uy) + jitter(i, 1) * 0.28;
    let col = 2, row = 2, k = 0.9; // 눈
    if (past) {
      if (day.spent > 0) ({ col, row, k } = bloomCell(day.spent, ref, i));
      else { row = 2; col = jitter(i, 3) > 0 ? 0 : 1; k = 0.82; }
    } else if (day.planned) { row = 1; col = 2; k = 0.74; }
    if (i === pick) k *= 1.16;
    const size = 212 * k * (past ? grow : 1);
    if (size <= 1) continue;
    g.save(); g.translate(x, y); g.rotate(rot);
    g.drawImage(fl, col * 212, row * 212, 212, 212, -size / 2, -size * (208 / 212), size, size); g.restore();
    if (past && day.income > 0) {
      const f = 150 * grow; g.save(); g.translate(x - ux * 8, y + 2);
      g.drawImage(gold, 2 * 200, 200, 200, 200, -f / 2, -f * 0.02, f, f); g.restore();
    }
  }
  spots.forEach((q, i) => { if (!q.nest) bird(i); });

  // 오늘
  if (m.today >= 0 && m.today < n && p > 0.6) {
    const [x, y] = dayPoint(m.today, n), q = (p - 0.6) / 0.4, r = 66;
    const h = g.createRadialGradient(x, y, 0, x, y, r);
    h.addColorStop(0, `rgba(255,214,120,${0.9 * q})`); h.addColorStop(0.3, `rgba(255,196,92,${0.42 * q})`); h.addColorStop(1, 'rgba(255,190,80,0)');
    g.fillStyle = h; g.fillRect(x - r, y - r, r * 2, r * 2);
    g.fillStyle = m.dark ? '#fff3cf' : '#ffffff'; g.beginPath(); g.arc(x, y, 13, 0, 7); g.fill();
    g.fillStyle = '#e59a12'; g.beginPath(); g.arc(x, y, 8, 0, 7); g.fill();
  }
  g.restore();
}
