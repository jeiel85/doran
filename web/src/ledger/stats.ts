/**
 * 합계 계산: 폰의 logic/Stats.kt 중 보기·정리 화면이 쓰는 부분을 그대로 옮긴 것입니다(DECISIONS.md D-43).
 * 판정(옮긴 돈 짝·용돈·취소)은 폰이 이미 내역에 적어 두므로 여기서는 그 표시를 읽어 더하기만 합니다.
 * 폰과 숫자가 같은지는 test/fixtures의 같은 장부로 Kotlin 시험(WebParityTest)과 웹 시험이 함께 확인합니다.
 */
import { type Day, type YM, addDays, addMonths, atDay, dayOf, lastDay, millis, parseDay, weekday, ymKey, ymOf } from "../core/date";
import { won } from "../core/fmt";
import { ALLOWANCE, EXPENSE_FALLBACK, INCOME_FALLBACK } from "./defaults";
import { type Kind, type Recurring, type Txn } from "./model";
import type { LedgerState } from "./state";

/** [start, end) 날짜 구간. */
export interface Period { label: YM; start: Day; end: Day; startMs: number; endMs: number; key: string }

const makePeriod = (label: YM, start: Day, end: Day): Period =>
  ({ label, start, end, startMs: millis(start), endMs: millis(end), key: ymKey(label) });
export const inPeriod = (p: Period, ms: number) => ms >= p.startMs && ms < p.endMs;

/** 화면의 한 줄: 실제 거래이거나, 다른 구성원의 용돈 월 합계(내용은 숨김, D-7). */
export interface Entry { txn: Txn; net: number; canceled: boolean; allowanceSummary: boolean; counted: boolean }

/** 웹은 '월급날이 쉬는 날이면 앞 영업일'(D-40, 101~128)을 고르지 않으므로 1~28만 받습니다. */
export function period(ym: YM, startDay: number): Period {
  const d = Math.min(28, Math.max(1, startDay));
  return makePeriod(ym, atDay(ym, d), atDay(addMonths(ym, 1), d));
}

export function periodOf(date: Day, startDay: number): Period {
  const p = period(ymOf(date), startDay);
  if (date < p.start) return period(addMonths(p.label, -1), startDay);
  if (date >= p.end) return period(addMonths(p.label, 1), startDay);
  return p;
}

export const current = (s: LedgerState, today: Day, startDay = s.household.monthStartDay) => periodOf(today, startDay);

/** 이 PC가 쓰는 한 달 시작일(D-33): 고른 값(1~28)이 있으면 그것, 없으면 가족 공통. */
export const viewStart = (s: LedgerState, mine: number) => (mine >= 1 && mine <= 28 ? mine : s.household.monthStartDay);

// --- 옮긴 돈 표시(Moves.kt) -----------------------------------------------------------------------
const LINK = "link:";
const PAIR = "pair:";
const FUND = "fund:";
const SELF = "self";
export const linkOf = (t: Txn) => (t.move?.startsWith(LINK) ? t.move.slice(LINK.length) : null);
const pairOf = (t: Txn) => (t.move?.startsWith(PAIR) ? t.move.slice(PAIR.length) : null);
const fundOf = (t: Txn) => (t.move?.startsWith(FUND) ? t.move.slice(FUND.length) : null);
export const linked = (t: Txn) => !t.private && linkOf(t) !== null;
export const selfIn = (t: Txn) => t.kind === "i" && t.move === SELF;

function where(s: LedgerState, t: Txn) {
  const w = s.account(t.accountId)?.name ?? t.cardLabel ?? t.issuer ?? "통장";
  return [s.member(t.memberId)?.name, w].filter(Boolean).join(" ");
}

/** 옮긴 돈이 간 곳(Moves.destination). */
export function destination(s: LedgerState, t: Txn): string | null {
  const to = s.account(t.toAccountId)?.name;
  if (to) return to;
  const pid = pairOf(t);
  let d = pid ? s.txns.get(pid) : undefined;
  if (!d) {
    const lid = linkOf(t);
    const l = lid ? s.txns.get(lid) : undefined;
    d = l && t.kind === "e" && l.kind === "i" ? l : undefined;
  }
  return d ? where(s, d) : null;
}

/** 옮긴 돈이 온 곳(Moves.origin). */
export function origin(s: LedgerState, t: Txn): string | null {
  if (t.kind !== "i") return null;
  const lid = linkOf(t);
  let w = lid ? s.txns.get(lid) : undefined;
  if (w && w.kind !== "e") w = undefined;
  if (!w) { const f = fundOf(t); w = f ? s.txns.get(f) : undefined; }
  if (!w) w = [...s.txns.values()].find((o) => pairOf(o) === t.id);
  return w ? where(s, w) : null;
}

