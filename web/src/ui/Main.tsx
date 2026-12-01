import { useEffect, useMemo, useState } from "preact/hooks";
import { type YM, addMonths, todayDay } from "../core/date";
import { relative, won } from "../core/fmt";
import type { Secrets } from "../crypto/vault";
import { type Period, current, entries, expense, income, period, viewStart } from "../ledger/stats";
import type { Engine } from "../sync/engine";
import type { OpStore } from "../sync/store";
import { BudgetView } from "./BudgetView";
import { CalendarView } from "./CalendarView";
import { LedgerView } from "./LedgerView";
import { SettingsView } from "./SettingsView";
import { StatsView } from "./StatsView";
import { TxnDialog } from "./TxnDialog";

export type Tab = "list" | "calendar" | "stats" | "budget" | "settings";
const TABS: [Tab, string][] = [["list", "내역"], ["calendar", "달력"], ["stats", "통계"], ["budget", "예산"], ["settings", "설정"]];

export interface Ctx {
  engine: Engine;
  me: string | null;
  p: Period;
  ym: YM;
  openTxn: (id: string | "new", preset?: { at?: number }) => void;
}

export function Main({ engine, secrets, store, onLock, onDisconnect, onForget }: {
  engine: Engine; secrets: Secrets; store: OpStore; onLock: () => void; onDisconnect: () => Promise<void>; onForget: () => Promise<void>;
}) {
  const [, force] = useState(0);
  useEffect(() => engine.subscribe(() => force((n) => n + 1)), [engine]);
  const [tab, setTab] = useState<Tab>(() => {
    const h = location.hash.slice(1) as Tab;
    return TABS.some(([t]) => t === h) ? h : "list";
  });
  useEffect(() => { history.replaceState(null, "", `#${tab}`); }, [tab]);
  useEffect(() => {
    const on = () => { const h = location.hash.slice(1) as Tab; if (TABS.some(([t]) => t === h)) setTab(h); };
    window.addEventListener("hashchange", on);
    return () => window.removeEventListener("hashchange", on);
  }, []);
  const [mine, setMine] = useState(0);
  useEffect(() => { void store.getMeta<number>("monthStart").then((v) => setMine(v ?? 0)); }, [store]);
  const s = engine.state;
  const start = viewStart(s, mine);
  const [offset, setOffset] = useState(0);
  const base = current(s, todayDay(), start).label;
  const ym = addMonths(base, offset);
  const p = period(ym, start);
  const [dialog, setDialog] = useState<{ id: string | "new"; at?: number } | null>(null);

  // 보이는 동안 1분마다, 다시 볼 때 바로 받습니다. 폰이 올리면 중계가 폰들은 깨우지만 PC는 깨울 수 없어서요.
  useEffect(() => {
    const tick = () => { if (document.visibilityState === "visible") void engine.sync(); };
    const t = window.setInterval(tick, 60_000);
    document.addEventListener("visibilitychange", tick);
    window.addEventListener("online", tick);
    return () => { window.clearInterval(t); document.removeEventListener("visibilitychange", tick); window.removeEventListener("online", tick); };
  }, [engine]);

  const e = useMemo(() => entries(s, p, secrets.memberId), [s, p.key, p.start, secrets.memberId]);
  const out = expense(e);
  const inn = income(e);
  const ctx: Ctx = { engine, me: secrets.memberId, p, ym, openTxn: (id, preset) => setDialog({ id, at: preset?.at }) };
  const st = engine.status;
  const meName = s.member(secrets.memberId)?.name;

  return (
    <div class="shell">
      <header class="top">
        <div class="brand"><img src="icon-192.png" alt="" width="28" height="28" />{s.household.name}<span class="muted small">· {meName ?? "?"}의 PC</span></div>
        <nav class="month" aria-label="달 고르기">
          <button class="icon-btn" aria-label="지난달" onClick={() => setOffset(offset - 1)}>‹</button>
          <button class="month-label" onClick={() => setOffset(0)} title="이번 달로">
            {ym.y}년 {ym.m}월{start !== 1 && <span class="muted small"> ({p.start.slice(5).replace("-", ".")}~)</span>}
          </button>
          <button class="icon-btn" aria-label="다음달" onClick={() => setOffset(offset + 1)}>›</button>
        </nav>
        <div class="top-actions">
          <SyncPill status={st} onClick={() => void engine.sync()} />
          <button class="btn primary" onClick={() => setDialog({ id: "new" })}>+ 내역 넣기</button>
          <button class="btn" onClick={onLock}>잠그기</button>
        </div>
      </header>
      {st.phase === "removed" && (
        <div class="banner danger">{st.message}
          <button class="btn danger small" onClick={() => void onForget()}>이 PC의 사본 지우기</button></div>
      )}
      <div class="summary">
        <div><span>쓴 돈</span><b class="k-e">{won(out)}</b></div>
        <div><span>들어온 돈</span><b class="k-i">{won(inn)}</b></div>
        <div><span>남은 돈</span><b>{won(inn - out)}</b></div>
      </div>
      <nav class="tabs" role="tablist">
        {TABS.map(([t, label]) => (
          <button key={t} role="tab" aria-selected={tab === t} class={tab === t ? "on" : ""} onClick={() => setTab(t)}>{label}</button>
        ))}
      </nav>
      <main class="view">
        {tab === "list" && <LedgerView ctx={ctx} list={e} />}
        {tab === "calendar" && <CalendarView ctx={ctx} />}
        {tab === "stats" && <StatsView ctx={ctx} list={e} start={start} />}
        {tab === "budget" && <BudgetView ctx={ctx} list={e} />}
        {tab === "settings" && <SettingsView ctx={ctx} secrets={secrets} mine={mine}
          setMine={(v) => { setMine(v); void store.setMeta("monthStart", v); }} onDisconnect={onDisconnect} />}
      </main>
      {dialog && <TxnDialog ctx={ctx} id={dialog.id} at={dialog.at} onClose={() => setDialog(null)} />}
    </div>
  );
}

function SyncPill({ status, onClick }: { status: Engine["status"]; onClick: () => void }) {
  const text = {
    idle: status.lastOk ? `동기화 ${relative(status.lastOk)}` : "동기화 전",
    syncing: "동기화 중…",
    offline: "서버에 닿지 않아요",
    removed: "연결 끊김",
    error: "동기화 오류",
  }[status.phase];
  return (
    <button class={`pill ${status.phase}`} onClick={onClick} title={status.message ?? "지금 동기화"}>
      {text}{status.pending > 0 && ` · 올릴 것 ${status.pending}`}
    </button>
  );
}
