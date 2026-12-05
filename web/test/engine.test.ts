// 웹 동기화를 실제 중계 코드(relay/src/index.js)와 node:sqlite D1 대역에 붙여 시험합니다.
// 폰 쪽은 Node crypto로 따로 짠 봉투(폰의 SyncEngine.seal과 같은 형식)로 흉내 냅니다.
import { createCipheriv, createDecipheriv, createHash, createHmac, hkdfSync, randomBytes } from "node:crypto";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
// @ts-expect-error 중계는 JS라 타입이 없습니다.
import { handle } from "../../relay/src/index.js";
import { SealKey, unb64 } from "../src/crypto/crypto";
import { Engine, type TabLink, hlcDevice } from "../src/sync/engine";
import { attachTo, claimInvite, detach } from "../src/sync/join";
import { MemoryStore, type StoredOp } from "../src/sync/store";
import { Relay } from "../src/relay/relay";
import { T } from "../src/ledger/model";

// --- D1 대역(relay/test와 같음) ---
class Stmt {
  args: unknown[] = [];
  constructor(private db: DatabaseSync, private sql: string) {}
  bind(...a: unknown[]) { this.args = a; return this; }
  async first() { return (this.db.prepare(this.sql).get(...(this.args as never[])) as unknown) ?? null; }
  async run() { const r = this.db.prepare(this.sql).run(...(this.args as never[])); return { success: true, meta: { changes: Number(r.changes) } }; }
  async all() { return { results: this.db.prepare(this.sql).all(...(this.args as never[])) }; }
}
function d1() {
  const db = new DatabaseSync(":memory:");
  for (const m of ["0001_init.sql", "0002_wake_failures.sql", "0003_member_invite.sql", "0004_cleanup_log.sql"]) {
    db.exec(readFileSync(new URL(`../../relay/migrations/${m}`, import.meta.url), "utf8"));
  }
  return {
    prepare: (sql: string) => new Stmt(db, sql),
    batch: async (stmts: Stmt[]) => { db.exec("BEGIN"); const out = []; try { for (const s of stmts) out.push(await s.run()); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; } return out; },
  };
}

const BASE = "https://relay.test";
let env: { DB: ReturnType<typeof d1> };
let clock = 1_800_000_000_000;
beforeEach(() => {
  env = { DB: d1() };
  clock = 1_800_000_000_000;
  globalThis.fetch = (async (url: string, init?: RequestInit) =>
    handle(new Request(url, init), env, { now: () => clock, fetch: async () => new Response("{}") })) as typeof fetch;
});

// --- 폰 흉내 ---
const b64 = (b: Buffer) => b.toString("base64url");
const hkdf = (ikm: Buffer, info: string) => Buffer.from(hkdfSync("sha256", ikm, Buffer.alloc(32), Buffer.from(info), 32));
function seal(key: Buffer, plain: string, aad: string) {
  const nonce = randomBytes(12);
  const c = createCipheriv("aes-256-gcm", key, nonce);
  c.setAAD(Buffer.from(aad));
  const ct = Buffer.concat([c.update(Buffer.from(plain)), c.final(), c.getAuthTag()]);
  return b64(Buffer.concat([Buffer.from([1]), createHash("sha256").update(key).digest().subarray(0, 8), nonce, ct]));
}
function open(key: Buffer, envl: string, aad: string) {
  const b = Buffer.from(envl, "base64url");
  if (!b.subarray(1, 9).equals(createHash("sha256").update(key).digest().subarray(0, 8))) return null;
  const body = b.subarray(21);
  const d = createDecipheriv("aes-256-gcm", key, b.subarray(9, 21));
  d.setAAD(Buffer.from(aad));
  d.setAuthTag(body.subarray(body.length - 16));
  return JSON.parse(Buffer.concat([d.update(body.subarray(0, body.length - 16)), d.final()]).toString());
}
const ek = (key: Buffer, type: string, id: string) => b64(createHmac("sha256", hkdf(key, "doran ek v1")).update(`${type}:${id}`).digest());
const hlc = (ms: number, n = 0, dev = "phone") => `${String(ms).padStart(13, "0")}-${String(n).padStart(5, "0")}-${dev}`;

