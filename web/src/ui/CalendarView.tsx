/** 비주얼식 달력(D-30): 칸마다 지출 -, 수입 +, 오른쪽에 그 주 합계. 날을 누르면 그날 내역. */
import { useMemo } from "preact/hooks";
import { addDays, atDay, millis, parseDay, todayDay, weekday, ymKey } from "../core/date";
import { cell } from "../core/fmt";
import { PC_SELF, byDay, calendarRange, entries } from "../ledger/stats";
import { LedgerView } from "./LedgerView";
import type { Ctx } from "./Main";
import { DayBloom } from "./Scene";
import { sizeRef } from "../scene/scene";

const HEAD = ["일", "월", "화", "수", "목", "금", "토"];

/** [titled]: 왼쪽에서 고른 달과 다른 달을 보여 줄 때 달 이름을 적습니다. */
export function CalendarView({ ctx, titled, picked, setPicked }: { ctx: Ctx; titled: boolean; picked: string | null; setPicked: (d: string | null) => void }) {
  const s = ctx.engine.state;
  const [from, to] = calendarRange(ctx.ym);
  // 앞뒤 달 날짜도 흐리게 보여 주므로 달력 범위 전체를 읽고, 용돈 월 합계 줄은 그 달 1일에 둡니다(Stats.entries summaryAt).
  const all = useMemo(() => entries(s,
    { label: ctx.ym, start: from, end: to, startMs: millis(from), endMs: millis(to), key: ymKey(ctx.ym) },
    PC_SELF, true, millis(atDay(ctx.ym, 1))), [s, from, to]);
  const days = useMemo(() => byDay(all), [all]);
  // 꽃 크기의 기준은 그 달 날들입니다(홈의 가지와 같은 규칙).
  const ref = useMemo(() => sizeRef([...days].filter(([d]) => parseDay(d).m === ctx.ym.m).map(([, v]) => ({ spent: v[0], income: 0, planned: false }))), [days, ctx.ym.m]);
  const today = todayDay();
  const weeks: string[][] = [];
  for (let d = from; d < to; d = addDays(d, 7)) weeks.push([0, 1, 2, 3, 4, 5, 6].map((i) => addDays(d, i)));
  const dayList = picked ? all.filter((e) => !e.allowanceSummary && new Date(e.txn.at).toDateString() === new Date(millis(picked)).toDateString()) : [];

  return (
    <section class="calendar">
      {titled && <h3 class="cal-title">{ctx.ym.y}년 {ctx.ym.m}월</h3>}
      <div class="cal-grid" role="grid" aria-label={`${ctx.ym.y}년 ${ctx.ym.m}월 달력`}>
        {HEAD.map((h, i) => <div key={h} class={`cal-head w${i}`}>{h}</div>)}
        <div class="cal-head">주 합계</div>
        {weeks.map((w) => {
          const sumOut = w.reduce((n, d) => n + (days.get(d)?.[0] ?? 0), 0);
          const sumIn = w.reduce((n, d) => n + (days.get(d)?.[1] ?? 0), 0);
          return (
            <>
              {w.map((d) => {
                const v = days.get(d);
                const other = parseDay(d).m !== ctx.ym.m;
                return (
                  <button key={d} class={`cal-cell w${weekday(d)}${other ? " other" : ""}${d === today ? " today" : ""}${picked === d ? " on" : ""}`}
                    onClick={() => setPicked(picked === d ? null : d)} aria-label={`${d} 지출 ${v?.[0] ?? 0}원 수입 ${v?.[1] ?? 0}원`}>
                    <span class="cal-day"><span class="dnum">{parseDay(d).d}</span>{v && !other && <DayBloom month={ctx.ym.m} spent={v[0]} day={parseDay(d).d} sizeBase={ref} />}</span>
                    {v && v[0] > 0 && <span class="k-e">-{cell(v[0])}</span>}
                    {v && v[1] > 0 && <span class="k-i">+{cell(v[1])}</span>}
                  </button>
                );
              })}
              <div class="cal-week">
                {sumOut > 0 && <span class="k-e">-{cell(sumOut)}</span>}
                {sumIn > 0 && <span class="k-i">+{cell(sumIn)}</span>}
              </div>
            </>
          );
        })}
      </div>
      {picked && (
        <div class="day-list">
          <div class="day-head">
            <h3>{parseDay(picked).m}월 {parseDay(picked).d}일</h3>
            <button class="btn" onClick={() => ctx.openTxn("new", { at: millis(picked) + 12 * 3_600_000 })}>+ 이날 내역 넣기</button>
          </div>
          <LedgerView ctx={ctx} list={dayList} day={picked} />
        </div>
      )}
    </section>
  );
}
