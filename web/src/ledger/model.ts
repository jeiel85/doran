/**
 * 장부 엔티티(폰의 model/Model.kt). 폰과 같은 JSON을 읽고, 저장할 때는 받은 JSON 위에 고친 칸만 덮어써
 * 웹이 모르는 필드를 지키지 않습니다(DECISIONS.md D-2). 기본값은 Model.kt의 from()과 같습니다.
 */
export type Json = Record<string, unknown>;

export const T = {
  HOUSEHOLD: "household", MEMBER: "member", ACCOUNT: "account", CATEGORY: "category", TXN: "txn", BUDGET: "budget",
  RECURRING: "recurring", GOAL: "goal", RULE: "rule", ALLOWANCE: "allowance", LINK: "link",
} as const;
export const ALL_TYPES: string[] = Object.values(T);

export type Kind = "e" | "i" | "t";
export const kindOf = (c: unknown): Kind => (c === "i" || c === "t" ? c : "e");
export const KIND_LABEL: Record<Kind, string> = { e: "지출", i: "수입", t: "이체" };

export type AccountType = "cash" | "bank" | "save" | "invest" | "point" | "card" | "check" | "loan";
export const ACCOUNT_LABEL: Record<AccountType, string> = {
  cash: "현금", bank: "입출금 계좌", save: "예금·적금", invest: "투자", point: "포인트·페이", card: "신용카드", check: "체크카드", loan: "대출",
};
const accountTypeOf = (c: unknown): AccountType => (typeof c === "string" && c in ACCOUNT_LABEL ? (c as AccountType) : "bank");

export const SOURCE_LABEL: Record<string, string> = {
  manual: "직접 입력", push: "앱 알림", sms: "문자", recurring: "고정지출", family: "가족이 보냄", import: "가져옴",
};
const sourceOf = (c: unknown) => (typeof c === "string" && c in SOURCE_LABEL ? c : "manual");

const str = (o: Json, k: string): string | null => (o[k] === undefined || o[k] === null ? null : String(o[k]));
const numOr = (o: Json, k: string, d: number) => (typeof o[k] === "number" ? (o[k] as number) : d);
const numN = (o: Json, k: string): number | null => (typeof o[k] === "number" ? (o[k] as number) : null);
const bool = (o: Json, k: string) => o[k] === true;
const strs = (o: Json, k: string): string[] => (Array.isArray(o[k]) ? (o[k] as unknown[]).map(String) : []);

export interface Household { name: string; monthStartDay: number; budget: number; carryOver: boolean }
export const HOUSEHOLD_ID = "home";
export const householdFrom = (o: Json): Household => ({
  name: str(o, "name") ?? "우리집",
  monthStartDay: Math.min(28, Math.max(1, numOr(o, "monthStartDay", 1))),
  budget: numOr(o, "budget", 0),
  carryOver: bool(o, "carryOver"),
});

export interface Member {
  id: string; name: string; role: string; color: number; deviceIds: string[]; allowance: number; order: number; removed: boolean;
  /** PC 웹으로 연결한 기기(D-43). 폰 가족 화면이 'PC'로 보여 줍니다. */
  webDeviceIds: string[];
}
export const memberFrom = (id: string, o: Json): Member => ({
  id, name: str(o, "name") ?? "가족", role: str(o, "role") ?? "member", color: numOr(o, "color", 0),
  deviceIds: strs(o, "deviceIds"), allowance: numOr(o, "allowance", 0), order: numOr(o, "order", 0), removed: bool(o, "removed"),
  webDeviceIds: strs(o, "webDeviceIds"),
});
export const isSender = (m: Member | undefined) => m?.role === "sender";

export interface Account {
  id: string; name: string; type: AccountType; ownerId: string | null; institution: string | null; family: boolean;
  order: number; hidden: boolean;
}
export const accountFrom = (id: string, o: Json): Account => ({
  id, name: str(o, "name") ?? "계좌", type: accountTypeOf(o.type), ownerId: str(o, "ownerId"), institution: str(o, "institution"),
  family: bool(o, "family"), order: numOr(o, "order", 0), hidden: bool(o, "hidden"),
});

