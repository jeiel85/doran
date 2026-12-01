/** 예산 보기(정하는 것은 폰의 예산 화면에서). 이월(D-39)은 가족 공통 한 달로 셉니다. */
import { daysBetween, todayDay } from "../core/date";
import { won } from "../core/fmt";
import { type BudgetLine, type Entry, PC_SELF, budgets, carryIn } from "../ledger/stats";
import type { Ctx } from "./Main";
import { CatIcon } from "./parts";

export function BudgetView({ ctx, list }: { ctx: Ctx; list: Entry[] }) {
  const s = ctx.engine.state;
  const carry = carryIn(s, ctx.p, PC_SELF);
  const { total, lines } = budgets(s, list, carry);
  const today = todayDay();
  const inside = today >= ctx.p.start && today < ctx.p.end;
  const left = inside ? daysBetween(today, ctx.p.end) : 0;

  if (!total && lines.length === 0) {
    return <section class="card"><h3>예산</h3><p class="muted">아직 정한 예산이 없어요. 예산은 폰의 둥지 → 예산에서 정하면 여기에도 보여요.</p></section>;
  }
  return (
    <section class="budget">
      {total && (
        <div class="card">
          <h3>이번 달 전체 예산</h3>
          <Line l={total} label="전체" />
          <p class="muted small">
            {carry > 0 && `지난달에서 넘어온 ${won(carry)} 포함 · `}
            {inside && total.budget > total.spent && left > 0 && `남은 ${left}일 동안 하루 ${won(Math.floor((total.budget - total.spent) / left))}씩 쓸 수 있어요`}
          </p>
        </div>
      )}
      {lines.length > 0 && (
        <div class="card">
          <h3>카테고리 예산</h3>
          {lines.map((l) => <Line key={l.categoryId} l={l} label={s.category(l.categoryId)?.name ?? "기타"} icon={<CatIcon cat={s.category(l.categoryId)} size={24} />} />)}
        </div>
      )}
    </section>
  );
}

function Line({ l, label, icon }: { l: BudgetLine; label: string; icon?: preact.ComponentChildren }) {
  const pct = Math.min(100, l.ratio * 100);
  const state = l.ratio >= 1 ? "over" : l.ratio >= 0.8 ? "near" : "ok";
  return (
    <div class={`bline ${state}`}>
      <div class="bline-head">{icon}<span>{label}</span><b>{won(l.spent)} / {won(l.budget)}</b></div>
      <div class="bar-track"><span class="bar-fill" style={{ width: `${pct}%` }} /></div>
      <span class="small">{l.ratio >= 1 ? `${won(l.spent - l.budget)} 넘었어요` : `${won(l.budget - l.spent)} 남았어요`}</span>
    </div>
  );
}
