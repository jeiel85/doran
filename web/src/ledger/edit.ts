/**
 * PC 웹에서 내역을 고치는 규칙(DECISIONS.md D-43).
 * 알림·문자·가족 폰·고정지출이 기록한 내역은 카테고리·내용·메모·태그만 고치고, 금액·날짜·계좌·지우기는 폰에서 합니다
 * (취소·옮긴 돈 짝·두 폰 중복 거르기가 이 값에 묶여 있음). 손으로 넣은 내역은 모두 고칠 수 있습니다.
 */
import { type Json, type Kind, type Txn } from "./model";

/** 자동 기록의 금액·날짜·지우기를 웹에서 열지(사용자 결정, D-43). */
export const CAPTURED_CORE_EDITABLE = false;

export const isAuto = (t: Txn) => t.source !== "manual" && t.source !== "import";
export const coreEditable = (t: Txn) => CAPTURED_CORE_EDITABLE || !isAuto(t);

/** 태그(D-36): 띄어쓰기·쉼표로 나누고 앞의 '#'을 떼고, 같은 것은 한 번만, 20자·10개까지(Tags.parse/add). */
export const TAG_MAX_LEN = 20;
export const TAG_MAX = 10;
export function parseTags(input: string): string[] {
  const out: string[] = [];
  for (const raw of input.split(/[ ,\n\t]/)) {
    const t = raw.trim().replace(/^#+/, "").trim().slice(0, TAG_MAX_LEN);
    if (t && !out.includes(t)) out.push(t);
  }
  return out.slice(0, TAG_MAX);
}

export function usedTags(txns: Iterable<Txn>): string[] {
  const n = new Map<string, number>();
  for (const t of txns) for (const g of t.tags) n.set(g, (n.get(g) ?? 0) + 1);
  return [...n.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([k]) => k);
}

export interface TxnForm {
  kind: Kind; amount: number; at: number; categoryId: string | null; merchant: string; memo: string;
  accountId: string | null; toAccountId: string | null; memberId: string | null; tags: string[];
}

/** 고친 칸만 담은 patch. 자동 기록이면 핵심 칸은 넣지 않습니다. */
export function patchFor(t: Txn, f: TxnForm): Json {
  const p: Json = {
    categoryId: f.kind === "t" ? null : f.categoryId, merchant: f.merchant.trim(), memo: f.memo.trim(), tags: f.tags,
  };
  if (!coreEditable(t)) return p;
  Object.assign(p, {
    kind: f.kind, amount: f.amount, at: f.at, accountId: f.accountId, toAccountId: f.kind === "t" ? f.toAccountId : null,
    memberId: f.memberId, installment: f.kind === "e" ? undefined : 0, needsReview: false,
  });
  if (p.installment === undefined) delete p.installment;
  // 종류를 손으로 바꾼 은행 출금은 사용자가 정한 것이라 다시 자동 판정하지 않습니다(EntryScreen, D-26).
  if (t.move && f.kind !== t.kind) p.move = f.kind === "t" ? "user" : "kept";
  return p;
}

/** 새로 손으로 넣는 내역의 JSON(Txn.json()과 같은 칸). */
export function newTxnJson(f: TxnForm, installId: string, now = Date.now()): Json {
  return {
    kind: f.kind, amount: f.amount, at: f.at, accountId: f.accountId, toAccountId: f.kind === "t" ? f.toAccountId : null,
    categoryId: f.kind === "t" ? null : f.categoryId, merchant: f.merchant.trim(), memo: f.memo.trim(), memberId: f.memberId,
    source: "manual", installment: 0, cancelOf: null, cumulative: null, issuer: null, cardLabel: null, foreign: null,
    needsReview: false, receiptIds: [], private: false, personal: false, recurringId: null, createdBy: installId, createdAt: now,
    move: null, tags: f.tags,
  };
}