// --- 합계 ----------------------------------------------------------------------------------------
/**
 * PC 화면이 [entries]·[trend]·[carryIn]에 넘기는 '내 구성원'. 폰은 개인 키로 내 용돈 내역을 하나하나 보므로 내 용돈 월 합계 줄을
 * 빼지만, PC에는 개인 키가 없어(D-43) 내 용돈 내역이 안 보입니다. 그래서 PC는 아무도 빼지 않고 내 용돈도 월 합계 줄로 셉니다.
 */
export const PC_SELF: string | null = null;

export const hasFixedAllowance =(s: LedgerState, memberId: string | null) => (s.member(memberId)?.allowance ?? 0) > 0;

/** 가계부 합계에 더하는지(Stats.counts). */
export const counts = (s: LedgerState, t: Txn) =>
  !t.personal && !(t.private && hasFixedAllowance(s, t.memberId)) && !linked(t) && !selfIn(t);

function allowanceLeft(s: LedgerState, memberId: string | null, spent: number): string {
  const allowance = s.member(memberId)?.allowance ?? 0;
  if (allowance <= 0) return "";
  return spent <= allowance ? ` · 남은 ${won(allowance - spent)}` : ` · ${won(spent - allowance)} 넘음`;
}

/** 수입·지출 합계에 들어가는 줄(Stats.entries). [myMemberId]는 이 PC의 구성원 — 그 사람 용돈 합계 줄은 넣지 않습니다. */
export function entries(s: LedgerState, p: Period, myMemberId: string | null, includeSenders = true, summaryAt = p.startMs): Entry[] {
  const canceled = s.canceled;
  const out: Entry[] = [];
  for (const t of s.txns.values()) {
    if (t.cancelOf !== null || !inPeriod(p, t.at)) continue;
    if (!includeSenders && s.member(t.memberId)?.role === "sender") continue;
    const c = canceled.get(t.id) ?? 0;
    const net = Math.max(0, t.amount - c);
    out.push({ txn: t, net, canceled: c > 0 && net === 0, allowanceSummary: false, counted: counts(s, t) });
  }
  const fam = s.household.monthStartDay;
  const familyMonthNote = parseDay(p.start).d !== Math.min(28, Math.max(1, fam)) && fam >= 1 && fam <= 28
    ? ` · 가족 한 달(${fam}일 시작) 기준` : "";
  for (const a of s.allowances.values()) {
    if (a.month !== p.key || a.memberId === myMemberId || a.spent <= 0) continue;
    const name = s.member(a.memberId)?.name ?? "가족";
    const fixed = hasFixedAllowance(s, a.memberId);
    const merchant = (fixed ? `${name} 용돈 사용 (${a.count}건)${allowanceLeft(s, a.memberId, a.spent)}` : `${name} 용돈 (${a.count}건)`) + familyMonthNote;
    out.push({
      txn: {
        id: a.id, kind: "e", amount: a.spent, at: summaryAt, accountId: null, toAccountId: null, categoryId: ALLOWANCE, merchant,
        memo: "", memberId: a.memberId, source: "manual", installment: 0, cancelOf: null, cardLabel: null, issuer: null, foreign: null,
        needsReview: false, receiptIds: [], private: false, personal: false, recurringId: null, move: null, tags: [],
      },
      net: a.spent, canceled: false, allowanceSummary: true, counted: !fixed,
    });
  }
  out.sort((a, b) => b.txn.at - a.txn.at);
  return out;
}

export const expense = (e: Entry[]) => e.filter((x) => x.counted && x.txn.kind === "e").reduce((n, x) => n + x.net, 0);
export const income = (e: Entry[]) => e.filter((x) => x.counted && x.txn.kind === "i").reduce((n, x) => n + x.net, 0);

/** 하위 카테고리면 상위 id(D-37). */
export function topCategory(s: LedgerState, id: string): string {
  const parent = s.categories.get(id)?.parentId;
  return parent && s.categories.has(parent) ? parent : id;
}

function sumBy<K>(list: Entry[], key: (e: Entry) => K): [K, number][] {
  const m = new Map<K, number>();
  for (const e of list) m.set(key(e), (m.get(key(e)) ?? 0) + e.net);
  return [...m.entries()].sort((a, b) => b[1] - a[1]);
}

/** 카테고리별 합계. [s]를 주면 하위를 상위로 묶습니다. */
export function byCategory(e: Entry[], kind: Kind, s?: LedgerState): [string, number][] {
  return sumBy(e.filter((x) => x.counted && x.txn.kind === kind && x.net > 0), (x) => {
    const c = x.txn.categoryId ?? (kind === "i" ? INCOME_FALLBACK : EXPENSE_FALLBACK);
    return s ? topCategory(s, c) : c;
  });
}

