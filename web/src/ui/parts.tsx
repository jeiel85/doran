/** 여러 화면이 함께 쓰는 작은 조각. */
import type { ComponentChildren } from "preact";
import { useEffect, useState } from "preact/hooks";
import { dayOf, parseDay, weekday } from "../core/date";
import { num } from "../core/fmt";
import { blobAad } from "../crypto/crypto";
import type { Category, Kind } from "../ledger/model";
import type { LedgerState } from "../ledger/state";
import type { Engine } from "../sync/engine";

const WEEK = ["일", "월", "화", "수", "목", "금", "토"];

export function dateLabel(ms: number) {
  const d = dayOf(ms);
  const { m, d: dd } = parseDay(d);
  return `${m}.${String(dd).padStart(2, "0")} (${WEEK[weekday(d)]})`;
}
export function timeLabel(ms: number) {
  const t = new Date(ms);
  return `${String(t.getHours()).padStart(2, "0")}:${String(t.getMinutes()).padStart(2, "0")}`;
}

export function CatIcon({ cat, size = 28 }: { cat?: Category; size?: number }) {
  const icon = cat?.icon ?? "etc";
  return <img class="cat-icon" src={`art/art_cat_${icon}.webp`} alt="" width={size} height={size}
    onError={(e) => { (e.currentTarget as HTMLImageElement).src = "art/art_cat_etc.webp"; }} />;
}

/** 이름 첫 글자를 담은 동그라미(폰의 Initial). 색 번호가 없으면 회색입니다. */
export const Initial = ({ name, color, size = 28 }: { name: string; color: number | null; size?: number }) =>
  <span class={`initial m${(((color ?? 5) % 6) + 6) % 6}`} aria-hidden="true" style={{ width: `${size}px`, height: `${size}px`, fontSize: `${Math.round(size * 0.44)}px` }}>{[...name][0] ?? "?"}</span>;

/** 카테고리 도넛. 조각 색은 옆 막대와 같은 순서입니다(c0~c9). */
export function Donut({ values, size, children }: { values: number[]; size: number; children?: ComponentChildren }) {
  const total = values.reduce((n, v) => n + v, 0) || 1, r = 84, len = 2 * Math.PI * r, gap = values.length > 1 ? 3 : 0;
  let at = 0;
  return (
    <div class="donut" style={{ width: `${size}px`, height: `${size}px` }}>
      <svg viewBox="0 0 200 200" aria-hidden="true">
        {values.map((v, i) => {
          const w = (v / total) * len, from = at;
          at += w;
          return w > gap && <circle key={i} class={`c${i % 10}`} cx="100" cy="100" r={r} stroke-dasharray={`${w - gap} ${len}`} stroke-dashoffset={-from} />;
        })}
      </svg>
      <div class="donut-mid">{children}</div>
    </div>
  );
}

export function Amount({ kind, value, strike }: { kind: Kind; value: number; strike?: boolean }) {
  const sign = kind === "e" ? "-" : kind === "i" ? "+" : "";
  return <span class={`amt k-${kind}${strike ? " strike" : ""}`}>{sign}{num(value)}</span>;
}

/** 종류에 맞는 카테고리를 상위 → 하위 순으로(하위는 들여 씀). 숨긴 것은 지금 고른 것만. */
export function categoryOptions(s: LedgerState, kind: Kind, current?: string | null) {
  const list = [...s.categories.values()].filter((c) => c.kind === kind && (!c.hidden || c.id === current));
  const tops = list.filter((c) => !c.parentId || !s.categories.has(c.parentId)).sort((a, b) => a.order - b.order);
  const out: { id: string; label: string }[] = [];
  for (const t of tops) {
    out.push({ id: t.id, label: t.name });
    for (const ch of list.filter((c) => c.parentId === t.id).sort((a, b) => a.order - b.order)) out.push({ id: ch.id, label: `　${ch.name}` });
  }
  return out;
}

export function Modal({ title, onClose, children, wide }: { title: string; onClose: () => void; children: ComponentChildren; wide?: boolean }) {
  useEffect(() => {
    const k = (e: KeyboardEvent) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  }, [onClose]);
  return (
    <div class="scrim" onPointerDown={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div class={`modal${wide ? " wide" : ""}`} role="dialog" aria-modal="true" aria-label={title}>
        <header><h2>{title}</h2><button class="icon-btn" aria-label="닫기" onClick={onClose}>✕</button></header>
        {children}
      </div>
    </div>
  );
}

/** 영수증 사진(D-12): 서버의 봉투를 받아 가구 키로 풀어 보여 줍니다. PC에는 저장하지 않습니다. */
export function Receipt({ engine, id }: { engine: Engine; id: string }) {
  const [url, setUrl] = useState<string | null>(null);
  const [state, setState] = useState<"loading" | "ok" | "missing">("loading");
  const [big, setBig] = useState(false);
  useEffect(() => {
    let alive = true;
    let made: string | null = null;
    (async () => {
      try {
        const env = await engine.relay.getBlob(engine.session.spaceId, id);
        const plain = await engine.hk.open(env, blobAad(id));
        if (!plain) throw new Error("open");
        made = URL.createObjectURL(new Blob([plain], { type: "image/jpeg" }));
        if (alive) { setUrl(made); setState("ok"); }
      } catch {
        if (alive) setState("missing");
      }
    })();
    return () => { alive = false; if (made) URL.revokeObjectURL(made); };
  }, [engine, id]);
  if (state === "loading") return <div class="receipt ph">사진 받는 중…</div>;
  if (state === "missing" || !url) return <div class="receipt ph">사진을 받지 못했어요(아직 폰에서 올리지 않았을 수 있어요)</div>;
  return (
    <>
      <button type="button" class="receipt" onClick={() => setBig(true)} aria-label="영수증 크게 보기"><img src={url} alt="영수증" /></button>
      {big && <div class="scrim photo" onClick={() => setBig(false)}><img src={url} alt="영수증" /></div>}
    </>
  );
}
