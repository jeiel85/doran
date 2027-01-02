/** 이 PC 설정: 한 달 시작일, 엑셀 내보내기, 동기화, 연결 끊기. */
import { useState } from "preact/hooks";
import { addMonths } from "../core/date";
import { relative } from "../core/fmt";
import type { Secrets } from "../crypto/vault";
import { PC_SELF, period } from "../ledger/stats";
import { ledgerSheets, xlsxFiles, zip } from "../ledger/xlsx";
import { clearSyncErrors, syncErrors } from "../sync/engine";
import type { Ctx } from "./Main";

export function SettingsView({ ctx, secrets, mine, setMine, onDisconnect }: {
  ctx: Ctx; secrets: Secrets; mine: number; setMine: (v: number) => void; onDisconnect: () => Promise<void>;
}) {
  const s = ctx.engine.state;
  const [months, setMonths] = useState(1);
  const [ask, setAsk] = useState(false);
  const [busy, setBusy] = useState(false);
  const st = ctx.engine.status;
  const fam = s.household.monthStartDay;

  const exportXlsx = () => {
    const start = mine >= 1 && mine <= 28 ? mine : fam;
    const periods = Array.from({ length: months }, (_, i) => period(addMonths(ctx.ym, i - months + 1), start));
    const bytes = zip(xlsxFiles(ledgerSheets(s, periods, PC_SELF)));
    const url = URL.createObjectURL(new Blob([bytes], { type: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" }));
    const a = document.createElement("a");
    const first = periods[0].label;
    const tail = months > 1 ? `~${ctx.ym.y}-${String(ctx.ym.m).padStart(2, "0")}` : "";
    a.href = url;
    a.download = `도너디-${first.y}-${String(first.m).padStart(2, "0")}${tail}.xlsx`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  };

  return (
    <section class="settings">
      <div class="card">
        <h3>이 PC</h3>
        <dl class="kv">
          <dt>가계부</dt><dd>{s.household.name}</dd>
          <dt>연결한 사람</dt><dd>{s.member(secrets.memberId)?.name ?? "모름"}</dd>
          <dt>동기화</dt><dd>{st.lastOk ? `${relative(st.lastOk)} 받음` : "아직 안 받음"}{st.pending > 0 && ` · 올릴 것 ${st.pending}건`}
            <button class="btn small" onClick={() => void ctx.engine.sync()}>지금 동기화</button></dd>
          <dt>자동 잠금</dt><dd>15분 동안 손대지 않으면 잠겨요</dd>
        </dl>
      </div>

      <SyncErrors />

      <div class="card">
        <h3>한 달 시작일</h3>
        <p class="muted small">이 PC의 화면(내역·달력·통계·예산·엑셀)에만 써요. 폰마다 따로 정하는 것과 같아요.</p>
        <select value={String(mine)} onChange={(e) => setMine(Number(e.currentTarget.value))} aria-label="한 달 시작일">
          <option value="0">가족 공통 ({fam}일)</option>
          {Array.from({ length: 28 }, (_, i) => i + 1).map((d) => <option key={d} value={String(d)}>{d}일</option>)}
        </select>
      </div>

      <div class="card">
        <h3>엑셀로 내보내기</h3>
        <p class="muted small">지금 보는 달까지 거슬러 고른 만큼. '내역'과 '카테고리별' 시트가 들어가요(자산 시트는 폰에서).</p>
        <div class="row">
          <select value={String(months)} onChange={(e) => setMonths(Number(e.currentTarget.value))} aria-label="기간">
            <option value="1">{ctx.ym.m}월 한 달</option>
            <option value="3">최근 3개월</option>
            <option value="6">최근 6개월</option>
            <option value="12">최근 12개월</option>
          </select>
          <button class="btn primary" onClick={exportXlsx}>엑셀 파일 받기</button>
        </div>
        <p class="muted small">받은 파일은 암호화되지 않은 평문이에요. 다 보면 지워 주세요.</p>
      </div>

      <div class="card">
        <h3>이 PC 연결 끊기</h3>
        <p class="muted small">이 브라우저에 저장된 가계부 사본과 키를 지우고, 가족 기기 목록에서 이 PC를 빼요. 가족 장부는 그대로예요.</p>
        {!ask ? <button class="btn danger" onClick={() => setAsk(true)}>연결 끊기</button> : (
          <div class="confirm">
            <p>정말 끊을까요? 다시 쓰려면 폰에서 새 초대 링크를 만들어야 해요.</p>
            <div class="row">
              <button class="btn danger" disabled={busy} onClick={async () => { setBusy(true); await onDisconnect(); }}>{busy ? "끊는 중…" : "끊기"}</button>
              <button class="btn" onClick={() => setAsk(false)}>취소</button>
            </div>
          </div>
        )}
      </div>
    </section>
  );
}

/** 최근 동기화 오류(#112): 알약에서 사라진 뒤에도 무엇이 언제 실패했는지 봅니다. 없으면 보이지 않습니다. */
function SyncErrors() {
  const [list, setList] = useState(syncErrors);
  if (list.length === 0) return null;
  return (
    <div class="card">
      <h3>최근 동기화 오류</h3>
      <p class="muted small">이 PC에서 동기화가 실패한 기록이에요(최근 {list.length}건). 계속 실패하면 이 내용을 알려 주세요.</p>
      <ul class="errors">
        {list.map((e) => <li key={`${e.at}`}><span class="muted small">{relative(e.at)}</span> {e.message}</li>)}
      </ul>
      <button class="btn small" onClick={() => { clearSyncErrors(); setList([]); }}>기록 지우기</button>
    </div>
  );
}
