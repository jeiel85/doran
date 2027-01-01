import { DEFAULT_CATEGORIES } from "./defaults";
import {
  type Account, type AllowanceSummary, type Budget, type Category, type Goal, type Household, type Json, type Link, type Member,
  type Recurring, type Txn, T, accountFrom, allowanceFrom, budgetFrom, categoryFrom, goalFrom, householdFrom, linkFrom, memberFrom,
  recurringFrom, txnFrom,
} from "./model";

/** 엔티티 한 건의 최신 상태(폰의 Db.Row). */
export interface Row { type: string; id: string; h: string; deleted: boolean; json: Json | null }

/** 화면이 보는 장부 전체(폰의 LedgerState). 받은 행으로 한 번에 만들고 고치면 새로 만듭니다. */
export class LedgerState {
  readonly household: Household;
  readonly members = new Map<string, Member>();
  readonly accounts = new Map<string, Account>();
  readonly categories = new Map<string, Category>();
  readonly txns = new Map<string, Txn>();
  readonly budgets = new Map<string, Budget>();
  readonly recurrings = new Map<string, Recurring>();
  readonly goals = new Map<string, Goal>();
  readonly allowances = new Map<string, AllowanceSummary>();
  readonly links = new Map<string, Link>();
  /** 저장할 때 덮어쓸 원래 JSON. 키는 "type:id". */
  readonly raw = new Map<string, Json>();
  private _canceled: Map<string, number> | null = null;

  constructor(rows: Iterable<Row>) {
    let household: Json | null = null;
    for (const c of DEFAULT_CATEGORIES) this.categories.set(c.id, c);
    for (const r of rows) {
      if (r.deleted || !r.json) {
        if (r.type === T.CATEGORY) this.categories.delete(r.id);
        continue;
      }
      const o = r.json;
      this.raw.set(`${r.type}:${r.id}`, o);
      switch (r.type) {
        case T.HOUSEHOLD: household = o; break;
        case T.MEMBER: this.members.set(r.id, memberFrom(r.id, o)); break;
        case T.ACCOUNT: this.accounts.set(r.id, accountFrom(r.id, o)); break;
        case T.CATEGORY: this.categories.set(r.id, categoryFrom(r.id, o)); break;
        case T.TXN: this.txns.set(r.id, txnFrom(r.id, o)); break;
        case T.BUDGET: this.budgets.set(r.id, budgetFrom(r.id, o)); break;
        case T.RECURRING: this.recurrings.set(r.id, recurringFrom(r.id, o)); break;
        case T.GOAL: this.goals.set(r.id, goalFrom(r.id, o)); break;
        case T.ALLOWANCE: this.allowances.set(r.id, allowanceFrom(r.id, o)); break;
        case T.LINK: this.links.set(r.id, linkFrom(r.id, o)); break;
      }
    }
    this.household = householdFrom(household ?? {});
  }

  member(id: string | null | undefined) { return id ? this.members.get(id) : undefined; }
  account(id: string | null | undefined) { return id ? this.accounts.get(id) : undefined; }
  category(id: string | null | undefined) { return id ? this.categories.get(id) : undefined; }

  get activeMembers(): Member[] {
    return [...this.members.values()].filter((m) => !m.removed)
      .sort((a, b) => Number(a.role === "sender") - Number(b.role === "sender") || a.order - b.order || a.name.localeCompare(b.name));
  }

  /** 취소 엔티티를 원거래에 묶은 표. 원거래 id → 취소된 금액 합. */
  get canceled(): Map<string, number> {
    if (!this._canceled) {
      const m = new Map<string, number>();
      for (const t of this.txns.values()) if (t.cancelOf) m.set(t.cancelOf, (m.get(t.cancelOf) ?? 0) + t.amount);
      this._canceled = m;
    }
    return this._canceled;
  }
}