async function call(method: string, path: string, token?: string, body?: unknown) {
  const res = await fetch(BASE + path, {
    method, headers: { ...(token ? { authorization: `Bearer ${token}` } : {}), "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  return res.json() as Promise<Record<string, unknown>>;
}

class Phone {
  token = "";
  space = "";
  hk = randomBytes(32);
  n = 0;
  async start() {
    this.token = (await call("POST", "/v1/devices", undefined, { fcmToken: null })).token as string;
    this.space = (await call("POST", "/v1/spaces", this.token)).spaceId as string;
  }
  async push(key: Buffer, type: string, id: string, v: Record<string, unknown> | null, h = hlc(clock, this.n++)) {
    const e = ek(key, type, id);
    const plain = JSON.stringify({ t: type, id, h, d: v === null, v, by: "phone-install" });
    const r = await call("POST", `/v1/spaces/${this.space}/ops`, this.token, { ops: [{ ek: e, h, env: seal(key, plain, `doran1|${this.space}|${e}`) }] });
    expect(r.accepted).toBe(1);
  }
  async invite(): Promise<string> {
    const secret = randomBytes(32);
    const bundle = seal(hkdf(secret, "doran invite v1"), JSON.stringify({ v: 1, role: "member", space: this.space, hk: b64(this.hk), name: "시험집", inviter: "남편" }), "doran1|invite");
    await call("POST", `/v1/spaces/${this.space}/invites`, this.token, { inviteId: b64(createHash("sha256").update(secret).digest()), role: "member", bundle, ttlSec: 600 });
    return `https://jeiel85.github.io/doran/join/#m.${b64(secret)}`;
  }
  /** 장부 전체를 받아 (type:id → {h, v}) 최신값으로. */
  async pull(keys: Buffer[]) {
    const r = await call("GET", `/v1/spaces/${this.space}/ops?after=0`, this.token);
    const out = new Map<string, { h: string; d: boolean; v: Record<string, unknown> | null }>();
    for (const op of r.ops as { ek: string; env: string }[]) {
      for (const k of keys) {
        let o;
        try { o = open(k, op.env, `doran1|${this.space}|${op.ek}`); } catch { o = null; }
        if (!o) continue;
        const key = `${o.t}:${o.id}`;
        if (!out.has(key) || out.get(key)!.h < o.h) out.set(key, { h: o.h, d: o.d, v: o.v });
      }
    }
    return out;
  }
}

/** 같은 PC의 탭들(BroadcastChannel 대역): 보낸 탭을 뺀 나머지에 다음 차례에 전합니다. */
function tabBus() {
  const all: ((ops: StoredOp[]) => void)[] = [];
  return (): TabLink => {
    let me: ((ops: StoredOp[]) => void) | null = null;
    let closed = false;
    return {
      post: (ops) => {
        if (closed) throw new DOMException("BroadcastChannel is closed", "InvalidStateError"); for (const fn of all) if (fn !== me) queueMicrotask(() => fn(ops)); },
      listen: (fn) => { me = fn; all.push(fn); },
      // 닫힌 BroadcastChannel처럼 닫은 뒤 보내면 InvalidStateError.
      close: () => { closed = true; if (me) all.splice(all.indexOf(me), 1); },
    };
  };
}

async function webJoin(phone: Phone) {
  const secrets = await claimInvite(BASE, await phone.invite());
  const store = new MemoryStore();
  const engine = new Engine(new Relay(BASE, () => secrets.token), store, await SealKey.of(unb64(secrets.hk)),
    { spaceId: secrets.spaceId, installId: secrets.installId, deviceId: secrets.deviceId, memberId: null });
  await engine.sync();
  return { engine, secrets, store };
}

describe("PC 웹 동기화", () => {
  test("보내는 가족의 계좌는 없을 때만 만들고, 끊은 링크의 지난 내역도 엶(#118·#119)", async () => {
    const phone = new Phone();
    await phone.start();
    const lk = randomBytes(32);
    await phone.push(phone.hk, T.HOUSEHOLD, "home", { name: "시험집", monthStartDay: 1 });
    await phone.push(phone.hk, T.MEMBER, "m.p", { name: "부모님", role: "sender" });
    // 보내는 폰이 먼저 기본값 계좌를 보내고, 가족이 이름을 고치고, 그 뒤 결제마다 또 기본값을 보냄
    await phone.push(lk, T.ACCOUNT, "acc.m.p.a", { name: "현대카드", type: "card", ownerId: "m.p" });
    await phone.push(phone.hk, T.ACCOUNT, "acc.m.p.a", { name: "엄마 카드", type: "card", ownerId: "m.p", billingDay: 14 });
    await phone.push(lk, T.ACCOUNT, "acc.m.p.a", { name: "현대카드", type: "card", ownerId: "m.p" });
    // 합치기로 지운 계좌는 되살아나지 않음
    await phone.push(phone.hk, T.ACCOUNT, "acc.m.p.b", null);
    await phone.push(lk, T.ACCOUNT, "acc.m.p.b", { name: "신한카드", type: "card", ownerId: "m.p" });
    // 보내는 폰만 아는 계좌는 그대로 생김
    await phone.push(lk, T.ACCOUNT, "acc.m.p.c", { name: "KB국민카드", type: "card", ownerId: "m.p" });
    await phone.push(lk, T.TXN, "s1", { kind: "e", amount: 5000, at: clock, memberId: "m.p", source: "family", accountId: "acc.m.p.a" });
    // 그 뒤 끊음: 지난 내역은 남아야 함(D-22)
    await phone.push(phone.hk, T.LINK, "l1", { memberId: "m.p", key: b64(lk), createdAt: clock, revoked: true });
    // 중계에서 빼지 못해 끊은 뒤에도 올린 봉투는 받지 않음(#127 리뷰)
    await phone.push(lk, T.TXN, "s2", { kind: "e", amount: 7000, at: clock, memberId: "m.p", source: "family" });
    await phone.push(lk, T.ACCOUNT, "acc.m.p.d", { name: "롯데카드", type: "card", ownerId: "m.p" });

    const { engine } = await webJoin(phone);
    const s = engine.state;
    expect([...s.txns.keys()]).toEqual(["s1"]);
    expect(s.accounts.get("acc.m.p.a")?.name).toBe("엄마 카드");
    expect(s.accounts.has("acc.m.p.b")).toBe(false);
    expect(s.accounts.get("acc.m.p.c")?.name).toBe("KB국민카드");
    expect(s.accounts.has("acc.m.p.d")).toBe(false);
  });

  test("합류·풀기·보내는 가족 범위·개인 내역은 못 풂", async () => {
    const phone = new Phone();
    await phone.start();
    const lk = randomBytes(32);
    const pk = randomBytes(32);
    await phone.push(phone.hk, T.HOUSEHOLD, "home", { name: "시험집", monthStartDay: 1 });
    await phone.push(phone.hk, T.MEMBER, "m.h", { name: "남편", role: "member", deviceIds: ["phoneDev"], futureField: 7 });
    await phone.push(phone.hk, T.MEMBER, "m.p", { name: "부모님", role: "sender" });
    await phone.push(phone.hk, T.TXN, "t1", { kind: "e", amount: 12300, at: clock, categoryId: "c.food", memberId: "m.h", source: "push", cumulative: 523000, unknownField: "keep" });
    await phone.push(phone.hk, T.LINK, "l1", { memberId: "m.p", key: b64(lk), createdAt: clock, revoked: false });
    await phone.push(lk, T.TXN, "s1", { kind: "e", amount: 5000, at: clock, memberId: "m.p", source: "family" });
    await phone.push(lk, T.TXN, "s2", { kind: "e", amount: 9999, at: clock, memberId: "m.h", source: "family" }); // 범위 밖: 버림
    await phone.push(pk, T.TXN, "p1", { kind: "e", amount: 777, at: clock, memberId: "m.h", private: true });

    const { engine, secrets } = await webJoin(phone);
    const s = engine.state;
    expect(s.household.name).toBe("시험집");
    expect([...s.txns.keys()].sort()).toEqual(["s1", "t1"]);
    expect(engine.status.phase).toBe("idle");

    // 다시 열어도(저장된 봉투만으로) 같은 장부
    const again = new Engine(engine.relay, engine.store, engine.hk, engine.session);
    await again.load();
    expect([...again.state.txns.keys()].sort()).toEqual(["s1", "t1"]);

    // 누구의 PC: 고른 구성원에 기기를 더하고 모르는 필드는 남김
    engine.session.memberId = "m.h";
    await attachTo(engine, "m.h");
    await engine.sync();
    let ledger = await phone.pull([phone.hk]);
    const m = ledger.get("member:m.h")!.v!;
    expect(m.deviceIds).toEqual(["phoneDev", secrets.deviceId]);
    expect(m.webDeviceIds).toEqual([secrets.deviceId]);
    expect(m.futureField).toBe(7);

    // 카테고리 고치기: 고친 칸만 바뀌고 나머지는 그대로
    await engine.save(T.TXN, "t1", { categoryId: "c.cafe", memo: "PC에서" });
    await engine.sync();
    ledger = await phone.pull([phone.hk]);
    const t1 = ledger.get("txn:t1")!.v!;
    expect(t1).toMatchObject({ categoryId: "c.cafe", memo: "PC에서", amount: 12300, cumulative: 523000, unknownField: "keep", source: "push" });

    // 보내는 가족 내역을 고치면 가구 키로 올라가고 폰이 그것을 최신으로 봄
    await engine.save(T.TXN, "s1", { categoryId: "c.food" });
    await engine.sync();
    ledger = await phone.pull([phone.hk, lk]);
    expect(ledger.get("txn:s1")!.v!.categoryId).toBe("c.food");
  });

  test("지우기는 취소까지, HLC는 앞선 폰 시각을 따라감", async () => {
    const phone = new Phone();
    await phone.start();
    await phone.push(phone.hk, T.MEMBER, "m.w", { name: "아내", role: "member" });
    await phone.push(phone.hk, T.TXN, "t2", { kind: "e", amount: 10000, at: clock, source: "manual" });
    await phone.push(phone.hk, T.TXN, "t2c", { kind: "e", amount: 3000, at: clock, cancelOf: "t2", source: "manual" });
    // 폰 시계가 PC보다 한 시간 앞섬
    await phone.push(phone.hk, T.TXN, "t3", { kind: "e", amount: 1, at: clock, source: "manual", memo: "폰" }, hlc(Date.now() + 3_600_000));
    const { engine } = await webJoin(phone);
    await engine.save(T.TXN, "t3", { memo: "PC" });
    await engine.deleteTxns(["t2"]);
    await engine.sync();
    const ledger = await phone.pull([phone.hk]);
    expect(ledger.get("txn:t3")!.v!.memo).toBe("PC");
    expect(ledger.get("txn:t2")!.d).toBe(true);
    expect(ledger.get("txn:t2c")!.d).toBe(true);
    expect(engine.state.txns.has("t2")).toBe(false);
  });

  test("폰이 이 PC를 내보내면 '연결 끊김', 연결 끊기는 기기를 지움", async () => {
    const phone = new Phone();
    await phone.start();
    await phone.push(phone.hk, T.MEMBER, "m.w", { name: "아내", role: "member" });
    const a = await webJoin(phone);
    await call("DELETE", `/v1/spaces/${phone.space}/members/${a.secrets.deviceId}`, phone.token);
    await a.engine.sync();
    expect(a.engine.status.phase).toBe("removed");

    const b = await webJoin(phone);
    b.engine.session.memberId = "m.w";
    await attachTo(b.engine, "m.w");
    await detach(b.engine);
    const ledger = await phone.pull([phone.hk]);
    expect(ledger.get("member:m.w")!.v!.webDeviceIds).toEqual([]);
    const sp = await call("GET", `/v1/spaces/${phone.space}`, phone.token);
    expect((sp.members as { deviceId: string }[]).map((x) => x.deviceId)).not.toContain(b.secrets.deviceId);
  });

  test("HLC 기기 자리는 탭마다 다르고 중계 규칙(32자) 안", () => {
    const id = "A".repeat(22);
    const a = hlcDevice(id);
    expect(a).toMatch(/^[A-Za-z0-9_-]{1,32}$/);
    expect(a.startsWith(id)).toBe(true);
    expect(hlcDevice(id)).not.toBe(a);
    expect(hlcDevice("B".repeat(40), "tab1")).toHaveLength(32);
  });

  describe("같은 PC의 탭 두 개(#112)", () => {
    afterEach(() => { vi.restoreAllMocks(); });

    test("같은 밀리초에 같은 내역을 고쳐도 한 값으로 모이고, 한 탭이 받은 것을 다른 탭도 봄", async () => {
      // 두 탭의 시계를 같은 밀리초에 묶어, 탭마다 따로인 HLC가 같은 문자열을 내던 경우를 만듭니다.
      vi.spyOn(Date, "now").mockReturnValue(1_900_000_000_000);
      const phone = new Phone();
      await phone.start();
      await phone.push(phone.hk, T.TXN, "t1", { kind: "e", amount: 5000, at: clock, source: "manual", memo: "폰" });
      const bus = tabBus();
      const secrets = await claimInvite(BASE, await phone.invite());
      const store = new MemoryStore();
      const hk = await SealKey.of(unb64(secrets.hk));
      const session = { spaceId: secrets.spaceId, installId: secrets.installId, deviceId: secrets.deviceId, memberId: null };
      const relay = new Relay(BASE, () => secrets.token);
      const a = new Engine(relay, store, hk, { ...session }, bus());
      const b = new Engine(relay, store, hk, { ...session }, bus());
      await a.sync();
      await vi.waitFor(() => expect(b.state.txns.get("t1")?.memo).toBe("폰")); // A가 받은 것을 B도 풂

      await Promise.all([a.save(T.TXN, "t1", { memo: "탭A" }), b.save(T.TXN, "t1", { memo: "탭B" })]);
      await a.sync();
      await b.sync();
      await a.sync();
      const ledger = await phone.pull([phone.hk]);
      const winner = ledger.get("txn:t1")!.v!.memo;
      expect(["탭A", "탭B"]).toContain(winner);
      await vi.waitFor(() => {
        expect(a.state.txns.get("t1")?.memo).toBe(winner);
        expect(b.state.txns.get("t1")?.memo).toBe(winner);
      });
      await a.close();
      await b.close();
    });

    test("받는 중에 잠가도 받은 것은 다른 탭에 알린 뒤 닫힘(#116 리뷰)", async () => {
      const phone = new Phone();
      await phone.start();
      await phone.push(phone.hk, T.TXN, "t1", { kind: "e", amount: 5000, at: clock, source: "manual", memo: "폰" });
      const bus = tabBus();
      const secrets = await claimInvite(BASE, await phone.invite());
      const store = new MemoryStore();
      const hk = await SealKey.of(unb64(secrets.hk));
      const session = { spaceId: secrets.spaceId, installId: secrets.installId, deviceId: secrets.deviceId, memberId: null };
      const relay = new Relay(BASE, () => secrets.token);
      const a = new Engine(relay, store, hk, { ...session }, bus());
      const b = new Engine(relay, store, hk, { ...session }, bus());
      // 중계의 받기 응답을 붙잡아 두고, 그사이 탭 A를 잠급니다.
      const real = globalThis.fetch;
      let release!: () => void;
      const gate = new Promise<void>((ok) => { release = ok; });
      let pulling!: () => void;
      const started = new Promise<void>((ok) => { pulling = ok; });
      globalThis.fetch = (async (url: string, init?: RequestInit) => {
        if (String(url).includes("/ops?") && (init?.method ?? "GET") === "GET") { pulling(); await gate; }
        return real(url, init);
      }) as typeof fetch;
      const syncing = a.sync();
      await started;
      const closing = a.close();
      const extra = a.sync(); // 닫는 중에는 새 동기화를 시작하지 않음
      release();
      await syncing;
      await closing;
      await extra;
      globalThis.fetch = real;
      expect(a.status.phase).toBe("idle");
      await vi.waitFor(() => expect(b.state.txns.get("t1")?.memo).toBe("폰"));
      await b.close();
    });
  });

  test("이미 쓴 초대·보내기 전용 초대는 알아듣게 거절", async () => {
    const phone = new Phone();
    await phone.start();
    const link = await phone.invite();
    await claimInvite(BASE, link);
    await expect(claimInvite(BASE, link)).rejects.toThrow("이미 쓴 초대");
    await expect(claimInvite(BASE, link.replace("#m.", "#s."))).rejects.toThrow("보내기 전용");
  });
});

describe("동기화 오류 기록(#112)", () => {
  test("최근 것이 앞, 같은 오류는 한 줄, 최대 20건", async () => {
    const { noteSyncError, syncErrors, clearSyncErrors } = await import("../src/sync/engine");
    const m = new Map<string, string>();
    const st = { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v), removeItem: (k: string) => void m.delete(k) };
    noteSyncError("a", 1, st);
    noteSyncError("a", 2, st);
    noteSyncError("b", 3, st);
    expect(syncErrors(st)).toEqual([{ at: 3, message: "b" }, { at: 2, message: "a" }]);
    for (let i = 0; i < 30; i++) noteSyncError(`e${i}`, 10 + i, st);
    expect(syncErrors(st)).toHaveLength(20);
    clearSyncErrors(st);
    expect(syncErrors(st)).toEqual([]);
  });
});
