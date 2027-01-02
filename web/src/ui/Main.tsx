import { useEffect, useMemo, useState } from "preact/hooks";
import { type YM, addDays, addMonths, daysBetween, todayDay } from "../core/date";
import { relative, won } from "../core/fmt";
import type { Secrets } from "../crypto/vault";
import type { LedgerState } from "../ledger/state";
import {
  type Entry, type Period, PC_SELF, ahead, budgetShares, budgetSplit, budgets, byMember, carryIn, current, entries, expense, homePeople, income, period, viewStart,
} from "../ledger/stats";
import type { Engine } from "../sync/engine";
import type { OpStore } from "../sync/store";
import { BudgetView } from "./BudgetView";
import { CalendarView } from "./CalendarView";
import { LedgerView } from "./LedgerView";
import { Initial } from "./parts";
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

  const e = useMemo(() => entries(s, p, PC_SELF), [s, p.key, p.start]);
  const ctx: Ctx = { engine, me: secrets.memberId, p, ym, openTxn: (id, preset) => setDialog({ id, at: preset?.at }) };
  const st = engine.status;
  const meName = s.member(secrets.memberId)?.name;

  return (
    <div class="shell">
      <Side s={s} p={p} list={e} name={`${meName ?? "?"}의 PC`} ym={ym} start={start} move={(n) => setOffset(n === 0 ? 0 : offset + n)} />
      <div class="page">
      <header class="top">
        <nav class="tabs" role="tablist">
          {TABS.map(([t, label]) => (
            <button key={t} role="tab" aria-selected={tab === t} class={tab === t ? "on" : ""} onClick={() => setTab(t)}>{label}</button>
          ))}
        </nav>
        <div class="top-actions">
          <SyncPill status={st} onClick={() => void engine.sync()} />
          <button class="btn" onClick={onLock}>잠그기</button>
          <button class="btn primary" onClick={() => setDialog({ id: "new" })}>+ 내역 넣기</button>
        </div>
      </header>
      {st.phase === "removed" && (
        <div class="banner danger">{st.message}
          <button class="btn danger small" onClick={() => void onForget()}>이 PC의 사본 지우기</button></div>
      )}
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
    </div>
  );
}

/** 왼쪽 판: 달 고르기 → 초록 판(쓴 돈, 막대, 더 쓸 수 있는 돈과 하루치) → 식구마다 쓴 돈 → 들어온 돈. 폰의 홈과 같은 셈입니다. */
function Side({ s, p, list, name, ym, start, move }: {
  s: LedgerState; p: Period; list: Entry[]; name: string; ym: YM; start: number; move: (n: number) => void;
}) {
  const today = todayDay();
  const { spent, inn, budget, reserved, people } = useMemo(() => {
    const spent = expense(list);
    const from = today < p.start ? p.start : today;
    const fixed = from >= p.end ? [] : ahead(s, from, addDays(p.end, -1));
    return {
      spent, inn: income(list), budget: budgets(s, list, carryIn(s, p, PC_SELF)).total?.budget ?? 0,
      reserved: fixed.reduce((a, [r]) => a + r.amount, 0), people: homePeople(s, byMember(list, "e", s)),
    };
  }, [s, list, p.key, p.start, today]);
  const inside = today >= p.start && today < p.end;
  const days = inside ? daysBetween(today, p.end) : daysBetween(p.start, p.end);
  const b = budgetSplit(budget, spent, reserved, Math.max(1, days));
  const bar = budgetShares(budget, spent, reserved);
  // 지난달은 남은 예산만, 이번 달과 다음 달은 하루치까지 말합니다.
  const over = today >= p.end;
  const two: [string, string, string, string, boolean] = b.left < 0 ? ["예산보다 더 쓴 돈", won(-b.left), inside ? "이 달이 끝나기까지" : "예산", inside ? `${days}일` : won(budget), true]
    : over ? ["예산에서 남은 돈", won(b.left), "예산", won(budget), false]
    : b.free < 0 ? ["남은 예산", won(b.left), "나갈 고정지출", won(reserved), true]
    : ["더 쓸 수 있는 돈", won(b.free), "하루에", won(b.perDay), false];
  return (
    <aside class="side">
      <div class="side-top">
        <div class="house">{s.household.name}<span>{name}</span></div>
        <nav class="month" aria-label="달 고르기">
          <button class="icon-btn" aria-label="지난달" onClick={() => move(-1)}>‹</button>
          <button class="month-label" onClick={() => move(0)} title="이번 달로">
            {ym.y}년 {ym.m}월{start !== 1 && <span class="small"> ({p.start.slice(5).replace("-", ".")}~)</span>}
          </button>
          <button class="icon-btn" aria-label="다음달" onClick={() => move(1)}>›</button>
        </nav>
      </div>
      <section class="hero" aria-label={`${ym.m}월 요약`}>
        <div class="hero-head">
          <div><span>{inside ? "이번 달 쓴 돈" : `${ym.m}월에 쓴 돈`}</span><p class="big">{won(spent)}</p></div>
          <img src="art/art_coin.webp" alt="" width="104" height="104" />
        </div>
        {budget > 0 ? <>
          <div class={`gauge${b.left < 0 ? " over" : ""}${b.free < 0 ? " short" : ""}`} role="img" aria-label={`예산 ${won(budget)} 중 쓴 돈 ${won(spent)}, 앞으로 나갈 고정지출 ${won(reserved)}`}>
            <i class="out" style={{ width: `${bar.out * 100}%` }} /><i class="plan" style={{ width: `${bar.planned * 100}%` }} />
          </div>
          <dl class="hero-two">
            <div><dt>{two[0]}</dt><dd class={two[4] ? "warn" : ""}>{two[1]}</dd></div>
            <div><dt>{two[2]}</dt><dd>{two[3]}</dd></div>
          </dl>
          {reserved > 0 && b.left >= 0 && <p class={`hero-note${b.free < 0 ? " short" : ""}`}><i class="plan" />{b.free < 0 ? `고정지출까지 나가면 ${won(-b.free)} 모자라요` : `앞으로 나갈 고정지출 ${won(reserved)}은 뺐어요`}</p>}
        </> : <p class="hero-note">예산을 정하면 하루에 쓸 수 있는 돈을 알려 드려요. 폰의 예산 화면에서 정해요.</p>}
      </section>
      {people.length > 1 && (
        <ul class="folks">
          {people.map((m) => <li key={m.id}><span><Initial name={m.name} color={m.color} size={28} />{m.name}</span><b>{won(m.spent)}</b></li>)}
        </ul>
      )}
      <dl class="in-out">
        <div><dt>들어온 돈</dt><dd class="k-i">+{won(inn)}</dd></div>
        <div><dt>{inn >= spent ? "쓰고 남은 돈" : "모자란 돈"}</dt><dd>{won(Math.abs(inn - spent))}</dd></div>
      </dl>
    </aside>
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
