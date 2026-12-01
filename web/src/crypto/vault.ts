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