export const FAMILY = "family";
/** 사람별 합계. 가족 카드 결제는 [FAMILY] 칸으로 묶습니다(D-20). */
export function byMember(e: Entry[], kind: Kind = "e", s?: LedgerState): [string | null, number][] {
  return sumBy(e.filter((x) => x.counted && x.txn.kind === kind && x.net > 0),
    (x) => (s?.account(x.txn.accountId)?.family ? FAMILY : x.txn.memberId));
}

/** 날짜별 (지출, 수입). */
export function byDay(e: Entry[]): Map<Day, [number, number]> {
  const m = new Map<Day, [number, number]>();
  for (const x of e) {
    if (!x.counted || x.allowanceSummary) continue;
    const d = dayOf(x.txn.at);
    const v = m.get(d) ?? [0, 0];
    if (x.txn.kind === "e") v[0] += x.net;
    else if (x.txn.kind === "i") v[1] += x.net;
    m.set(d, v);
  }
  return m;
}

/** 달력에 그리는 날들: 1일이 든 주의 일요일부터 말일이 든 주의 토요일 다음 날(배타)까지. */
export function calendarRange(month: YM): [Day, Day] {
  const first = atDay(month, 1);
  const last = lastDay(month);
  return [addDays(first, -weekday(first)), addDays(last, 6 - weekday(last) + 1)];
}

export function topMerchants(e: Entry[], n = 5): [string, number][] {
  return sumBy(e.filter((x) => x.counted && x.txn.kind === "e" && x.net > 0 && !x.allowanceSummary && x.txn.merchant.trim() !== ""),
    (x) => x.txn.merchant).slice(0, n);
}

/** 지난 n개 기간의 (기간, 지출, 수입), 오래된 것부터. */
export function trend(s: LedgerState, me: string | null, n: number, today: Day, startDay = s.household.monthStartDay) {
  const cur = current(s, today, startDay);
  const out: { p: Period; expense: number; income: number }[] = [];
  for (let back = n - 1; back >= 0; back--) {
    const p = period(addMonths(cur.label, -back), startDay);
    const e = entries(s, p, me);
    out.push({ p, expense: expense(e), income: income(e) });
  }
  return out;
}

// --- 예산 -----------------------------------------------------------------------------------------
export interface BudgetLine { categoryId: string | null; budget: number; spent: number; ratio: number }
const line = (categoryId: string | null, budget: number, spent: number): BudgetLine =>
  ({ categoryId, budget, spent, ratio: budget <= 0 ? 0 : spent / budget });

export function budgets(s: LedgerState, e: Entry[], carry = 0): { total: BudgetLine | null; lines: BudgetLine[] } {
  const spentBy = new Map(byCategory(e, "e", s));
  const total = s.household.budget > 0 ? line(null, s.household.budget + carry, expense(e)) : null;
  const lines = [...s.budgets.values()].filter((b) => b.amount > 0 && s.categories.has(b.categoryId))
    .map((b) => line(b.categoryId, b.amount, spentBy.get(b.categoryId) ?? 0))
    .sort((a, b) => b.ratio - a.ratio);
  return { total, lines };
}

/** 예산 이월(D-39): 바로 앞 가족 공통 한 달의 남은 예산. */
export function carryIn(s: LedgerState, p: Period, me: string | null, includeSenders = true): number {
  const budget = s.household.budget;
  if (!s.household.carryOver || budget <= 0) return 0;
  const family = s.household.monthStartDay;
  const prev = periodOf(addDays(periodOf(p.start, family).start, -1), family);
  const e = entries(s, prev, me, includeSenders);
  if (!e.some((x) => x.counted && !x.allowanceSummary)) return 0;
  return Math.max(0, budget - expense(e));
}

/** [from]~[to] 사이에 [r]이 장부에 들어갈 날(폰의 Stats.occurrences). */
function dueDates(r: Recurring, from: Day, to: Day): Day[] {
  if (r.paused) return [];
  const started = dayOf(r.startAt), ended = r.endAt === null ? to : dayOf(r.endAt);
  const start = started > from ? started : from, end = ended < to ? ended : to;
  const out: Day[] = [];
  if (start > end) return out;
  const on = (ym: YM, day: number) => atDay(ym, Math.min(Math.max(day, 1), parseDay(lastDay(ym)).d));
  if (r.period === "w") {
    const dow = Math.min(Math.max(r.day, 1), 7) % 7; // 폰은 1=월…7=일, 여기 weekday 는 0=일
    let d = start;
    while (weekday(d) !== dow) d = addDays(d, 1);
    for (; d <= end; d = addDays(d, 7)) out.push(d);
  } else if (r.period === "y") {
    for (let y = parseDay(start).y; y <= parseDay(end).y; y++) {
      const d = on({ y, m: Math.min(Math.max(r.month, 1), 12) }, r.day);
      if (d >= start && d <= end) out.push(d);
    }
  } else {
    for (let ym = ymOf(start); atDay(ym, 1) <= end; ym = addMonths(ym, 1)) {
      const d = on(ym, r.day);
      if (d >= start && d <= end) out.push(d);
    }
  }
  return out;
}

