/**
 * 동기화(폰의 sync/SyncEngine.kt + data/Ledger.kt). 받은 봉투를 가구 키(와 장부 안의 보내기 링크 키)로 풀어
 * 엔티티마다 HLC가 가장 큰 것을 씁니다(DECISIONS.md D-2). 고칠 때는 받은 JSON 위에 고친 칸만 덮어써 웹이 모르는
 * 필드를 지키고, 가구 키로 봉해 올립니다. 개인 키(나만 보는 용돈, D-7)는 PC에 없어 그 내역은 풀지 않고 둡니다.
 */
import { Hlc, SEED as HLC_SEED } from "../core/hlc";
import { SealKey, b64, fromUtf8, kidOf, opAad, randomBytes, unb64, utf8 } from "../crypto/crypto";
import { ALL_TYPES, type Json, type Link, T } from "../ledger/model";
import { LedgerState, type Row } from "../ledger/state";
import { Relay, RelayError } from "../relay/relay";
import type { OpStore, StoredOp } from "./store";

export interface Session { spaceId: string; installId: string; deviceId: string; memberId: string | null }

export type SyncPhase = "idle" | "syncing" | "offline" | "removed" | "error";
export interface SyncStatus { phase: SyncPhase; lastOk: number | null; pending: number; message?: string }

/** 동기화 오류 기록 하나(#112: 화면 알약에만 남아 사용자가 말하기 전엔 알 수 없었음). */
export interface SyncError { at: number; message: string }
const ERRORS_KEY = "doran.syncErrors";
const ERRORS_MAX = 20;

/** 이 PC에 남긴 최근 동기화 오류(최근 것이 앞). 가계부 내용은 들어가지 않고 오류 문구만 둡니다. */
export function syncErrors(storage: Pick<Storage, "getItem"> = localStorage): SyncError[] {
  try {
    const a = JSON.parse(storage.getItem(ERRORS_KEY) ?? "[]");
    return Array.isArray(a) ? a.filter((e) => typeof e?.at === "number" && typeof e?.message === "string") : [];
  } catch { return []; }
}

export function noteSyncError(message: string, at = Date.now(), storage: Pick<Storage, "getItem" | "setItem"> = localStorage) {
  const prev = syncErrors(storage);
  // 같은 오류가 이어지면 한 줄로(시각만 새로).
  const rest = prev[0]?.message === message ? prev.slice(1) : prev;
  try { storage.setItem(ERRORS_KEY, JSON.stringify([{ at, message }, ...rest].slice(0, ERRORS_MAX))); } catch { /* 저장소가 꽉 참: 기록만 빠짐 */ }
}

export function clearSyncErrors(storage: Pick<Storage, "removeItem"> = localStorage) { storage.removeItem(ERRORS_KEY); }

/**
 * 보내는 가족 폰이 링크 키로 올린 계좌는 '없을 때만 만들기'(#118, 폰 SyncEngine.senderRow와 같음): 결제마다 기본값 계좌를 새 HLC로
 * 함께 보내 가족이 고친 계좌가 초기화되고 지운 계좌가 되살아났어요. 가장 이른 HLC로 받아 이미 있는 계좌는 그대로 두고 가족의 수정이 이기게 합니다.
 */
export function senderRow(row: Row, viaLink: boolean): Row {
  return viaLink && row.type === T.ACCOUNT ? { ...row, h: HLC_SEED } : row;
}

/**
 * 끊은 링크 키로 연 봉투 [h]가 끊기(링크 행의 HLC, 끊을 때 새로 씀) 전에 쓴 것인지(#127 리뷰, 폰 SyncEngine.sentBeforeRevoke와 같음).
 * 중계에서 빼지 못한 채 끊으면 보내는 폰이 계속 올릴 수 있어, 끊은 뒤에 쓴 봉투는 받지 않습니다.
 */
export function sentBeforeRevoke(h: string, linkHlc: string | undefined): boolean {
  return linkHlc !== undefined && h <= linkHlc;
}

interface Opened { row: Row; viaLink: Link | null; late: boolean }

/**
 * 같은 PC의 다른 탭과 새로 저장한 봉투를 나누는 통로(#112). 탭들은 IndexedDB(봉투·커서·outbox)를 같이 쓰지만 장부는 탭마다
 * 메모리에 따로 풀어 두어서, 한 탭이 받거나 고친 것을 다른 탭은 다시 열 때까지 몰랐습니다(그 탭이 옛 JSON 위에 고쳐 덮어쓸 수 있음).
 */
