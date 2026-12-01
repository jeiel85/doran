/** 내역 고치기·넣기. 자동 기록은 카테고리·내용·메모·태그만(edit.ts, D-43). */
import { useState } from "preact/hooks";
import { dateTimeText, fromLocalInput, toLocalInput } from "../core/date";
import { num } from "../core/fmt";
import { newId } from "../crypto/crypto";
import { EXPENSE_FALLBACK, INCOME_FALLBACK } from "../ledger/defaults";
import { type TxnForm, coreEditable, isAuto, newTxnJson, parseTags, patchFor } from "../ledger/edit";
import { type Kind, KIND_LABEL, SOURCE_LABEL, T } from "../ledger/model";
import { destination, origin } from "../ledger/stats";
import type { Ctx } from "./Main";
import { Modal, Receipt, categoryOptions } from "./parts";

export function TxnDialog({ ctx, id, at, onClose }: { ctx: Ctx; id: string | "new"; at?: number; onClose: () => void }) {
  const s = ctx.engine.state;
  const orig = id === "new" ? undefined : s.txns.get(id);
  const [f, setF] = useState<TxnForm>(() => orig ? {
    kind: orig.kind, amount: orig.amount, at: orig.at, categoryId: orig.categoryId, merchant: orig.merchant, memo: orig.memo,
    accountId: orig.accountId, toAccountId: orig.toAccountId, memberId: orig.memberId, tags: orig.tags,
  } : {
    kind: "e", amount: 0, at: at ?? Date.now(), categoryId: EXPENSE_FALLBACK, merchant: "", memo: "",
    accountId: null, toAccountId: null, memberId: ctx.me, tags: [],
  });
  const [tagText, setTagText] = useState(f.tags.map((t) => `#${t}`).join(" "));
  const [amountText, setAmountText] = useState(f.amount ? num(f.amount) : "");
  const [err, setErr] = useState<string | null>(null);
  const [askDelete, setAskDelete] = useState(false);
  const [busy, setBusy] = useState(false);

  if (id !== "new" && !orig) {
    return <Modal title="내역" onClose={onClose}><p class="muted">이 내역은 다른 기기에서 지워졌어요.</p></Modal>;
  }
  const core = !orig || coreEditable(orig);
  const accounts = [...s.accounts.values()].filter((a) => !a.hidden || a.id === f.accountId || a.id === f.toAccountId).sort((a, b) => a.order - b.order);
  const members = s.activeMembers.filter((m) => m.role !== "sender" || m.id === f.memberId);
  const cancels = orig ? [...s.txns.values()].filter((t) => t.cancelOf === orig.id) : [];

  const setKind = (k: Kind) => setF({ ...f, kind: k, categoryId: k === "t" ? null : s.category(f.categoryId)?.kind === k ? f.categoryId : k === "i" ? INCOME_FALLBACK : EXPENSE_FALLBACK });

  const save = async (e: Event) => {
    e.preventDefault();
    setErr(null);
    const amount = Number(amountText.replace(/[^0-9]/g, ""));
    const form: TxnForm = { ...f, amount: core ? amount : f.amount, tags: parseTags(tagText) };
    if (core && (!Number.isFinite(amount) || amount <= 0)) return setErr("금액을 넣어 주세요.");
    if (form.kind === "t" && (!form.accountId || !form.toAccountId)) return setErr("이체는 보낸 곳과 받은 곳을 골라 주세요.");
    setBusy(true);
    try {
      if (orig) await ctx.engine.save(T.TXN, orig.id, patchFor(orig, form));
      else await ctx.engine.save(T.TXN, newId(), newTxnJson(form, ctx.engine.session.installId));
      onClose();
    } catch (x) {
      setErr(`저장하지 못했어요 (${x instanceof Error ? x.message : String(x)})`);
      setBusy(false);
    }
  };

  const remove = async () => {
    if (!orig) return;
    setBusy(true);
    await ctx.engine.deleteTxns([orig.id]);
    onClose();
  };

  const dest = orig && destination(s, orig);
  const from = orig && !dest ? origin(s, orig) : null;

  return (
    <Modal title={orig ? "내역 고치기" : "내역 넣기"} onClose={onClose}>
      <form class="txn-form" onSubmit={save}>
        {orig && isAuto(orig) && (
          <p class="info">{SOURCE_LABEL[orig.source]}로 기록된 내역이에요.{!core && " 금액·날짜·계좌를 고치거나 지우는 것은 폰에서 해 주세요 — 취소·옮긴 돈·중복 거르기가 이 값에 묶여 있어요."}</p>
        )}
        <div class="seg" role="radiogroup" aria-label="구분">
          {(["e", "i", "t"] as Kind[]).map((k) => (
            <button type="button" key={k} role="radio" aria-checked={f.kind === k} class={f.kind === k ? "on" : ""} disabled={!core} onClick={() => setKind(k)}>{KIND_LABEL[k]}</button>
          ))}
        </div>
        <div class="grid2">
          <label>금액
            <input inputMode="numeric" value={amountText} disabled={!core} autoFocus={!orig}
              onInput={(e) => { const d = e.currentTarget.value.replace(/[^0-9]/g, ""); setAmountText(d ? num(Number(d)) : ""); }} />
          </label>
          <label>날짜·시각
            {core ? <input type="datetime-local" value={toLocalInput(f.at)} onInput={(e) => { const v = fromLocalInput(e.currentTarget.value); if (v) setF({ ...f, at: v }); }} />
              : <input value={dateTimeText(f.at)} disabled />}
          </label>
        </div>
        {f.kind !== "t" && (
          <label>카테고리
            <select value={f.categoryId ?? ""} onChange={(e) => setF({ ...f, categoryId: e.currentTarget.value })}>
              {categoryOptions(s, f.kind, f.categoryId).map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
            </select>
          </label>
        )}
        <label>내용(가맹점)<input value={f.merchant} onInput={(e) => setF({ ...f, merchant: e.currentTarget.value })} maxLength={80} /></label>
        <label>메모<textarea value={f.memo} onInput={(e) => setF({ ...f, memo: e.currentTarget.value })} rows={2} maxLength={500} /></label>
        <label>태그<input value={tagText} onInput={(e) => setTagText(e.currentTarget.value)} placeholder="#제주여행 #명절" /></label>
        <div class="grid2">
          <label>{f.kind === "t" ? "보낸 곳" : "계좌·카드"}
            <select value={f.accountId ?? ""} disabled={!core} onChange={(e) => setF({ ...f, accountId: e.currentTarget.value || null })}>
              <option value="">{orig?.cardLabel ?? "없음"}</option>
              {accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
            </select>
          </label>
          {f.kind === "t" ? (
            <label>받은 곳
              <select value={f.toAccountId ?? ""} disabled={!core} onChange={(e) => setF({ ...f, toAccountId: e.currentTarget.value || null })}>
                <option value="">고르기</option>
                {accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
              </select>
            </label>
          ) : (
            <label>사람
              <select value={f.memberId ?? ""} disabled={!core} onChange={(e) => setF({ ...f, memberId: e.currentTarget.value || null })}>
                {members.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
              </select>
            </label>
          )}
        </div>
        {(dest || from || cancels.length > 0 || (orig?.installment ?? 0) > 1 || orig?.foreign) && (
          <ul class="facts">
            {dest && <li>옮긴 곳: → {dest}</li>}
            {from && <li>보낸 곳: ← {from}</li>}
            {cancels.map((c) => <li key={c.id}>취소 {num(c.amount)}원 · {dateTimeText(c.at)}</li>)}
            {(orig?.installment ?? 0) > 1 && <li>{orig!.installment}개월 할부</li>}
            {orig?.foreign && <li>해외 결제 {orig.foreign}</li>}
          </ul>
        )}
        {orig && orig.receiptIds.length > 0 && (
          <div class="receipts">{orig.receiptIds.map((r) => <Receipt key={r} engine={ctx.engine} id={r} />)}</div>
        )}
        {err && <p class="err" role="alert">{err}</p>}
        <div class="actions">
          {orig && core && !askDelete && <button type="button" class="btn danger" onClick={() => setAskDelete(true)}>지우기</button>}
          {askDelete && (
            <span class="confirm-inline">
              {cancels.length > 0 ? `이 내역과 취소 ${cancels.length}건을 지울까요?` : "이 내역을 지울까요?"}
              <button type="button" class="btn danger" disabled={busy} onClick={() => void remove()}>지우기</button>
              <button type="button" class="btn" onClick={() => setAskDelete(false)}>취소</button>
            </span>
          )}
          <span class="spacer" />
          <button type="button" class="btn" onClick={onClose}>닫기</button>
          <button class="btn primary" disabled={busy}>저장</button>
        </div>
      </form>
    </Modal>
  );
}
