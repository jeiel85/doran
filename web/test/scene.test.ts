// 이번 달 그림의 셈(D-49). 같은 기대값을 폰의 SceneTest 도 읽어, 같은 장부가 두 곳에서 같은 그림이 되게 합니다.
import { readFileSync } from "node:fs";
import { describe, expect, test } from "vitest";
import { G, bloomCell, dayAt, dayPoint, jitter, sizeRef } from "../src/scene/scene";

const fx = JSON.parse(readFileSync(new URL("./fixtures/scene-parity.json", import.meta.url), "utf8")) as {
  points: [number, number, number, number][]; jitter: [number, number, number][];
  spent: number[]; ref: number; cells: [number, number, number, number][];
};

describe("폰과 같은 그림", () => {
  test("날짜의 자리", () => { for (const [i, n, x, y] of fx.points) { const p = dayPoint(i, n); expect(p[0]).toBeCloseTo(x, 1); expect(p[1]).toBeCloseTo(y, 1); } });
  test("흩뜨리기", () => { for (const [i, salt, v] of fx.jitter) expect(jitter(i, salt)).toBeCloseTo(v, 4); });
  test("꽃 크기의 기준과 고르는 칸", () => {
    const ref = sizeRef(fx.spent.map((spent) => ({ spent, income: 0, planned: false })));
    expect(ref).toBe(fx.ref);
    for (const [i, col, row, k] of fx.cells) { const c = bloomCell(fx.spent[i], ref, i); expect([c.col, c.row]).toEqual([col, row]); expect(c.k).toBeCloseTo(k, 3); }
  });
});

test("어느 달이든 마디를 누르면 그날이다", () => {
  for (const n of [28, 29, 30, 31]) for (let i = 0; i < n; i++) { const [x, y] = dayPoint(i, n); expect(dayAt(x, y, n)).toBe(i); }
  expect(dayAt(G.moonX, G.moonY, 31)).toBe(-1); // 달 한가운데는 날짜가 아니다
});

test("1일은 왼쪽 아래, 말일은 오른쪽 아래", () => {
  const [a, b] = [dayPoint(0, 31), dayPoint(30, 31)];
  expect(a[0]).toBeLessThan(G.cx); expect(b[0]).toBeGreaterThan(G.cx);
  expect(a[1]).toBeGreaterThan(G.cy); expect(b[1]).toBeGreaterThan(G.cy);
});

test("월세 하루에 나머지 꽃이 다 작아지지 않는다", () => {
  const days = [...Array<number>(20).fill(30_000), 900_000].map((spent) => ({ spent, income: 0, planned: false }));
  expect(sizeRef(days)).toBe(30_000);
  expect(sizeRef([])).toBe(1);
});