export interface TabLink { post(ops: StoredOp[]): void; listen(fn: (ops: StoredOp[]) => void): void; close(): void }

/** 브라우저의 BroadcastChannel로 만든 [TabLink]. 가구마다 따로 둡니다. 없는 환경이면 null(탭 하나처럼 동작). */
export function tabLink(spaceId: string): TabLink | null {
  if (typeof BroadcastChannel === "undefined") return null;
  const ch = new BroadcastChannel(`doran-ops:${spaceId}`);
  return {
    post: (ops) => ch.postMessage(ops),
    listen: (fn) => { ch.onmessage = (e: MessageEvent<StoredOp[]>) => { if (Array.isArray(e.data)) fn(e.data); }; },
    close: () => ch.close(),
  };
}

/**
 * HLC의 기기 자리: 설치 id + 탭 꼬리표(#112). 탭마다 시계가 따로라 같은 엔티티를 같은 밀리초에 고치면 HLC 문자열이 똑같아져, 중계가
 * 뒤에 온 것을 무시하고 그 탭은 자기 값을 최신으로 믿은 채 다른 기기와 어긋났습니다. 꼬리표가 다르면 같은 문자열이 나올 수 없습니다.
 * 중계의 기기 자리 규칙(`[A-Za-z0-9_-]{1,32}`)에 맞게 32자 안으로 둡니다. 내역의 `by`(누가 고쳤나)는 설치 id 그대로입니다.
 */
export function hlcDevice(installId: string, tab: string = b64(randomBytes(4))): string {
  return `${installId.slice(0, 31 - tab.length)}_${tab}`;
}

export class Engine {
  state: LedgerState = new LedgerState([]);
  status: SyncStatus = { phase: "idle", lastOk: null, pending: 0 };
  private rows = new Map<string, Row>();
  private unopened: StoredOp[] = [];
  private linkKeys = new Map<string, { key: SealKey; link: Link }>();
  private readonly hlc: Hlc;
  private listeners = new Set<() => void>();
  private running: Promise<void> | null = null;
  /** 풀기는 한 번에 하나씩: 받은 봉투와 다른 탭이 알려 준 봉투가 겹쳐 들어와도 [unopened]를 잃지 않게. */
  private ingesting: Promise<void> = Promise.resolve();

  constructor(readonly relay: Relay, readonly store: OpStore, readonly hk: SealKey, readonly session: Session,
    private readonly tabs: TabLink | null = null) {
    this.hlc = new Hlc(hlcDevice(session.installId));
    tabs?.listen((ops) => { void this.fromOtherTab(ops); });
  }

  private closing = false;
  private closed: Promise<void> | null = null;

  /**
   * 다른 탭과의 통로를 닫습니다. 잠그거나 연결을 끊어 이 엔진을 버릴 때(가구 키가 메모리에 남지 않게). 새 동기화는 시작하지 않고,
   * 도는 중인 동기화는 지금 요청까지만 마친 뒤(받은 봉투를 다른 탭에 알리고 나서) 닫습니다. 먼저 닫으면 받은 봉투를 저장하고 공유
   * 커서를 올린 다음 닫힌 채널에 알리다 실패해, 다른 탭은 그 변경을 받지 못하고 다음 동기화도 올라간 커서 뒤에서 시작했습니다(#116 리뷰).
   */
  close(): Promise<void> {
    this.closing = true;
    this.closed ??= (async () => {
      await (this.again ?? this.running ?? Promise.resolve()).catch(() => undefined);
      await this.ingesting;
      this.tabs?.close();
    })();
    return this.closed;
  }

  /** 다른 탭이 받거나 고친 봉투: 이미 같은 저장소에 있으니 풀어서 이 탭의 장부에도 반영합니다. */
  private async fromOtherTab(ops: StoredOp[]) {
    try {
      await this.ingest(ops);
      this.status = { ...this.status, pending: (await this.store.outbox()).length };
      this.emit();
    } catch (e) {
      this.setStatus({ phase: "error", message: e instanceof Error ? e.message : String(e) });
    }
  }

  subscribe(fn: () => void) { this.listeners.add(fn); return () => { this.listeners.delete(fn); }; }
  private emit() { for (const fn of this.listeners) fn(); }
  private setStatus(p: Partial<SyncStatus>) {
    // 저장소가 없는 곳(시험·사생활 모드)에서는 기록만 빠집니다.
    if (p.phase === "error" && p.message) { try { noteSyncError(p.message); } catch { /* 기록 못 함 */ } }
    this.status = { ...this.status, ...p };
    this.emit();
  }

