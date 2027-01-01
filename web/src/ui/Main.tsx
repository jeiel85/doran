import { useEffect, useMemo, useState } from "preact/hooks";
import { type Day, type YM, addDays, addMonths, dayOf, daysBetween, parseDay, todayDay, weekday, ymKey, ymOf } from "../core/date";
import { relative, won } from "../core/fmt";
import type { Secrets } from "../crypto/vault";
import type { LedgerState } from "../ledger/state";
import {
  type Entry, FAMILY, type Period, PC_SELF, ahead, budgetSplit, budgets, byDay, byMember, carryIn, current, entries, expense, income, period, viewStart,
} from "../ledger/stats";
import type { Engine } from "../sync/engine";
import type { OpStore } from "../sync/store";
import { BudgetView } from "./BudgetView";
import { CalendarView } from "./CalendarView";
import { LedgerView } from "./LedgerView";
import { Bird, Scene } from "./Scene";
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
  const [picked, setPicked] = useState<Day | null>(null);
  // 가지에서 연 날이 든 달. 한 달 시작일이 1일이 아니면 가지의 뒤쪽 날들은 달력의 다음 달에 있습니다.
  const [opened, setOpened] = useState<YM | null>(null);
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
      <Sky s={s} p={p} list={e} name={`${meName ?? "?"}의 PC`} ym={ym} start={start} move={(n) => { setOffset(n === 0 ? 0 : offset + n); setPicked(null); setOpened(null); }}
        onOpen={(d) => { setPicked(d); setOpened(ymOf(d)); setTab("calendar"); }} />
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
        {tab === "calendar" && <CalendarView ctx={opened ? { ...ctx, ym: opened } : ctx} titled={!!opened && ymKey(opened) !== ymKey(ym)} picked={picked} setPicked={setPicked} />}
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

const WEEK = ["일", "월", "화", "수", "목", "금", "토"];

