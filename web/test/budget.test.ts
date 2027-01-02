// 예산 막대와 달력 진하기(D-51). 같은 기대값을 폰의 BudgetParityTest 도 읽어, 같은 장부가 두 곳에서 같은 모습이 되게 합니다.
import { readFileSync } from "node:fs";
import { describe, expect, test } from "vitest";
import { LedgerState, type Row } from "../src/ledger/state";
import { FAMILY, budgetShares, heat, heatRef, homePeople } from "../src/ledger/stats";

const fx = JSON.parse(readFileSync(new URL("./fixtures/budget-parity.json", import.meta.url), "utf8")) as {
  shares: { budget: number; spent: number; reserved: number; out: number; planned: number }[];
  refs: { spent: number[]; ref: number }[];
  heat: [number, number, number][];
};

describe("폰과 같은 막대와 달력", () => {
  for (const c of fx.shares) test(`예산 ${c.budget} 쓴 돈 ${c.spent} 나갈 돈 ${c.reserved}`, () => {
    const s = budgetShares(c.budget, c.spent, c.reserved);
    expect(s.out).toBeCloseTo(c.out, 6); expect(s.planned).toBeCloseTo(c.planned, 6);
    expect(s.out + s.planned).toBeLessThanOrEqual(1);
  });
  test("가장 진한 칸의 기준", () => { for (const c of fx.refs) expect(heatRef(c.spent)).toBe(c.ref); });
  test("진한 정도", () => { for (const [v, ref, want] of fx.heat) expect(heat(v, ref)).toBeCloseTo(want, 5); });
});

test("식구 칸을 다 더하면 쓴 돈 합계다", () => {
  const member = (id: string, name: string, order: number, removed = false): Row =>
    ({ type: "member", id, h: "1", deleted: false, json: { name, role: "member", color: order, deviceIds: [], allowance: 0, order, removed } });
  const s = new LedgerState([member("a", "남편", 0), member("b", "아내", 1), member("gone", "이모", 2, true)]);
  const sums: [string | null, number][] = [["b", 500], ["a", 300], ["gone", 40], [FAMILY, 70], [null, 9]];
  const got = homePeople(s, sums);
  expect(got.map((p) => p.name)).toEqual(["남편", "아내", "이모", "가족 카드", "공동"]);
  expect(got.reduce((n, p) => n + p.spent, 0)).toBe(919);
  expect(homePeople(s, []).map((p) => p.spent)).toEqual([0, 0]);
});