  /** PC에 저장해 둔 봉투로 장부를 엽니다(서버에 닿지 않아도 됨). */
  async load() {
    await this.ingest(await this.store.ops());
    this.status = { ...this.status, pending: (await this.store.outbox()).length };
    this.emit();
  }

  private async open(op: StoredOp, key: SealKey, link: Link | null): Promise<Opened | null> {
    const plain = await key.open(op.env, opAad(this.session.spaceId, op.ek));
    if (!plain) return null;
    let o: { t: string; id: string; h: string; d?: boolean; v?: Json | null };
    try { o = JSON.parse(fromUtf8(plain)); } catch { return null; }
    if (typeof o.t !== "string" || typeof o.id !== "string" || typeof o.h !== "string") return null;
    if ((await key.entityKey(o.t, o.id)) !== op.ek) return null;
    const deleted = o.d === true;
    const json = deleted || !o.v ? null : o.v;
    const late = link !== null && link.revoked && !sentBeforeRevoke(o.h, this.rows.get(`${T.LINK}:${link.id}`)?.h);
    return { row: senderRow({ type: o.t, id: o.id, h: o.h, deleted, json }, link !== null), viaLink: link, late };
  }

  /** 보낸 가족이 링크 키로 올릴 수 있는 것: 자기 이름으로 된 공유 거래와 자기 카드 계좌뿐(SyncEngine.allowed). */
  private allowed(o: Opened): boolean {
    const link = o.viaLink;
    if (!link) return true;
    if (o.late) return false;
    const v = o.row.json;
    if (!v) return false;
    if (o.row.type === T.TXN) return v.memberId === link.memberId && v.private !== true;
    if (o.row.type === T.ACCOUNT) return v.ownerId === link.memberId;
    return false;
  }

  private async refreshLinkKeys() {
    // 끊은 링크의 키로도 엽니다(#119): 끊기 전에 보낸 내역은 남는데(D-22), 끊은 뒤 연결한 PC가 그 봉투를 못 열어 합계가 달랐어요.
    for (const l of this.state.links.values()) {
      if (!l.key) continue;
      const raw = unb64(l.key);
      const key = await SealKey.of(raw);
      if (!this.linkKeys.has(key.kid)) this.linkKeys.set(key.kid, { key, link: l });
    }
    for (const [kid, v] of this.linkKeys) {
      const cur = this.state.links.get(v.link.id);
      if (!cur) this.linkKeys.delete(kid);
      else v.link = cur;
    }
  }

  private apply(r: Row): boolean {
    if (!ALL_TYPES.includes(r.type)) return false;
    this.hlc.observe(r.h);
    const k = `${r.type}:${r.id}`;
    const old = this.rows.get(k);
    if (old && old.h >= r.h) return false;
    if (!r.deleted && !r.json) return false;
    this.rows.set(k, r);
    return true;
  }

  /** 봉투 묶음을 풀어 적용합니다. 링크 키로만 열리는 봉투는 링크가 들어온 뒤 다시 봅니다. */
  private ingest(ops: StoredOp[]): Promise<void> {
    const next = this.ingesting.then(() => this.ingestNow(ops));
    this.ingesting = next.catch(() => undefined);
    return next;
  }

  private async ingestNow(ops: StoredOp[]) {
    const pending = [...this.unopened, ...ops];
    const left: StoredOp[] = [];
    let changed = false;
    for (const op of pending) {
      const kid = kidOf(op.env);
      if (kid === this.hk.kid) {
        const o = await this.open(op, this.hk, null);
        if (o) { changed = this.apply(o.row) || changed; continue; }
      }
      left.push(op);
    }
    if (changed) this.state = new LedgerState(this.rows.values());
    await this.refreshLinkKeys();
    const still: StoredOp[] = [];
    let viaLinks = false;
    for (const op of left) {
      const lk = this.linkKeys.get(kidOf(op.env) ?? "");
      const o = lk ? await this.open(op, lk.key, lk.link) : null;
      if (!o) { still.push(op); continue; }
      if (this.allowed(o)) viaLinks = this.apply(o.row) || viaLinks;
    }
    // 개인 키 봉투(나만 보는 용돈)는 열지 못한 채 남습니다.
    this.unopened = still;
    if (viaLinks) this.state = new LedgerState(this.rows.values());
    if (changed || viaLinks) this.emit();
  }

