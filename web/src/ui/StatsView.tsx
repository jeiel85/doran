/** 통계: 카테고리별(하위는 상위로 묶음, D-37), 사람별, 많이 쓴 곳, 최근 6개월. */
import { useMemo, useState } from "preact/hooks";
import { todayDay } from "../core/date";
import { cell, num, won } from "../core/fmt";
import type { Kind } from "../ledger/model";
import { type Entry, FAMILY, PC_SELF, byCategory, byMember, topMerchants, trend } from "../ledger/stats";
import type { Ctx } from "./Main";
import { CatIcon } from "./parts";
import { Bird, Rings } from "./Scene";

export function StatsView({ ctx, list, start }: { ctx: Ctx; list: Entry[]; start: number }) {
  const s = ctx.engine.state;
  const [kind, setKind] = useState<Kind>("e");
  const cats = useMemo(() => byCategory(list, kind, s), [list, kind, s]);
  const total = cats.reduce((n, [, v]) => n + v, 0);
  const people = useMemo(() => byMember(list, "e", s), [list, s]);
  const peopleTotal = people.reduce((n, [, v]) => n + v, 0);
  const shops = useMemo(() => topMerchants(list, 8), [list]);
  const months = useMemo(() => trend(s, PC_SELF, 6, todayDay(), start), [s, start]);
  const max = Math.max(1, ...months.map((m) => Math.max(m.expense, m.income)));

  const ring = useMemo(() => cats.map(([, v], i): [string, number] => [`--c${i % 10}`, v]), [cats]);

  return (
    <section class="stats">
      <div class="card">
        <div class="card-head">
          <h3>카테고리별</h3>
          <div class="seg" role="radiogroup" aria-label="지출·수입">
            <button role="radio" aria-checked={kind === "e"} class={kind === "e" ? "on" : ""} onClick={() => setKind("e")}>지출</button>
            <button role="radio" aria-checked={kind === "i"} class={kind === "i" ? "on" : ""} onClick={() => setKind("i")}>수입</button>
          </div>
        </div>
        {cats.length === 0 ? <p class="muted">이 기간에 {kind === "e" ? "지출" : "수입"}이 없어요.</p> : (
          <div class="with-rings">
          <Rings values={ring} size={264}><span>{kind === "e" ? "쓴 돈" : "들어온 돈"}</span><b>{won(total)}</b></Rings>
          <ul class="bars">
            {cats.map(([id, v], i) => {
              const c = s.category(id);
              const pct = total > 0 ? (v / total) * 100 : 0;
              return (
                <li key={id}>
                  <CatIcon cat={c} size={26} />
                  <span class="bar-name">{c?.name ?? "기타"}</span>
                  <span class="bar-track"><span class={`bar-fill c${i % 10}`} style={{ width: `${pct}%` }} /></span>
                  <span class="bar-pct">{pct.toFixed(1)}%</span>
                  <span class="bar-val">{won(v)}</span>
                </li>
              );
            })}
          </ul>
          </div>
        )}
      </div>

      <div class="two">
        <div class="card">
          <h3>사람별 지출</h3>
          {people.length === 0 ? <p class="muted">지출이 없어요.</p> : (
            <ul class="bars people">
              {people.map(([id, v]) => {
                const m = id === FAMILY ? null : s.member(id);
                const name = id === FAMILY ? "가족 카드" : m?.name ?? "모름";
                return (
                  <li key={id ?? "none"}>
                    {m ? <Bird color={m.color} size={30} /> : <span class="dot fam" />}
                    <span class="bar-name">{name}</span>
                    <span class="bar-track"><span class={`bar-fill ${m ? `p${m.color % 6}` : "c0"}`} style={{ width: `${peopleTotal ? (v / peopleTotal) * 100 : 0}%` }} /></span>
                    <span class="bar-val">{won(v)}</span>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
        <div class="card">
          <h3>많이 쓴 곳</h3>
          {shops.length === 0 ? <p class="muted">지출이 없어요.</p> : (
            <ol class="shops">{shops.map(([name, v]) => <li key={name}><span>{name}</span><b>{won(v)}</b></li>)}</ol>
          )}
        </div>
      </div>

      <div class="card">
        <h3>최근 6개월</h3>
        <div class="trend" role="img" aria-label="최근 6개월 지출과 수입">
          {months.map((m) => (
            <div key={m.p.key} class="trend-col">
              <div class="trend-bars">
                <span class="tb k-e-bg" style={{ height: `${(m.expense / max) * 100}%` }} title={`지출 ${num(m.expense)}원`} />
                <span class="tb k-i-bg" style={{ height: `${(m.income / max) * 100}%` }} title={`수입 ${num(m.income)}원`} />
              </div>
              <span class="trend-label">{m.p.label.m}월</span>
              <span class="trend-val k-e">-{cell(m.expense)}</span>
              <span class="trend-val k-i">+{cell(m.income)}</span>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
