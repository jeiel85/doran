/** 한 달 내역 표: 거르기·검색, 여러 건 골라 카테고리·태그 한 번에(D-43). */
import { useMemo, useState } from "preact/hooks";
import { num } from "../core/fmt";
import { parseTags, usedTags } from "../ledger/edit";
import { type Kind, T } from "../ledger/model";
import type { LedgerState } from "../ledger/state";
import { type Entry, FAMILY, destination, origin } from "../ledger/stats";
import type { Ctx } from "./Main";
import { Amount, CatIcon, categoryOptions, dateLabel, timeLabel } from "./parts";

interface Filter { q: string; kind: "" | Kind; member: string; cat: string; account: string; excluded: boolean }

function matches(s: LedgerState, e: Entry, f: Filter): boolean {
  const t = e.txn;
  if (f.kind && t.kind !== f.kind) return false;
  if (!f.excluded && !e.counted && !e.allowanceSummary) return false;
  if (f.member === FAMILY) { if (!s.account(t.accountId)?.family) return false; }
  else if (f.member && t.memberId !== f.member) return false;
  if (f.cat) {
    const c = t.categoryId;
    if (c !== f.cat && s.category(c)?.parentId !== f.cat) return false;
  }
  if (f.account && t.accountId !== f.account && t.toAccountId !== f.account) return false;
  const q = f.q.trim();
  if (q) {
    if (q.startsWith("#")) { const tag = q.slice(1).trim(); return tag !== "" && t.tags.includes(tag); }
    const hay = [t.merchant, t.memo, s.category(t.categoryId)?.name ?? "", s.account(t.accountId)?.name ?? t.cardLabel ?? "", ...t.tags, String(t.amount)]
      .join(" ").toLowerCase();
    if (!hay.includes(q.toLowerCase().replace(/,/g, ""))) return false;
  }
  return true;
}