  /**
   * 올리고 받습니다. 도는 중에 다시 부르면 지금 회차가 끝난 뒤 한 번 더 돌아, 그사이 고친 것도 올라간 뒤에 끝납니다
   * (도는 회차에 얹기만 하면 이미 outbox를 지나간 뒤라 새 변경이 남았어요).
   */
  sync(): Promise<void> {
    if (this.closing) return Promise.resolve();
    if (this.running) {
      this.again ??= this.running.then(() => { this.again = null; return this.sync(); });
      return this.again;
    }
    this.running = this.run().finally(() => { this.running = null; });
    return this.running;
  }
  private again: Promise<void> | null = null;

  private async run() {
    this.setStatus({ phase: "syncing" });
    try {
      await this.push();
      if (!this.closing) await this.pull();
      this.setStatus({ phase: "idle", lastOk: Date.now(), pending: (await this.store.outbox()).length, message: undefined });
    } catch (e) {
      const pending = (await this.store.outbox()).length;
      if (e instanceof RelayError && e.status === 0) this.setStatus({ phase: "offline", pending });
      // 연결이 끊긴 것으로 보는 것은 중계가 확실히 답한 두 경우뿐입니다(D-23). 다른 404·401은 다음에 다시 해 봅니다.
      else if (e instanceof RelayError && ((e.status === 401 && e.code === "unauthorized") || (e.status === 404 && e.code === "space_not_found"))) {
        this.setStatus({ phase: "removed", pending, message: "이 PC는 가족 기기에서 빠졌어요. 폰에서 다시 초대해 연결해 주세요." });
      } else this.setStatus({ phase: "error", pending, message: e instanceof Error ? e.message : String(e) });
    }
  }

  private async push() {
    for (;;) {
      const out = (await this.store.outbox()).slice(0, 200);
      if (out.length === 0 || this.closing) return;
      await this.relay.push(this.session.spaceId, out.map(({ ek, h, env }) => ({ ek, h, env })));
      await this.store.ackOutbox(out.map(({ ek, h }) => ({ ek, h })));
    }
  }

  private async pull() {
    let after = await this.store.cursor();
    for (;;) {
      const page = await this.relay.pull(this.session.spaceId, after);
      const ops = page.ops.map(({ ek, h, env }) => ({ ek, h, env }));
      await this.store.putOps(ops);
      await this.store.setCursor(page.next);
      after = page.next;
      if (ops.length > 0) this.tabs?.post(ops);
      await this.ingest(ops);
      if (!page.more || this.closing) break; // 닫는 중이면 받은 쪽까지만: 남은 쪽은 다음에 연 탭이 받습니다
    }
  }

  // --- 고치기 -------------------------------------------------------------------------------------

  private async write(rows: Row[]) {
    const ops: StoredOp[] = [];
    for (const r of rows) {
      const ek = await this.hk.entityKey(r.type, r.id);
      const plain = { t: r.type, id: r.id, h: r.h, d: r.deleted, v: r.json, by: this.session.installId };
      const env = await this.hk.seal(utf8(JSON.stringify(plain)), opAad(this.session.spaceId, ek));
      ops.push({ ek, h: r.h, env });
      this.apply(r);
    }
    await this.store.putOps(ops);
    for (const op of ops) await this.store.addOutbox(op);
    this.tabs?.post(ops);
    this.state = new LedgerState(this.rows.values());
    this.status = { ...this.status, pending: (await this.store.outbox()).length };
    this.emit();
    void this.sync();
  }

  /** 엔티티 여러 건을 한 번에: 저장된 JSON 위에 [patch]의 칸만 덮어씁니다(Ledger.putAll). */
  saveAll(items: { type: string; id: string; patch: Json }[]) {
    return this.write(items.map(({ type, id, patch }) => {
      const base = this.state.raw.get(`${type}:${id}`) ?? {};
      return { type, id, h: this.hlc.next(), deleted: false, json: { ...base, ...patch } };
    }));
  }

  save(type: string, id: string, patch: Json) { return this.saveAll([{ type, id, patch }]); }

  /** 거래와, 그 거래를 취소한 취소 엔티티까지 함께 지웁니다(Ledger.deleteTxn). */
  deleteTxns(ids: string[]) {
    const all = new Set(ids);
    for (const t of this.state.txns.values()) if (t.cancelOf && all.has(t.cancelOf)) all.add(t.id);
    return this.write([...all].filter((id) => this.state.txns.has(id))
      .map((id) => ({ type: T.TXN, id, h: this.hlc.next(), deleted: true, json: null })));
  }
}
