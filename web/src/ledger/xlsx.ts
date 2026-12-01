/**
 * 엑셀(.xlsx) 내보내기: 폰의 feature/Xlsx.kt와 같은 시트·열입니다. 라이브러리 대신 SpreadsheetML 몇 개를
 * 압축 없는 zip으로 씁니다(D-13). '자산' 시트는 잔액 계산을 웹에 옮기지 않아 폰에서만 냅니다.
 */
import { dateTimeText } from "../core/date";
import { KIND_LABEL, SOURCE_LABEL, type Txn } from "./model";
import { type Entry, type Period, byCategory, destination, entries, origin } from "./stats";
import type { LedgerState } from "./state";

export interface Sheet { name: string; header: string[]; rows: (string | number | null)[][]; widths: number[] }

const fixedLabel = (t: Txn) => (t.source === "recurring" ? (t.kind === "i" ? "고정수입" : "고정지출") : SOURCE_LABEL[t.source] ?? "");

export function ledgerSheets(s: LedgerState, periods: Period[], me: string | null): Sheet[] {
  const all: Entry[] = periods.flatMap((p) => entries(s, p, me)).sort((a, b) => a.txn.at - b.txn.at);
  const txRows = all.map((e) => {
    const t = e.txn;
    const dest = destination(s, t);
    const orig = dest ? null : origin(s, t);
    return [
      dateTimeText(t.at), KIND_LABEL[t.kind], s.category(t.categoryId)?.name ?? "", t.merchant,
      t.kind === "e" ? -e.net : e.net,
      e.canceled ? "취소됨" : e.net !== t.amount ? "부분취소" : "",
      s.account(t.accountId)?.name ?? t.cardLabel ?? "",
      dest ? `→ ${dest}` : orig ? `← ${orig}` : "",
      s.member(t.memberId)?.name ?? "", t.installment > 1 ? `${t.installment}개월` : "", t.memo, fixedLabel(t), e.counted ? "" : "제외",
    ];
  });
  const catRows = periods.flatMap((p) => {
    const e = entries(s, p, me);
    const label = `${p.label.y}-${String(p.label.m).padStart(2, "0")}`;
    return [
      ...byCategory(e, "e").map(([c, v]) => [label, "지출", s.category(c)?.name ?? "기타", v]),
      ...byCategory(e, "i").map(([c, v]) => [label, "수입", s.category(c)?.name ?? "기타", v]),
    ];
  });
  return [
    { name: "내역", header: ["일시", "구분", "카테고리", "내용", "금액", "취소", "계좌·카드", "옮긴 곳(→ 받은 곳 / ← 보낸 곳)", "사람", "할부", "메모", "기록 방법", "합계"],
      rows: txRows, widths: [17, 6, 12, 24, 13, 8, 16, 14, 8, 7, 24, 10, 6] },
    { name: "카테고리별", header: ["월", "구분", "카테고리", "금액"], rows: catRows, widths: [10, 6, 14, 14] },
  ];
}

const esc = (s: string) =>
  s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;")
    // eslint-disable-next-line no-control-regex
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, "");

function col(i: number): string {
  let n = i + 1;
  let s = "";
  while (n > 0) { const r = (n - 1) % 26; s = String.fromCharCode(65 + r) + s; n = Math.floor((n - 1) / 26); }
  return s;
}

const XML = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n';

function sheetXml(sh: Sheet): string {
  let x = `${XML}<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>`;
  sh.widths.forEach((w, i) => { x += `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`; });
  x += "</cols><sheetData>";
  const row = (r: number, cells: (string | number | null)[], header: boolean) => {
    x += `<row r="${r}">`;
    cells.forEach((v, c) => {
      const ref = col(c) + r;
      if (v === null || v === "") return;
      if (typeof v === "number" && !header) x += `<c r="${ref}" s="2"><v>${v}</v></c>`;
      else x += `<c r="${ref}" t="inlineStr"${header ? ' s="1"' : ""}><is><t xml:space="preserve">${esc(String(v))}</t></is></c>`;
    });
    x += "</row>";
  };
  row(1, sh.header, true);
  sh.rows.forEach((r, i) => row(i + 2, r, false));
  return `${x}</sheetData></worksheet>`;
}

export function xlsxFiles(sheets: Sheet[]): [string, string][] {
  return [
    ["[Content_Types].xml", `${XML}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>${sheets.map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join("")}</Types>`],
    ["_rels/.rels", `${XML}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>`],
    ["xl/workbook.xml", `${XML}<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>${sheets.map((sh, i) => `<sheet name="${esc(sh.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join("")}</sheets></workbook>`],
    ["xl/_rels/workbook.xml.rels", `${XML}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${sheets.map((_, i) => `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join("")}<Relationship Id="rId${sheets.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>`],
    ["xl/styles.xml", `${XML}<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0"/></numFmts><fonts count="2"><font><sz val="11"/><name val="맑은 고딕"/></font><font><b/><sz val="11"/><name val="맑은 고딕"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFE3F1EA"/></patternFill></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="3"><xf/><xf fontId="1" fillId="2" applyFont="1" applyFill="1"/><xf numFmtId="164" applyNumberFormat="1"/></cellXfs></styleSheet>`],
    ...sheets.map((sh, i): [string, string] => [`xl/worksheets/sheet${i + 1}.xml`, sheetXml(sh)]),
  ];
}

// --- 압축 없는 zip ---------------------------------------------------------------------------------
const CRC = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; }
  return t;
})();
function crc32(b: Uint8Array) { let c = 0xffffffff; for (const x of b) c = CRC[(c ^ x) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; }

export function zip(files: [string, string][]): Uint8Array {
  const enc = new TextEncoder();
  const parts: Uint8Array[] = [];
  const central: Uint8Array[] = [];
  let offset = 0;
  for (const [name, body] of files) {
    const n = enc.encode(name);
    const data = enc.encode(body);
    const crc = crc32(data);
    const local = new DataView(new ArrayBuffer(30));
    local.setUint32(0, 0x04034b50, true); local.setUint16(4, 20, true); local.setUint16(6, 0x0800, true);
    local.setUint32(14, crc, true); local.setUint32(18, data.length, true); local.setUint32(22, data.length, true);
    local.setUint16(26, n.length, true);
    parts.push(new Uint8Array(local.buffer), n, data);
    const cd = new DataView(new ArrayBuffer(46));
    cd.setUint32(0, 0x02014b50, true); cd.setUint16(4, 20, true); cd.setUint16(6, 20, true); cd.setUint16(8, 0x0800, true);
    cd.setUint32(16, crc, true); cd.setUint32(20, data.length, true); cd.setUint32(24, data.length, true);
    cd.setUint16(28, n.length, true); cd.setUint32(42, offset, true);
    central.push(new Uint8Array(cd.buffer), n);
    offset += 30 + n.length + data.length;
  }
  const cdSize = central.reduce((a, b) => a + b.length, 0);
  const end = new DataView(new ArrayBuffer(22));
  end.setUint32(0, 0x06054b50, true); end.setUint16(8, files.length, true); end.setUint16(10, files.length, true);
  end.setUint32(12, cdSize, true); end.setUint32(16, offset, true);
  const all = [...parts, ...central, new Uint8Array(end.buffer)];
  const out = new Uint8Array(all.reduce((a, b) => a + b.length, 0));
  let p = 0;
  for (const a of all) { out.set(a, p); p += a.length; }
  return out;
}
