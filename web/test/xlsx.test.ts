// 엑셀: 폰(Xlsx.kt)과 같은 시트·열, 압축 없는 zip이 올바른지.
import { readFileSync } from "node:fs";
import { expect, test } from "vitest";
import { LedgerState } from "../src/ledger/state";
import { period } from "../src/ledger/stats";
import { ledgerSheets, xlsxFiles, zip } from "../src/ledger/xlsx";

const fx = JSON.parse(readFileSync(new URL("./fixtures/stats-parity.json", import.meta.url), "utf8"));
const s = new LedgerState(fx.entities.map((e: { type: string; id: string; json: Record<string, unknown> }, i: number) =>
  ({ type: e.type, id: e.id, h: String(i), deleted: false, json: e.json })));

test("내역·카테고리별 시트", () => {
  const [tx, cat] = ledgerSheets(s, [period({ y: 2026, m: 12 }, 1)], fx.me);
  expect(tx.header[0]).toBe("일시");
  expect(tx.rows.length).toBe(13);
  const t3 = tx.rows.find((r) => r[3] === "쇼핑몰")!;
  expect([t3[4], t3[5]]).toEqual([-60000, "부분취소"]);
  expect(tx.rows.find((r) => r[4] === -500000)![7]).toBe("→ 아내 국민통장");
  expect(cat.rows[0]).toEqual(["2026-12", "지출", "식비", 120000]);
});

test("zip 구조(중앙 디렉터리 끝 서명·파일 수)", () => {
  const bytes = zip(xlsxFiles(ledgerSheets(s, [period({ y: 2026, m: 12 }, 1)], fx.me)));
  const v = new DataView(bytes.buffer);
  const end = bytes.length - 22;
  expect(v.getUint32(end, true)).toBe(0x06054b50);
  expect(v.getUint16(end + 10, true)).toBe(7);
});