/** 왼쪽 하늘: 달 고르기 → 쓴 돈 → 쓸 수 있는 돈 → 달과 가지 → 사람별 → 세 몫. 폰의 홈과 같은 셈입니다. */
function Sky({ s, p, list, name, ym, start, move, onOpen }: {
  s: LedgerState; p: Period; list: Entry[]; name: string; ym: YM; start: number; move: (n: number) => void; onOpen: (d: Day) => void;
}) {
  const today = todayDay();
  const now = useMemo(() => {
    const n = daysBetween(p.start, p.end);
    const idx = today < p.start ? -1 : today >= p.end ? n : daysBetween(p.start, today);
    const spent = expense(list);
    const inn = income(list);
    const budget = budgets(s, list, carryIn(s, p, PC_SELF)).total?.budget ?? 0;
    const fixed = idx >= n ? [] : ahead(s, idx < 0 ? p.start : today, addDays(p.end, -1));
    const reserved = fixed.reduce((a, [r]) => a + r.amount, 0);
    const b = budgetSplit(budget, spent, reserved, Math.max(1, daysBetween(today, p.end)));
    const sums = byDay(list);
    const due = new Set(fixed.map(([, d]) => d));
    const days = Array.from({ length: n }, (_, i) => {
      const d = addDays(p.start, i), v = sums.get(d);
      return { spent: Math.max(0, v?.[0] ?? 0), income: Math.max(0, v?.[1] ?? 0), planned: due.has(d) };
    });
    // 달의 세 몫. 예산이 없으면 이 달의 남은 날만큼 밝습니다.
    const left = budget > 0 ? Math.min(1, Math.max(0, (budget - spent) / budget)) : 0;
    const res = budget > 0 ? Math.min(left, reserved / budget) : 0;
    const free = budget > 0 ? left - res : (n - Math.min(n, Math.max(0, idx + 1))) / n;
    const flock = s.activeMembers.slice(0, 6);
    const birds = flock.map((m) => ({ color: m.color, sings: list.some((e) => e.txn.memberId === m.id && dayOf(e.txn.at) === today) }));
    const eggs = [...s.goals.values()].filter((g) => !g.done && g.target > 0 && g.saved !== null).sort((a, c) => a.order - c.order).slice(0, 3).map((g) => g.saved! / g.target);
    return { spent, inn, budget, fixed, reserved, b, sums, flock, people: new Map(byMember(list, "e", s)), model: { days, today: idx, free, reserved: res, month: p.label.m, birds, eggs } };
  }, [s, list, p.key, p.start, today]);
  const { spent, inn, budget, reserved, b, model } = now;
  const n = model.days.length, inside = model.today >= 0 && model.today < n;
  const line = model.today < 0 ? (reserved > 0 ? `나갈 고정지출 ${won(reserved)}이 잡혀 있어요` : "아직 오지 않은 달이에요")
    : budget <= 0 ? "예산은 폰의 둥지 → 예산에서 정해요"
    : b.left < 0 ? `예산보다 ${won(-b.left)} 더 썼어요`
    : !inside ? `예산에서 ${won(b.left)} 남았어요`
    : b.free < 0 ? `남은 고정지출이 남은 예산보다 ${won(-b.free)} 많아요`
    : `${won(b.free)} 더 쓸 수 있어요 · 하루 ${won(b.perDay)}`;
  const fam = now.people.get(FAMILY) ?? 0;
  return (
    <aside class="sky">
      <div class="sky-top">
        <div class="house">{s.household.name}<span>{name}</span></div>
        <nav class="month" aria-label="달 고르기">
          <button class="icon-btn" aria-label="지난달" onClick={() => move(-1)}>‹</button>
          <button class="month-label" onClick={() => move(0)} title="이번 달로">
            {ym.y}년 {ym.m}월{start !== 1 && <span class="small"> ({p.start.slice(5).replace("-", ".")}~)</span>}
          </button>
          <button class="icon-btn" aria-label="다음달" onClick={() => move(1)}>›</button>
        </nav>
      </div>
      <div class="sky-sum">
        <span>{ym.m}월에 쓴 돈</span>
        <p class="big">{won(spent).slice(0, -1)}<i>원</i></p>
        <p class={`sky-line${budget > 0 && b.left < 0 ? " warn" : ""}`}>{line}</p>
      </div>
      <div class="sky-scene">
        <Scene model={model} id={`${p.key}.${p.start}`} summary={`${ym.m}월 그림. 쓴 돈 ${won(spent)}${budget > 0 ? `, 쓸 수 있는 돈 ${won(Math.max(0, b.free))}` : ""}. 날짜별 금액은 달력 탭에 있어요.`}
          note={(i) => {
            const d = addDays(p.start, i), v = now.sums.get(d), { m, d: dd } = parseDay(d);
            const due = now.fixed.filter(([, x]) => x === d);
            const sum = due.reduce((a, [r]) => a + r.amount, 0);
            const count = list.filter((e) => e.counted && !e.allowanceSummary && dayOf(e.txn.at) === d).length;
            return {
              title: `${m}월 ${dd}일 ${WEEK[weekday(d)]}요일`,
              amount: v && v[0] > 0 ? won(v[0]) : sum > 0 ? won(sum) : v && v[1] > 0 ? `+${won(v[1])}` : d > today ? "아직이에요" : "안 썼어요",
              sub: v && v[0] > 0 ? `${count}건${v[1] > 0 ? ` · 들어온 돈 ${won(v[1])}` : ""}` : sum > 0 ? `${due.map(([r]) => r.name).join(", ")} 예정` : v && v[1] > 0 ? "들어온 돈" : "",
            };
          }}
          onOpen={(i) => onOpen(addDays(p.start, i))}>
          {budget > 0 && <div class="bar-track tall"><span class="bar-fill" style={{ width: `${Math.min(100, (spent / budget) * 100)}%` }} /></div>}
        </Scene>
      </div>
      <div class="sky-facts">
        {now.flock.length > 1 && (
          <ul class="flock">
            {now.flock.map((m) => <li key={m.id}><Bird color={m.color} size={38} /><span>{m.name}</span><b>{won(now.people.get(m.id) ?? 0)}</b></li>)}
            {fam > 0 && <li><span class="dot fam" /><span>가족 카드</span><b>{won(fam)}</b></li>}
          </ul>
        )}
        <dl class="shares">
          {budget > 0 && model.today < n && <>
            <div><dt><i class="moon lit" />쓸 수 있는 돈</dt><dd>{won(Math.max(0, b.free))}</dd></div>
            {reserved > 0 && <div><dt><i class="moon mid" />나갈 고정지출</dt><dd>{won(reserved)}</dd></div>}
          </>}
          <div><dt>들어온 돈</dt><dd class="k-i">+{won(inn)}</dd></div>
          <div><dt>쓰고 남은 돈</dt><dd>{won(inn - spent)}</dd></div>
        </dl>
      </div>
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
