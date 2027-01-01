/** 달과 가지(D-49): 폰 홈과 같은 장면. 그리는 규칙은 scene/scene.ts, 여기서는 크기·손길·피어나기를 맡습니다. */
import type { ComponentChildren } from "preact";
import { useEffect, useRef, useState } from "preact/hooks";
import { type Art, G, type SceneModel, artUrl, bloomCell, dayAt, dayPoint, drawScene, loadArt, loadScene } from "../scene/scene";

/** 어두운 테마인지. 시스템 테마가 바뀌면 다시 그립니다. */
export function useDark(): boolean {
  const q = window.matchMedia("(prefers-color-scheme: dark)");
  const [dark, set] = useState(q.matches);
  useEffect(() => { const f = () => set(q.matches); q.addEventListener("change", f); return () => q.removeEventListener("change", f); }, []);
  return dark;
}

/** 이 창에서 한 번 핀 장면은 탭을 오갈 때 다시 피우지 않습니다. */
const bloomed = new Set<string>();
const still = () => window.matchMedia("(prefers-reduced-motion: reduce)").matches;

export interface DayNote { title: string; amount: string; sub: string }

/** [note]가 없으면 보기만 하는 그림입니다(연결·잠금 화면). 그림을 못 받으면 [children]을 대신 보여 줍니다. */
export function Scene({ model, id, summary, note, onOpen, children }: {
  model: Omit<SceneModel, "dark">; id: string; summary: string; note?: (i: number) => DayNote; onOpen?: (i: number) => void; children?: ComponentChildren;
}) {
  const dark = useDark();
  const box = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const [width, setWidth] = useState(0);
  const [art, setArt] = useState<Art | "failed" | null>(null);
  const [pick, setPick] = useState(-1);
  const n = model.days.length;
  const birds = model.birds.map((b) => b.color).join();

  useEffect(() => {
    const el = box.current;
    if (!el) return;
    const o = new ResizeObserver(() => setWidth(Math.round(el.clientWidth)));
    o.observe(el);
    return () => o.disconnect();
  }, [art === "failed"]);
  useEffect(() => {
    let on = true;
    loadScene({ ...model, dark }).then((a) => { if (on) setArt(a); }, () => { if (on) setArt("failed"); });
    return () => { on = false; };
  }, [model.month, birds]);
  useEffect(() => setPick(-1), [id]);

  const s = width / G.fit;
  const x0 = Math.max(width / 2 + 13 - G.cx * s, width - G.w * s);
  const y0 = -G.top * s;
  const height = Math.round((G.bottom - G.top) * s);

  useEffect(() => {
    const c = canvas.current;
    if (!c || !width || !art || art === "failed" || art.birds.length !== model.birds.length) return;
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    c.width = Math.round(width * dpr); c.height = Math.round(height * dpr);
    const g = c.getContext("2d");
    if (!g) return;
    const draw = (p: number) => {
      g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, width, height); g.translate(x0, y0);
      drawScene(g, art, { ...model, dark }, s, p, pick);
    };
    if (bloomed.has(id) || still()) { bloomed.add(id); draw(1); return; }
    let frame = 0, t0 = 0;
    const tick = (t: number) => {
      t0 ||= t;
      const p = Math.min(1, (t - t0) / 1700);
      draw(p);
      if (p < 1) frame = requestAnimationFrame(tick); else bloomed.add(id);
    };
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [art, width, dark, model, pick, id]);

  if (art === "failed") return <>{children}</>;
  const at = (e: PointerEvent | MouseEvent) => {
    const r = canvas.current!.getBoundingClientRect();
    return dayAt((e.clientX - r.left - x0) / s, (e.clientY - r.top - y0) / s, n);
  };
  const d = note && pick >= 0 && pick < n ? note(pick) : null;
  // 글 판은 새를 덮지 않게 달 가운데보다 조금 위에 놓습니다.
  const r = G.moonR * s * 0.74;
  const [tx, ty] = dayPoint(Math.min(Math.max(model.today, 0), n - 1), n);
  const k = (G.r - 56) / G.r;
  return (
    <div class="scene" ref={box} style={{ height: `${height}px` }}>
      <canvas ref={canvas} role="img" aria-label={summary} style={{ width: `${width}px`, height: `${height}px`, cursor: d ? "pointer" : "default" }}
        onPointerMove={note && ((e) => { const i = at(e); if (i >= 0 && i !== pick) setPick(i); })}
        onPointerLeave={note && (() => setPick(-1))}
        onClick={note && ((e) => { const i = at(e); const j = i >= 0 ? i : pick; if (j >= 0) onOpen?.(j); })} />
      {note && art && model.today >= 0 && model.today < n && (
        <span class="scene-today" style={{ left: `${x0 + (G.cx + (tx - G.cx) * k) * s}px`, top: `${y0 + (G.cy + (ty - G.cy) * k) * s}px` }}>오늘</span>
      )}
      {d && (
        <div class="scene-note" style={{ left: `${x0 + G.moonX * s - r}px`, top: `${y0 + (G.moonY - G.moonR * 0.2) * s - r}px`, width: `${r * 2}px`, height: `${r * 2}px` }}>
          <span>{d.title}</span><b>{d.amount}</b><small>{d.sub}</small>
        </div>
      )}
    </div>
  );
}