/**
 * [from]~[to] 사이에 앞으로 나갈 고정지출(폰의 Stats.ahead, 예산의 '나갈 고정지출' 몫). 이미 장부에 들어온 것은 뺍니다:
 * 매달 규칙은 같은 가계부 한 달에, 그 밖은 정한 날 앞뒤 3일 안에 이어진 내역이 있으면 들어온 것입니다.
 * 월 용돈 규칙은 폰에서 휴일이면 앞 영업일로 당기지만(D-27·D-38) 여기서는 정한 날로 둡니다. 들어온 뒤에는 어느 쪽이든 빠지므로 몫은 같습니다.
 */
export function ahead(s: LedgerState, from: Day, to: Day, includeSenders = true): [Recurring, Day][] {
  if (to < from) return [];
  const near = 3 * 86_400_000;
  const linked = new Map<string, number[]>();
  for (const t of s.txns.values()) if (t.recurringId) linked.set(t.recurringId, [...(linked.get(t.recurringId) ?? []), t.at]);
  const out: [Recurring, Day][] = [];
  for (const r of s.recurrings.values()) {
    if (r.kind !== "e" || (!includeSenders && s.member(r.memberId)?.role === "sender")) continue;
    for (const d of dueDates(r, from, to)) {
      const at = millis(d) + 9 * 3_600_000;
      const p = r.period === "m" ? periodOf(d, s.household.monthStartDay) : null;
      if (!(linked.get(r.id) ?? []).some((x) => Math.abs(x - at) <= near || (p !== null && inPeriod(p, x)))) out.push([r, d]);
    }
  }
  return out.sort((a, b) => (a[1] < b[1] ? -1 : a[1] > b[1] ? 1 : a[0].name < b[0].name ? -1 : 1));
}

/** 예산의 세 몫(폰의 Stats.BudgetSplit): 쓴 돈, 나갈 고정지출, 마음대로 쓸 수 있는 돈. */
export function budgetSplit(budget: number, spent: number, reserved: number, daysLeft: number) {
  const left = budget - spent, free = left - reserved;
  return { left, free, perDay: free > 0 ? Math.floor(free / Math.max(1, daysLeft)) : 0 };
}

/** 예산 막대에서 쓴 몫과 그 뒤에 이을 나갈 고정지출 몫(0~1). 더해서 1을 넘지 않습니다(폰의 BudgetSplit.shares). */
export function budgetShares(budget: number, spent: number, reserved: number): { out: number; planned: number } {
  if (budget <= 0) return { out: 0, planned: 0 };
  const out = Math.min(1, Math.max(0, spent / budget));
  return { out, planned: Math.min(1 - out, Math.max(0, reserved / budget)) };
}

/** 달력에서 가장 진한 칸이 되는 금액: 월세 한 번에 나머지 날이 다 옅어지지 않게 위쪽(80%) 날을 씁니다(폰의 Stats.heatRef). */
export function heatRef(spent: number[]): number {
  const v = spent.filter((x) => x > 0).sort((a, b) => a - b);
  return v.length ? v[Math.min(v.length - 1, Math.floor((v.length * 8) / 10))] : 1;
}

/** 그날 쓴 만큼 진한 정도(살구색 알파, 폰의 Stats.heat). */
export const heat = (spent: number, ref: number) => (spent <= 0 ? 0 : Math.min(1, spent / Math.max(1, ref)) * 0.42 + 0.06);

/** 왼쪽 판의 식구 칸. 다 더하면 늘 쓴 돈 합계가 됩니다(폰의 homePeople, PC는 자리가 넉넉해 묶지 않음). */
export function homePeople(s: LedgerState, sums: [string | null, number][]): { id: string; name: string; color: number | null; spent: number }[] {
  const m = new Map(sums), here = s.activeMembers, ids = new Set<string | null>(here.map((x) => x.id));
  const out: { id: string; name: string; color: number | null; spent: number }[] = here.map((x) => ({ id: x.id, name: x.name, color: x.color, spent: m.get(x.id) ?? 0 }));
  for (const [id, v] of sums) if (id !== null && id !== FAMILY && !ids.has(id) && v !== 0) out.push({ id, name: s.member(id)?.name ?? "가족", color: s.member(id)?.color ?? null, spent: v });
  const fam = m.get(FAMILY) ?? 0, none = m.get(null) ?? 0;
  if (fam !== 0) out.push({ id: FAMILY, name: "가족 카드", color: null, spent: fam });
  if (none !== 0) out.push({ id: "none", name: "공동", color: null, spent: none });
  return out;
}