export function LedgerView({ ctx, list, day }: { ctx: Ctx; list: Entry[]; day?: string }) {
  const s = ctx.engine.state;
  const [f, setF] = useState<Filter>({ q: "", kind: "", member: "", cat: "", account: "", excluded: true });
  const [sel, setSel] = useState<Set<string>>(new Set());
  const [bulkCat, setBulkCat] = useState("");
  const [bulkTag, setBulkTag] = useState("");
  const [note, setNote] = useState<string | null>(null);
  const shown = useMemo(() => list.filter((e) => matches(s, e, f)), [list, f, s]);
  const editable = shown.filter((e) => !e.allowanceSummary);
  const tags = useMemo(() => usedTags(s.txns.values()).slice(0, 12), [s]);
  const accounts = [...s.accounts.values()].filter((a) => !a.hidden).sort((a, b) => a.order - b.order);
  const members = s.activeMembers;
  const hasFamilyCard = accounts.some((a) => a.family);

  const sumOut = shown.filter((e) => e.counted && e.txn.kind === "e").reduce((n, e) => n + e.net, 0);
  const sumIn = shown.filter((e) => e.counted && e.txn.kind === "i").reduce((n, e) => n + e.net, 0);
  const toggle = (id: string) => { const n = new Set(sel); if (n.has(id)) n.delete(id); else n.add(id); setSel(n); };
  const allOn = editable.length > 0 && editable.every((e) => sel.has(e.txn.id));

  const applyCategory = async () => {
    const cat = s.category(bulkCat);
    if (!cat) return;
    const targets = [...sel].map((id) => s.txns.get(id)).filter((t) => t && t.kind === cat.kind);
    const skipped = sel.size - targets.length;
    await ctx.engine.saveAll(targets.map((t) => ({ type: T.TXN, id: t!.id, patch: { categoryId: cat.id } })));
    setNote(`${targets.length}건을 '${cat.name}'(으)로 바꿨어요.` + (skipped > 0 ? ` 종류가 다른 ${skipped}건은 그대로 뒀어요.` : ""));
    setSel(new Set());
  };
  const applyTags = async () => {
    const add = parseTags(bulkTag);
    if (add.length === 0) return;
    const targets = [...sel].map((id) => s.txns.get(id)).filter(Boolean);
    await ctx.engine.saveAll(targets.map((t) => ({ type: T.TXN, id: t!.id, patch: { tags: parseTags([...t!.tags, ...add].join(" ")) } })));
    setNote(`${targets.length}건에 태그 ${add.map((x) => `#${x}`).join(" ")}를 붙였어요.`);
    setBulkTag("");
    setSel(new Set());
  };
  const selKinds = new Set([...sel].map((id) => s.txns.get(id)?.kind));

  return (
    <section class="ledger">
      {!day && (
        <div class="filters">
          <input class="search" type="search" placeholder="검색: 가맹점·메모·금액, #태그" value={f.q} onInput={(e) => setF({ ...f, q: e.currentTarget.value })} aria-label="검색" />
          <select value={f.kind} onChange={(e) => setF({ ...f, kind: e.currentTarget.value as Filter["kind"] })} aria-label="구분">
            <option value="">전체</option><option value="e">지출</option><option value="i">수입</option><option value="t">이체</option>
          </select>
          <select value={f.member} onChange={(e) => setF({ ...f, member: e.currentTarget.value })} aria-label="사람">
            <option value="">모든 사람</option>
            {hasFamilyCard && <option value={FAMILY}>가족 카드</option>}
            {members.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
          </select>
          <select value={f.cat} onChange={(e) => setF({ ...f, cat: e.currentTarget.value })} aria-label="카테고리">
            <option value="">모든 카테고리</option>
            <optgroup label="지출">{categoryOptions(s, "e").map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}</optgroup>
            <optgroup label="수입">{categoryOptions(s, "i").map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}</optgroup>
          </select>
          <select value={f.account} onChange={(e) => setF({ ...f, account: e.currentTarget.value })} aria-label="계좌·카드">
            <option value="">모든 계좌·카드</option>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
          <label class="check"><input type="checkbox" checked={f.excluded} onChange={(e) => setF({ ...f, excluded: e.currentTarget.checked })} />합계 제외도 보기</label>
          {tags.length > 0 && (
            <div class="tag-row">{tags.map((t) => (
              <button key={t} class={`chip${f.q === `#${t}` ? " on" : ""}`} onClick={() => setF({ ...f, q: f.q === `#${t}` ? "" : `#${t}` })}>#{t}</button>
            ))}</div>
          )}
        </div>
      )}

      {sel.size > 0 && (
        <div class="bulk" role="region" aria-label="고른 내역 한 번에 바꾸기">
          <b>{sel.size}건 골랐어요</b>
          <select value={bulkCat} onChange={(e) => setBulkCat(e.currentTarget.value)} aria-label="바꿀 카테고리">
            <option value="">카테고리 고르기</option>
            {(["e", "i"] as Kind[]).filter((k) => selKinds.has(k)).map((k) => (
              <optgroup key={k} label={k === "e" ? "지출" : "수입"}>{categoryOptions(s, k).map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}</optgroup>
            ))}
          </select>
          <button class="btn primary" disabled={!bulkCat} onClick={() => void applyCategory()}>카테고리 바꾸기</button>
          <input value={bulkTag} onInput={(e) => setBulkTag(e.currentTarget.value)} placeholder="태그 (예: 제주여행)" aria-label="붙일 태그" />
          <button class="btn" disabled={!bulkTag.trim()} onClick={() => void applyTags()}>태그 붙이기</button>
          <button class="btn link" onClick={() => setSel(new Set())}>고르기 취소</button>
        </div>
      )}
      {note && <p class="note" role="status">{note} <button class="btn link" onClick={() => setNote(null)}>닫기</button></p>}

      {shown.length === 0 ? (
        <div class="empty"><img src="art/art_empty.webp" alt="" width="120" height="120" /><p>{list.length === 0 ? "이 기간에 기록된 내역이 없어요." : "조건에 맞는 내역이 없어요."}</p></div>
      ) : (
        <div class="table-wrap">
          <table class="txns">
            <thead>
              <tr>
                <th class="c-sel"><input type="checkbox" aria-label="모두 고르기" checked={allOn}
                  onChange={() => setSel(allOn ? new Set() : new Set(editable.map((e) => e.txn.id)))} /></th>
                <th>날짜</th><th>내용</th><th>카테고리</th><th>계좌·카드</th><th>사람</th><th class="num">금액</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((e) => <Row key={e.txn.id} ctx={ctx} e={e} sel={sel.has(e.txn.id)} toggle={toggle} />)}
            </tbody>
            <tfoot>
              <tr><td colSpan={6}>{shown.length}건 · 합계에 드는 것만</td>
                <td class="num"><span class="k-e">-{num(sumOut)}</span><br /><span class="k-i">+{num(sumIn)}</span></td></tr>
            </tfoot>
          </table>
        </div>
      )}
    </section>
  );
}

function Row({ ctx, e, sel, toggle }: { ctx: Ctx; e: Entry; sel: boolean; toggle: (id: string) => void }) {
  const s = ctx.engine.state;
  const t = e.txn;
  const cat = s.category(t.categoryId);
  const member = s.member(t.memberId);
  const acc = s.account(t.accountId);
  const where = destination(s, t);
  const from = where ? null : origin(s, t);
  const open = () => { if (!e.allowanceSummary) ctx.openTxn(t.id); };
  return (
    <tr class={`${e.counted ? "" : "dim"}${sel ? " sel" : ""}${e.allowanceSummary ? " summary-row" : ""}`} onClick={open}>
      <td class="c-sel" onClick={(x) => x.stopPropagation()}>
        {!e.allowanceSummary && <input type="checkbox" checked={sel} onChange={() => toggle(t.id)} aria-label="고르기" />}
      </td>
      <td class="c-date">{dateLabel(t.at)}<span class="muted small">{e.allowanceSummary ? "" : timeLabel(t.at)}</span></td>
      <td class="c-what">
        <span class="merchant">{t.merchant || cat?.name || "(내용 없음)"}</span>
        {t.memo && <span class="memo">{t.memo}</span>}
        <span class="badges">
          {e.canceled && <i class="badge">취소</i>}
          {!e.canceled && e.net !== t.amount && !e.allowanceSummary && <i class="badge">부분취소</i>}
          {!e.counted && <i class="badge">합계 제외</i>}
          {t.needsReview && <i class="badge warn">확인 필요</i>}
          {t.receiptIds.length > 0 && <i class="badge">영수증</i>}
          {where && <i class="badge">→ {where}</i>}
          {from && <i class="badge">← {from}</i>}
          {t.tags.map((g) => <i key={g} class="tag">#{g}</i>)}
        </span>
      </td>
      <td class="c-cat">{t.kind !== "t" && <><CatIcon cat={cat} size={22} />{cat?.name ?? "기타"}</>}</td>
      <td class="c-acc">{acc?.name ?? t.cardLabel ?? ""}</td>
      <td class="c-who">{member && <><span class={`dot m${member.color % 6}`} />{member.name}</>}</td>
      <td class="num"><Amount kind={t.kind} value={e.net} strike={e.canceled} /></td>
    </tr>
  );
}
