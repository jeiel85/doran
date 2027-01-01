// 폰의 AheadParityTest 와 같은 장부·같은 기대값입니다. 홈의 '더 쓸 수 있는 돈'이 폰과 PC에서 같은 금액이 되게 합니다.
import { readFileSync } from "node:fs";
import { describe, expect, test } from "vitest";
import { LedgerState, type Row } from "../src/ledger/state";
import { ahead, budgetSplit } from "../src/ledger/stats";

const fx = JSON.parse(readFileSync(new URL("./fixtures/ahead-parity.json", import.meta.url), "utf8")) as {
  entities: { type: string; id: string; json: Record<string, unknown> }[];
  cases: { name: string; from: string; to: string; senders: boolean; ahead: [string, string][]; sum: number }[];
};
const s = new LedgerState(fx.entities.map((e, i): Row => ({ type: e.type, id: e.id, h: String(i), deleted: false, json: e.json })));

describe("앞으로 나갈 고정지출이 폰과 같다", () => {
  for (const c of fx.cases) test(c.name, () => {
    const got = ahead(s, c.from, c.to, c.senders);
    expect(got.map(([r, d]) => [r.id, d])).toEqual(c.ahead);
    expect(got.reduce((n, [r]) => n + r.amount, 0)).toBe(c.sum);
  });
});

test("예산의 세 몫", () => {
  expect(budgetSplit(2_500_000, 822_100, 244_500, 15)).toEqual({ left: 1_677_900, free: 1_433_400, perDay: 95_560 });
  expect(budgetSplit(100, 90, 30, 5)).toEqual({ left: 10, free: -20, perDay: 0 });
});
