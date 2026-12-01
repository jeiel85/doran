/**
 * PC에 남기는 것: 중계에서 받은 봉투(암호문) 그대로와 커서, 아직 못 올린 내 변경, 잠긴 비밀값 묶음(vault).
 * 장부 내용은 평문으로 저장하지 않고, 열 때마다 가구 키로 풉니다(DECISIONS.md D-43).
 */
export interface StoredOp { ek: string; h: string; env: string }

export interface OpStore {
  ops(): Promise<StoredOp[]>;
  /** 같은 ek면 h가 더 큰 것만 남깁니다(서버와 같은 규칙). */
  putOps(ops: StoredOp[]): Promise<void>;
  cursor(): Promise<number>;
  setCursor(n: number): Promise<void>;
  outbox(): Promise<StoredOp[]>;
  addOutbox(op: StoredOp): Promise<void>;
  ackOutbox(eks: { ek: string; h: string }[]): Promise<void>;
  getMeta<V>(key: string): Promise<V | undefined>;
  setMeta(key: string, v: unknown): Promise<void>;
  clear(): Promise<void>;
}

/** 시험용. */
export class MemoryStore implements OpStore {
  private o = new Map<string, StoredOp>();
  private out = new Map<string, StoredOp>();
  private c = 0;
  private meta = new Map<string, unknown>();
  async ops() { return [...this.o.values()]; }
  async putOps(ops: StoredOp[]) { for (const op of ops) { const old = this.o.get(op.ek); if (!old || old.h < op.h) this.o.set(op.ek, op); } }
  async cursor() { return this.c; }
  async setCursor(n: number) { this.c = n; }
  async outbox() { return [...this.out.values()]; }
  async addOutbox(op: StoredOp) { this.out.set(op.ek, op); }
  async ackOutbox(eks: { ek: string; h: string }[]) { for (const { ek, h } of eks) if (this.out.get(ek)?.h === h) this.out.delete(ek); }
  async getMeta<V>(key: string) { return this.meta.get(key) as V | undefined; }
  async setMeta(key: string, v: unknown) { this.meta.set(key, v); }
  async clear() { this.o.clear(); this.out.clear(); this.c = 0; this.meta.clear(); }
}

const DB = "doran-web";
const STORES = ["ops", "outbox", "meta"] as const;

function req<T>(r: IDBRequest<T>): Promise<T> {
  return new Promise((ok, fail) => { r.onsuccess = () => ok(r.result); r.onerror = () => fail(r.error); });
}
function done(tx: IDBTransaction): Promise<void> {
  return new Promise((ok, fail) => { tx.oncomplete = () => ok(); tx.onerror = () => fail(tx.error); tx.onabort = () => fail(tx.error); });
}

export class IdbStore implements OpStore {
  private constructor(private readonly db: IDBDatabase) {}

  static open(): Promise<IdbStore> {
    return new Promise((ok, fail) => {
      const r = indexedDB.open(DB, 1);
      r.onupgradeneeded = () => {
        r.result.createObjectStore("ops", { keyPath: "ek" });
        r.result.createObjectStore("outbox", { keyPath: "ek" });
        r.result.createObjectStore("meta");
      };
      r.onsuccess = () => ok(new IdbStore(r.result));
      r.onerror = () => fail(r.error);
    });
  }

  async ops() { return req(this.db.transaction("ops").objectStore("ops").getAll()) as Promise<StoredOp[]>; }

  async putOps(ops: StoredOp[]) {
    if (ops.length === 0) return;
    const tx = this.db.transaction("ops", "readwrite");
    const st = tx.objectStore("ops");
    for (const op of ops) {
      const g = st.get(op.ek);
      g.onsuccess = () => { const old = g.result as StoredOp | undefined; if (!old || old.h < op.h) st.put(op); };
    }
    await done(tx);
  }

  async cursor() { return (await this.getMeta<number>("cursor")) ?? 0; }
  setCursor(n: number) { return this.setMeta("cursor", n); }
  async outbox() { return req(this.db.transaction("outbox").objectStore("outbox").getAll()) as Promise<StoredOp[]>; }

  async addOutbox(op: StoredOp) {
    const tx = this.db.transaction("outbox", "readwrite");
    tx.objectStore("outbox").put(op);
    await done(tx);
  }

  async ackOutbox(eks: { ek: string; h: string }[]) {
    const tx = this.db.transaction("outbox", "readwrite");
    const st = tx.objectStore("outbox");
    for (const { ek, h } of eks) {
      const g = st.get(ek);
      g.onsuccess = () => { if ((g.result as StoredOp | undefined)?.h === h) st.delete(ek); };
    }
    await done(tx);
  }

  async getMeta<V>(key: string) { return req(this.db.transaction("meta").objectStore("meta").get(key)) as Promise<V | undefined>; }

  async setMeta(key: string, v: unknown) {
    const tx = this.db.transaction("meta", "readwrite");
    tx.objectStore("meta").put(v, key);
    await done(tx);
  }

  async clear() {
    const tx = this.db.transaction([...STORES], "readwrite");
    for (const s of STORES) tx.objectStore(s).clear();
    await done(tx);
  }
}
