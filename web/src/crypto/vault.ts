/**
 * 이 PC의 비밀값(가구 키·기기 토큰)을 웹 잠금 비밀번호로 감싸 둡니다(DECISIONS.md D-43).
 * 비밀번호를 잊으면 풀 방법이 없고, 폰에서 새 초대 링크로 다시 연결하면 됩니다.
 */
import { b64, fromUtf8, randomBytes, unb64, utf8 } from "./crypto";

export interface Secrets {
  relay: string;
  deviceId: string;
  token: string;
  spaceId: string;
  /** 가구 키(base64url). */
  hk: string;
  memberId: string | null;
  /** HLC와 op의 by에 쓰는 이 설치본 id. */
  installId: string;
  householdName: string;
}

export interface Vault { v: 1; salt: string; iter: number; nonce: string; ct: string }

const ITER = 600_000;
const AAD = utf8("doran-web|vault");

async function passwordKey(password: string, salt: Uint8Array, iter: number): Promise<CryptoKey> {
  const base = await crypto.subtle.importKey("raw", utf8(password.normalize("NFC")), "PBKDF2", false, ["deriveKey"]);
  return crypto.subtle.deriveKey({ name: "PBKDF2", hash: "SHA-256", salt, iterations: iter }, base,
    { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
}

export async function lockSecrets(s: Secrets, password: string, iter = ITER): Promise<Vault> {
  const salt = randomBytes(16);
  const nonce = randomBytes(12);
  const key = await passwordKey(password, salt, iter);
  const ct = await crypto.subtle.encrypt({ name: "AES-GCM", iv: nonce, additionalData: AAD }, key, utf8(JSON.stringify(s)));
  return { v: 1, salt: b64(salt), iter, nonce: b64(nonce), ct: b64(new Uint8Array(ct)) };
}

/** 비밀번호가 틀리면 null. */
export async function unlockSecrets(v: Vault, password: string): Promise<Secrets | null> {
  try {
    const key = await passwordKey(password, unb64(v.salt), v.iter);
    const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: unb64(v.nonce), additionalData: AAD }, key, unb64(v.ct));
    return JSON.parse(fromUtf8(new Uint8Array(pt))) as Secrets;
  } catch {
    return null;
  }
}

export const MIN_PASSWORD = 6;

/**
 * 잠금 비밀번호를 연달아 틀렸을 때 다음 시도까지 기다릴 시간(#112): 처음 [FREE_TRIES]번은 바로, 그 뒤로는 30초부터 두 배씩 최대 1시간.
 * PC를 손에 넣은 사람이 화면에서 비밀번호를 빠르게 맞혀 보지 못하게 합니다(저장된 금고를 빼내 따로 푸는 것은 PBKDF2 횟수가 막음).
 */
export const FREE_TRIES = 5;
export function lockoutMs(fails: number): number {
  if (fails < FREE_TRIES) return 0;
  return Math.min(30_000 * 2 ** (fails - FREE_TRIES), 3_600_000);
}

const FAILS_KEY = "doran.unlockFails";

/** 이 PC에 남긴 틀린 횟수와 마지막으로 틀린 시각. */
export function unlockFails(storage: Pick<Storage, "getItem"> = localStorage): { n: number; at: number } {
  try {
    const o = JSON.parse(storage.getItem(FAILS_KEY) ?? "null");
    if (o && typeof o.n === "number" && typeof o.at === "number") return { n: o.n, at: o.at };
  } catch { /* 없거나 깨짐: 0번 */ }
  return { n: 0, at: 0 };
}

/**
 * 시도 결과를 남깁니다. 저장소가 가득 차는 등으로 남기지 못하면 false — 잠금 풀기는 막지 않고(기다리기만 빠짐) 그대로 이어 갑니다(#127 리뷰).
 */
export function noteUnlock(ok: boolean, now = Date.now(), storage: Pick<Storage, "getItem" | "setItem" | "removeItem"> = localStorage): boolean {
  try {
    if (ok) storage.removeItem(FAILS_KEY);
    else storage.setItem(FAILS_KEY, JSON.stringify({ n: unlockFails(storage).n + 1, at: now }));
    return true;
  } catch {
    return false;
  }
}

/** 지금부터 다음 시도까지 남은 시간(0이면 바로). */
export function waitLeft(now = Date.now(), storage: Pick<Storage, "getItem"> = localStorage): number {
  const f = unlockFails(storage);
  return Math.max(0, f.at + lockoutMs(f.n) - now);
}
