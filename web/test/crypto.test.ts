// 웹 암호가 폰(Crypto.kt)과 같은 봉투를 만드는지: Node crypto로 따로 짠 구현과 맞춰 봅니다.
import { createCipheriv, createDecipheriv, createHash, createHmac, hkdfSync, randomBytes as nodeRandom } from "node:crypto";
import { describe, expect, test } from "vitest";
import { SealKey, b64, inviteId, openInvite, opAad, unb64, utf8 } from "../src/crypto/crypto";
import { lockSecrets, unlockSecrets } from "../src/crypto/vault";
import { parseInvite } from "../src/sync/join";

const nb64 = (b: Buffer | Uint8Array) => Buffer.from(b).toString("base64url");
const nodeHkdf = (ikm: Buffer, info: string) => Buffer.from(hkdfSync("sha256", ikm, Buffer.alloc(32), Buffer.from(info), 32));
function nodeSeal(key: Buffer, plain: Buffer, aad: Buffer) {
  const nonce = nodeRandom(12);
  const c = createCipheriv("aes-256-gcm", key, nonce);
  c.setAAD(aad);
  const ct = Buffer.concat([c.update(plain), c.final(), c.getAuthTag()]);
  return nb64(Buffer.concat([Buffer.from([1]), createHash("sha256").update(key).digest().subarray(0, 8), nonce, ct]));
}
function nodeOpen(key: Buffer, env: string, aad: Buffer) {
  const b = Buffer.from(env, "base64url");
  const nonce = b.subarray(9, 21);
  const body = b.subarray(21);
  const d = createDecipheriv("aes-256-gcm", key, nonce);
  d.setAAD(aad);
  d.setAuthTag(body.subarray(body.length - 16));
  return Buffer.concat([d.update(body.subarray(0, body.length - 16)), d.final()]);
}

describe("봉투와 파생값이 폰과 같다", () => {
  const raw = nodeRandom(32);

  test("엔티티 키 = HMAC(HKDF(key, 'doran ek v1'), 'type:id')", async () => {
    const k = await SealKey.of(new Uint8Array(raw));
    const want = nb64(createHmac("sha256", nodeHkdf(raw, "doran ek v1")).update("txn:abc").digest());
    expect(await k.entityKey("txn", "abc")).toBe(want);
    expect(k.kid).toBe(nb64(createHash("sha256").update(raw).digest().subarray(0, 8)));
  });

  test("Node가 봉한 것을 웹이 열고, 웹이 봉한 것을 Node가 연다", async () => {
    const k = await SealKey.of(new Uint8Array(raw));
    const aad = Buffer.from(opAad("space", "ek"));
    const env = nodeSeal(raw, Buffer.from('{"t":"txn"}'), aad);
    expect(new TextDecoder().decode((await k.open(env, new Uint8Array(aad)))!)).toBe('{"t":"txn"}');
    expect(await k.open(env, utf8("doran1|other|ek"))).toBeNull();
    const mine = await k.seal(utf8("안녕"), new Uint8Array(aad));
    expect(nodeOpen(raw, mine, aad).toString()).toBe("안녕");
  });

  test("초대: id = SHA-256(비밀값), 묶음 키 = HKDF(비밀값, 'doran invite v1')", async () => {
    const secret = nodeRandom(32);
    expect(await inviteId(new Uint8Array(secret))).toBe(nb64(createHash("sha256").update(secret).digest()));
    const bundle = nodeSeal(nodeHkdf(secret, "doran invite v1"), Buffer.from('{"hk":"x"}'), Buffer.from("doran1|invite"));
    expect(new TextDecoder().decode((await openInvite(new Uint8Array(secret), bundle))!)).toBe('{"hk":"x"}');
  });

  test("base64url은 채움 없이", () => {
    const b = new Uint8Array([251, 255, 0, 1]);
    expect(b64(b)).toBe(nb64(b));
    expect([...unb64(nb64(b))]).toEqual([...b]);
  });
});