export interface Category { id: string; name: string; kind: Kind; icon: string; color: number; order: number; hidden: boolean; parentId: string | null }
export const categoryFrom = (id: string, o: Json): Category => ({
  id, name: str(o, "name") ?? "기타", kind: kindOf(o.kind), icon: str(o, "icon") ?? "etc", color: numOr(o, "color", 0),
  order: numOr(o, "order", 0), hidden: bool(o, "hidden"), parentId: str(o, "parentId"),
});

export interface Txn {
  id: string; kind: Kind; amount: number; at: number; accountId: string | null; toAccountId: string | null;
  categoryId: string | null; merchant: string; memo: string; memberId: string | null; source: string; installment: number;
  cancelOf: string | null; cardLabel: string | null; issuer: string | null; foreign: string | null; needsReview: boolean; receiptIds: string[];
  private: boolean; personal: boolean; recurringId: string | null; move: string | null; tags: string[];
}
export const txnFrom = (id: string, o: Json): Txn => ({
  id, kind: kindOf(o.kind), amount: numOr(o, "amount", 0), at: numOr(o, "at", 0), accountId: str(o, "accountId"),
  toAccountId: str(o, "toAccountId"), categoryId: str(o, "categoryId"), merchant: str(o, "merchant") ?? "", memo: str(o, "memo") ?? "",
  memberId: str(o, "memberId"), source: sourceOf(o.source), installment: numOr(o, "installment", 0), cancelOf: str(o, "cancelOf"),
  cardLabel: str(o, "cardLabel"), issuer: str(o, "issuer"), foreign: str(o, "foreign"), needsReview: bool(o, "needsReview"), receiptIds: strs(o, "receiptIds"),
  private: bool(o, "private"), personal: bool(o, "personal"), recurringId: str(o, "recurringId"), move: str(o, "move"), tags: strs(o, "tags"),
});
/** 알림·문자·가족 폰이 기록한 내역(Source.captured). */
export const captured = (t: Txn) => t.source === "push" || t.source === "sms" || t.source === "family";

export interface Budget { id: string; categoryId: string; amount: number }
export const budgetFrom = (id: string, o: Json): Budget => ({ id, categoryId: str(o, "categoryId") ?? "", amount: numOr(o, "amount", 0) });

export interface Recurring {
  id: string; name: string; kind: Kind; amount: number; memberId: string | null;
  /** "m" 매월 day, "w" 매주 day(1=월…7=일), "y" 매년 month/day */
  period: string; day: number; month: number; startAt: number; endAt: number | null; paused: boolean;
}
export const recurringFrom = (id: string, o: Json): Recurring => ({
  id, name: str(o, "name") ?? "", kind: kindOf(o.kind), amount: numOr(o, "amount", 0), memberId: str(o, "memberId"),
  period: str(o, "period") ?? "m", day: numOr(o, "day", 1), month: numOr(o, "month", 1), startAt: numOr(o, "startAt", 0), endAt: numN(o, "endAt"),
  paused: bool(o, "paused"),
});

/** 저축 목표. 계좌를 이은 목표는 그 잔액이 모은 돈이라 웹이 셈하지 않습니다([saved]는 null). */
export interface Goal { id: string; name: string; target: number; saved: number | null; done: boolean; order: number }
export const goalFrom = (id: string, o: Json): Goal => ({
  id, name: str(o, "name") ?? "", target: numOr(o, "target", 0), done: bool(o, "done"), order: numOr(o, "order", 0),
  saved: str(o, "accountId") ? null : (Array.isArray(o.entries) ? o.entries : []).reduce((n: number, e: unknown) => n + numOr((e ?? {}) as Json, "amount", 0), 0),
});

export interface AllowanceSummary { id: string; memberId: string; month: string; spent: number; count: number }
export const allowanceFrom = (id: string, o: Json): AllowanceSummary => ({
  id, memberId: str(o, "memberId") ?? "", month: str(o, "month") ?? "", spent: numOr(o, "spent", 0), count: numOr(o, "count", 0),
});

export interface Link { id: string; memberId: string; key: string; revoked: boolean }
export const linkFrom = (id: string, o: Json): Link => ({ id, memberId: str(o, "memberId") ?? "", key: str(o, "key") ?? "", revoked: bool(o, "revoked") });

export { numN };