/** 그림 시트에서 한 칸만 배경으로. 장식이라 화면 읽기에서는 말하지 않습니다. */
function Sprite({ name, cell, cols, col, row, size, cls = "" }: { name: string; cell: number; cols: number; col: number; row: number; size: number; cls?: string }) {
  const k = size / cell;
  return <span aria-hidden="true" class={`sprite ${cls}`} style={{
    width: `${size}px`, height: `${size}px`, backgroundImage: `url(${artUrl(name)})`,
    backgroundSize: `${cols * cell * k}px auto`, backgroundPosition: `${-col * size}px ${-row * size}px`,
  }} />;
}

/** 식구의 새. 구성원 색 번호가 새의 종류입니다. */
export const Bird = ({ color, size }: { color: number; size: number }) =>
  <span class={`bird m${((color % 6) + 6) % 6}`} style={{ width: `${size}px`, height: `${size}px` }}><Sprite name={`scene_bird_${((color % 6) + 6) % 6}`} cell={256} cols={4} col={0} row={0} size={Math.round(size * 1.34)} /></span>;

/** 달력 칸의 꽃: 홈의 가지와 같은 규칙으로 그날 쓴 만큼 큽니다. */
export function DayBloom({ month, spent, day, sizeBase }: { month: number; spent: number; day: number; sizeBase: number }) {
  if (spent <= 0) return null;
  const { col, row, b } = bloomCell(spent, sizeBase, day);
  return <Sprite cls="bloom" name={`scene_flower_${String(month).padStart(2, "0")}`} cell={212} cols={3} col={col} row={row} size={Math.round(18 + 24 * (b / 1.2))} />;
}

/** 나이테: 나무를 가로로 벤 면에 몫의 색을 곱합니다. 그림이 없으면 색 고리만 보입니다. */
export function Rings({ values, size, children }: { values: [string, number][]; size: number; children?: ComponentChildren }) {
  const dark = useDark();
  const ref = useRef<HTMLCanvasElement>(null);
  const [wood, setWood] = useState<HTMLImageElement | null>(null);
  useEffect(() => { let on = true; loadArt("scene_wood").then((i) => { if (on) setWood(i); }, () => undefined); return () => { on = false; }; }, []);
  useEffect(() => {
    const c = ref.current, g = c?.getContext("2d");
    if (!c || !g) return;
    const dpr = Math.min(2, window.devicePixelRatio || 1), out = size / 2, edge = out * 0.945, inner = out * 0.56, mid = (edge + inner) / 2, band = edge - inner;
    c.width = c.height = Math.round(size * dpr);
    g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, size, size);
    const css = getComputedStyle(c), total = values.reduce((n, [, v]) => n + v, 0) || 1;
    if (wood) {
      g.drawImage(wood, 0, 0, size, size);
      if (dark) { g.globalCompositeOperation = "source-atop"; g.fillStyle = "rgba(7,31,35,.24)"; g.fillRect(0, 0, size, size); }
      g.globalCompositeOperation = "multiply";
    }
    g.lineWidth = band;
    const gap = values.length > 1 ? 0.0096 : 0;
    let a = -Math.PI / 2;
    for (const [color, v] of values) {
      const w = (v / total) * Math.PI * 2;
      if (w > gap * 2) { g.beginPath(); g.strokeStyle = css.getPropertyValue(color); g.arc(out, out, mid, a + gap, a + w - gap); g.stroke(); }
      a += w;
    }
    g.globalCompositeOperation = "source-over";
    g.globalAlpha = dark ? 0.95 : 0.86; g.fillStyle = css.getPropertyValue("--surface"); g.beginPath(); g.arc(out, out, inner, 0, 7); g.fill();
    g.globalAlpha = 0.18; g.lineWidth = 1; g.strokeStyle = "#000"; g.stroke(); g.globalAlpha = 1;
  }, [wood, dark, size, values]);
  return <div class="rings" style={{ width: `${size}px`, height: `${size}px` }}><canvas ref={ref} style={{ width: `${size}px`, height: `${size}px` }} /><div class="rings-mid">{children}</div></div>;
}