describe("초대 링크 읽기(Pairing.parse)", () => {
  const secret = nb64(Buffer.alloc(32, 7));
  test("함께 쓸 사람 링크", () => {
    const p = parseInvite(`https://jeiel85.github.io/doran/join/#m.${secret}.${nb64(Buffer.from("아내"))}`);
    expect(p?.role).toBe("member");
    expect(p?.inviter).toBe("아내");
    expect(p?.secret.length).toBe(32);
  });
  test("보내기 전용·앱 링크·설치 안내 주소·옛 코드", () => {
    expect(parseInvite(`https://jeiel85.github.io/doran/join/#s.${secret}`)?.role).toBe("sender");
    expect(parseInvite(`doran://join/#m.${secret}`)?.role).toBe("member");
    expect(parseInvite(`  https://jeiel85.github.io/doran/join/?install=1#m.${secret} `)?.role).toBe("member");
    expect(parseInvite(`초대 코드 doran:1:${secret}`)?.role).toBeNull();
    expect(parseInvite("https://example.com/#m.abc")).toBeNull();
    expect(parseInvite(`https://jeiel85.github.io/doran/join/#m.${nb64(Buffer.alloc(16))}`)).toBeNull();
  });
});

describe("웹 잠금", () => {
  test("맞는 비밀번호로만 열린다", async () => {
    const s = { relay: "r", deviceId: "d", token: "t", spaceId: "s", hk: "k", memberId: null, installId: "i", householdName: "우리집" };
    const v = await lockSecrets(s, "비밀번호123", 1000);
    expect(await unlockSecrets(v, "비밀번호123")).toEqual(s);
    expect(await unlockSecrets(v, "틀림")).toBeNull();
  });
});

describe("영수증 사진(D-12)", () => {
  test("폰이 가구 키로 봉한 사진을 웹이 연다", async () => {
    const raw = nodeRandom(32);
    const { blobAad } = await import("../src/crypto/crypto");
    const env = nodeSeal(raw, Buffer.from([0xff, 0xd8, 0xff]), Buffer.from("doran1|blob|receipt1"));
    const k = await SealKey.of(new Uint8Array(raw));
    expect([...(await k.open(env, blobAad("receipt1")))!]).toEqual([0xff, 0xd8, 0xff]);
    expect(await k.open(env, blobAad("other"))).toBeNull();
  });
});

describe("앱의 'PC에서 보기' 링크", () => {
  const secret = nb64(Buffer.alloc(32, 9));
  test("도너디 PC 주소도 초대로 읽는다", () => {
    expect(parseInvite(`https://jeiel85.github.io/doran/app/#m.${secret}.${nb64(Buffer.from("남편"))}`)?.inviter).toBe("남편");
  });
  test("주소창의 초대는 꺼내고 지운다, 탭 이름은 그대로", async () => {
    const { takeInviteFromUrl } = await import("../src/sync/join");
    let replaced: string | null = null;
    const href = `https://jeiel85.github.io/doran/app/#m.${secret}`;
    expect(takeInviteFromUrl({ hash: `#m.${secret}`, href, pathname: "/doran/app/" }, (u) => { replaced = u; })).toBe(href);
    expect(replaced).toBe("/doran/app/");
    replaced = null;
    expect(takeInviteFromUrl({ hash: "#stats", href: "x", pathname: "/doran/app/" }, (u) => { replaced = u; })).toBeNull();
    expect(replaced).toBeNull();
  });
});

describe("잠금 비밀번호 시도 제한(#112)", () => {
  test("다섯 번까지는 바로, 그 뒤로 30초부터 두 배씩 최대 1시간", async () => {
    const { lockoutMs, noteUnlock, waitLeft } = await import("../src/crypto/vault");
    expect(lockoutMs(4)).toBe(0);
    expect(lockoutMs(5)).toBe(30_000);
    expect(lockoutMs(6)).toBe(60_000);
    expect(lockoutMs(30)).toBe(3_600_000);
    const m = new Map<string, string>();
    const st = { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v), removeItem: (k: string) => void m.delete(k) };
    for (let i = 0; i < 5; i++) noteUnlock(false, 1_000, st);
    expect(waitLeft(1_000, st)).toBe(30_000);
    expect(waitLeft(31_000, st)).toBe(0);
    noteUnlock(true, 31_000, st);
    expect(waitLeft(31_000, st)).toBe(0);
    // 저장소가 가득 차도 던지지 않음(#127 리뷰)
    const full = { getItem: () => null, setItem: () => { throw new Error("QuotaExceededError"); }, removeItem: () => undefined };
    expect(noteUnlock(false, 1_000, full)).toBe(false);
    expect(noteUnlock(true, 1_000, full)).toBe(true);
  });
});
