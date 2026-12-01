/**
 * 폰의 Crypto.kt와 같은 봉투·파생값(DECISIONS.md D-3, design/PROTOCOL.md). 모두 WebCrypto로 합니다.
 *
 * 봉투 = base64url(0x01 ‖ kid(8) ‖ nonce(12) ‖ AES-256-GCM(key, plain, aad)), kid = SHA-256(key) 앞 8바이트.
 */

const VERSION = 1;
const KID = 8;
const NONCE = 12;
const enc = new TextEncoder();
const subtle = () => globalThis.crypto.subtle;

export const utf8 = (s: string) => enc.encode(s);
export const fromUtf8 = (b: Uint8Array) => new TextDecoder().decode(b);

export function b64(bytes: Uint8Array): string {
  let s = "";
  for (const x of bytes) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function unb64(text: string): Uint8Array {
  const s = text.replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(s + "=".repeat((4 - (s.length % 4)) % 4));
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

export function randomBytes(n: number): Uint8Array {
  return globalThis.crypto.getRandomValues(new Uint8Array(n));
}

/** 22자 무작위 id (16바이트). 폰의 newId()와 같습니다. */
export const newId = () => b64(randomBytes(16));

export async function sha256(data: Uint8Array): Promise<Uint8Array> {
  return new Uint8Array(await subtle().digest("SHA-256", data));
}

export async function hmac(key: Uint8Array, data: Uint8Array): Promise<Uint8Array> {
  const k = await subtle().importKey("raw", key, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return new Uint8Array(await subtle().sign("HMAC", k, data));
}

/** HKDF-SHA256. 폰은 빈 salt를 32바이트 0으로 씁니다(RFC 5869와 같음). */
export async function hkdf(ikm: Uint8Array, info: string, length = 32): Promise<Uint8Array> {
  const k = await subtle().importKey("raw", ikm, "HKDF", false, ["deriveBits"]);
  const bits = await subtle().deriveBits(
    { name: "HKDF", hash: "SHA-256", salt: new Uint8Array(32), info: utf8(info) }, k, length * 8);
  return new Uint8Array(bits);
}

export async function kidOfKey(raw: Uint8Array): Promise<string> {
  return b64((await sha256(raw)).slice(0, KID));
}

/** 봉투에 적힌 kid. 형식이 틀리면 null. */
export function kidOf(envelope: string): string | null {
  try {
    const b = unb64(envelope);
    if (b.length < 1 + KID + NONCE + 16 || b[0] !== VERSION) return null;
    return b64(b.slice(1, 1 + KID));
  } catch {
    return null;
  }
}

async function aesKey(raw: Uint8Array): Promise<CryptoKey> {
  return subtle().importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);
}

async function sealWith(key: CryptoKey, kid: Uint8Array, plain: Uint8Array, aad: Uint8Array): Promise<string> {
  const nonce = randomBytes(NONCE);
  const ct = new Uint8Array(await subtle().encrypt({ name: "AES-GCM", iv: nonce, additionalData: aad }, key, plain));
  const out = new Uint8Array(1 + KID + NONCE + ct.length);
  out[0] = VERSION;
  out.set(kid, 1);
  out.set(nonce, 1 + KID);
  out.set(ct, 1 + KID + NONCE);
  return b64(out);
}

async function openWith(key: CryptoKey, envelope: string, aad: Uint8Array): Promise<Uint8Array | null> {
  try {
    const b = unb64(envelope);
    if (b.length <= 1 + KID + NONCE + 16 || b[0] !== VERSION) return null;
    const nonce = b.slice(1 + KID, 1 + KID + NONCE);
    const pt = await subtle().decrypt({ name: "AES-GCM", iv: nonce, additionalData: aad }, key, b.slice(1 + KID + NONCE));
    return new Uint8Array(pt);
  } catch {
    return null;
  }
}

/** 원래 키 바이트는 만들 때만 쓰고, 이후에는 꺼낼 수 없는 CryptoKey만 둡니다. */
export class SealKey {
  private constructor(
    readonly kid: string,
    private readonly kidBytes: Uint8Array,
    private readonly aes: CryptoKey,
    private readonly ek: CryptoKey,
  ) {}

  static async of(raw: Uint8Array): Promise<SealKey> {
    const kidBytes = (await sha256(raw)).slice(0, KID);
    const ekRaw = await hkdf(raw, "doran ek v1");
    const ek = await subtle().importKey("raw", ekRaw, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    return new SealKey(b64(kidBytes), kidBytes, await aesKey(raw), ek);
  }

  /** 엔티티 키: 서버가 같은 엔티티의 옛 op를 지울 수 있게 하되 무엇인지는 모르게 합니다. */
  async entityKey(type: string, id: string): Promise<string> {
    return b64(new Uint8Array(await subtle().sign("HMAC", this.ek, utf8(`${type}:${id}`))));
  }

  seal(plain: Uint8Array, aad: Uint8Array) { return sealWith(this.aes, this.kidBytes, plain, aad); }
  open(envelope: string, aad: Uint8Array) { return openWith(this.aes, envelope, aad); }
}

export const opAad = (spaceId: string, ek: string) => utf8(`doran1|${spaceId}|${ek}`);
export const blobAad = (id: string) => utf8(`doran1|blob|${id}`);
export const INVITE_AAD = utf8("doran1|invite");

/** 초대: 링크의 비밀값 → (서버가 아는 id, 묶음을 여는 키). */
export async function inviteId(secret: Uint8Array) { return b64(await sha256(secret)); }
export async function openInvite(secret: Uint8Array, bundle: string): Promise<Uint8Array | null> {
  const key = await aesKey(await hkdf(secret, "doran invite v1"));
  return openWith(key, bundle, INVITE_AAD);
}

/** 시험에서 폰 쪽을 흉내 낼 때만 씁니다. */
export async function sealInviteForTest(secret: Uint8Array, plain: Uint8Array): Promise<string> {
  const raw = await hkdf(secret, "doran invite v1");
  return sealWith(await aesKey(raw), (await sha256(raw)).slice(0, KID), plain, INVITE_AAD);
}
