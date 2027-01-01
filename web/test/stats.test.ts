// 폰의 WebParityTest(android/app/src/test/.../WebParityTest.kt)와 같은 장부·같은 기대값입니다(DECISIONS.md D-43).
import { readFileSync } from "node:fs";
import { describe, expect, test } from "vitest";
import { addDays, dayOf, ymOf } from "../src/core/date";
import { LedgerState, type Row } from "../src/ledger/state";
import { PC_SELF, budgets, byCategory, byDay, byMember, calendarRange, carryIn, entries, expense, income, period } from "../src/ledger/stats";

interface Case {
  name: string; ym: [number, number]; startDay: number; expense: number; income: number; entryCount: number;
  net: Record<string, number>; canceled: string[]; notCounted: string[];
  byCategoryTop: [string, number][]; byCategory: [string, number][]; byMember: [string, number][];
  byDay: Record<string, [number, number]>; carryIn: number; budgetTotal: [number, number]; budgetLines: [string, number, number][];
}
const fx = JSON.parse(readFileSync(new URL("./fixtures/stats-parity.json", import.meta.url), "utf8")) as {
  me: string; entities: { type: string; id: string; json: Record<string, unknown> }[]; cases: Case[];
};
const s = new LedgerState(fx.entities.map((e, i): Row => ({ type: e.type, id: e.id, h: String(i), deleted: false, json: e.json })));

describe("합계가 폰과 같다", () => {
  for (const c of fx.cases) {
    test(c.name, () => {
      const p = period({ y: c.ym[0], m: c.ym[1] }, c.startDay);
      const e = entries(s, p, fx.me);
      expect(e.length).toBe(c.entryCount);
      expect(expense(e)).toBe(c.expense);
      expect(income(e)).toBe(c.income);
      for (const [id, n] of Object.entries(c.net)) expect(e.find((x) => x.txn.id === id)?.net).toBe(n);
      expect(e.filter((x) => x.canceled).map((x) => x.txn.id).sort()).toEqual([...c.canceled].sort());
      expect(e.filter((x) => !x.counted).map((x) => x.txn.id).sort()).toEqual([...c.notCounted].sort());
      expect(byCategory(e, "e", s)).toEqual(c.byCategoryTop);
      expect(byCategory(e, "e")).toEqual(c.byCategory);
      expect(byMember(e, "e", s)).toEqual(c.byMember);
      expect(Object.fromEntries(byDay(e))).toEqual(c.byDay);
      const carry = carryIn(s, p, fx.me);
      expect(carry).toBe(c.carryIn);
      const b = budgets(s, e, carry);
      expect([b.total?.budget, b.total?.spent]).toEqual(c.budgetTotal);
      expect(b.lines.map((l) => [l.categoryId, l.budget, l.spent])).toEqual(c.budgetLines);
    });
  }

  test("PC는 개인 키가 없어 내 용돈도 월 합계 줄로 센다(PC_SELF)", () => {
    const p = period({ y: 2026, m: 12 }, 1);
    const e = entries(s, p, PC_SELF);
    // m.w(아내)의 용돈 합계 80,000원(월 용돈 없음 → 합계에 듦)이 PC에서는 빠지지 않습니다.
    expect(e.find((x) => x.txn.id === "a.m.w.202612")?.counted).toBe(true);
    expect(expense(e)).toBe(243000 + 80000);
  });

  test("시험 장부의 시각은 한국 정오라 날짜가 흔들리지 않는다", () => {
    expect(dayOf(Date.UTC(2026, 11, 2, 3))).toBe("2026-12-02");
  });
});

// 가지에는 한 달 시작일부터의 날들이 있습니다. 25일에 시작하면 2월 20일도 '1월'의 가지에 있어, 그 달의 달력으로 열어야 내역이 보입니다.
test("가지의 어느 날을 열어도 그날이 든 달력이 보인다", () => {
  const p = period({ y: 2027, m: 1 }, 25);
  const shows = (ym: { y: number; m: number }, d: string) => { const [from, to] = calendarRange(ym); return d >= from && d < to; };
  for (let d = p.start; d < p.end; d = addDays(d, 1)) expect(shows(ymOf(d), d), d).toBe(true);
  expect(shows(p.label, "2027-02-20")).toBe(false);
});
