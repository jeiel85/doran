/**
 * 초대 링크로 가구에 합류(폰의 Pairing.parse·join). PC는 '함께 쓸 사람' 초대(member)로만 들어오고,
 * 새 사람을 만들지 않고 고른 구성원에 이 기기를 더합니다(DECISIONS.md D-43).
 */
import { fromUtf8, inviteId, newId, openInvite, unb64 } from "../crypto/crypto";
import type { Secrets } from "../crypto/vault";
import { T } from "../ledger/model";
import { Relay, RelayError } from "../relay/relay";
import type { Engine } from "./engine";

const LINK = "https://jeiel85.github.io/doran/join/#";
const APP_LINK = "doran://join/";
const LEGACY = "doran:1:";

export interface Parsed { secret: Uint8Array; role: "member" | "sender" | null; inviter: string | null }

function secretOf(raw: string): Uint8Array | null {
  try { const b = unb64(raw); return b.length === 32 ? b : null; } catch { return null; }
}

export function parseInvite(text: string): Parsed | null {
  const t = text.trim();
  const li = t.indexOf(LEGACY);
  if (li >= 0) {
    const raw = /^[A-Za-z0-9_-]*/.exec(t.slice(li + LEGACY.length))![0];
    const s = secretOf(raw);
    return s ? { secret: s, role: null, inviter: null } : null;
  }
  let frag: string;
  if (t.startsWith(LINK)) frag = t.slice(LINK.length);
  else if (t.startsWith(APP_LINK)) frag = t.slice(APP_LINK.length).replace(/^#/, "");
  // 연결 페이지의 설치 안내 주소, 앱의 'PC에서 보기'가 보낸 도너디 PC 주소(/doran/app/#m.…)도 받습니다.
  else if ((t.includes("/doran/join") || t.includes("/doran/app")) && t.includes("#")) frag = t.slice(t.indexOf("#") + 1);
  else return null;
  frag = /^[A-Za-z0-9_.-]*/.exec(frag)![0];
  const parts = frag.split(".");
  if (parts.length < 2 || (parts[0] !== "m" && parts[0] !== "s")) return null;
  const secret = secretOf(parts[1]);
  if (!secret) return null;
  let inviter: string | null = null;
  if (parts[2]) { try { inviter = fromUtf8(unb64(parts[2])).slice(0, 12); } catch { inviter = null; } }
  return { secret, role: parts[0] === "s" ? "sender" : "member", inviter };
}

/**
 * 앱의 'PC에서 보기'로 받은 주소(…/doran/app/#m.<비밀값>…)로 열렸으면 그 주소를 돌려주고 주소창에서는 지웁니다
 * (비밀값이 방문 기록·화면에 남지 않게). 연결 화면이 이것으로 초대 링크 칸을 채웁니다.
 */
export function takeInviteFromUrl(loc: Pick<Location, "hash" | "href" | "pathname"> = location, replace = (u: string) => history.replaceState(null, "", u)): string | null {
  if (!/^#[ms]\.[A-Za-z0-9_-]{43}/.test(loc.hash)) return null;
  const href = loc.href;
  replace(loc.pathname);
  return href;
}

export class JoinError extends Error {}

/** 기기를 등록하고 초대를 받아 가구 키를 엽니다. 초대는 한 번 쓰면 사라집니다. */
export async function claimInvite(relayBase: string, text: string): Promise<Secrets> {
  const p = parseInvite(text);
  if (!p) throw new JoinError("초대 링크를 읽지 못했어요. 폰의 가족 화면에서 '링크 복사'로 받은 링크 전체를 붙여 넣어 주세요.");
  if (p.role === "sender") throw new JoinError("보내기 전용 초대예요. 폰의 가족 화면에서 '함께 쓸 사람 초대'로 링크를 만들어 주세요.");
  let token: string | null = null;
  const relay = new Relay(relayBase, () => token);
  try {
    const reg = await relay.register();
    token = reg.token;
    const claimed = await relay.claim(await inviteId(p.secret));
    if (claimed.role !== "member") throw new JoinError("보내기 전용 초대예요. '함께 쓸 사람 초대'로 링크를 만들어 주세요.");
    const plain = await openInvite(p.secret, claimed.bundle);
    if (!plain) throw new JoinError("초대 정보를 열지 못했어요. 링크가 잘렸는지 확인해 주세요.");
    const b = JSON.parse(fromUtf8(plain)) as { space: string; hk: string; name?: string };
    if (b.space !== claimed.spaceId || !b.hk) throw new JoinError("초대 정보가 맞지 않아요.");
    return {
      relay: relayBase, deviceId: reg.deviceId, token: reg.token, spaceId: claimed.spaceId, hk: b.hk, memberId: null,
      installId: newId(), householdName: b.name || "우리집",
    };
  } catch (e) {
    if (e instanceof JoinError) throw e;
    if (e instanceof RelayError) {
      if (e.code === "invite_not_found") throw new JoinError("이미 쓴 초대이거나 없는 초대예요. 폰에서 새 링크를 만들어 주세요.");
      if (e.code === "invite_expired") throw new JoinError("초대가 만료됐어요(10분). 폰에서 새 링크를 만들어 주세요.");
      if (e.code === "already_member") throw new JoinError("이 PC는 이미 연결돼 있어요.");
      if (e.status === 0) throw new JoinError("동기화 서버에 닿지 못했어요. 인터넷 연결을 확인해 주세요.");
      if (e.status === 429) throw new JoinError("시도가 너무 많아요. 잠시 뒤에 다시 해 주세요.");
    }
    throw new JoinError(`연결하지 못했어요 (${e instanceof Error ? e.message : String(e)})`);
  }
}

/** "누구의 PC인가요?"에서 고른 구성원에 이 기기를 더합니다(폰 가족 화면이 이름과 'PC'로 보여 줌). */
export async function attachTo(engine: Engine, memberId: string) {
  const m = engine.state.member(memberId);
  if (!m) throw new JoinError("고른 사람을 찾지 못했어요.");
  const dev = engine.session.deviceId;
  await engine.save(T.MEMBER, memberId, {
    deviceIds: [...new Set([...m.deviceIds, dev])],
    webDeviceIds: [...new Set([...m.webDeviceIds, dev])],
  });
}

/** 연결 끊기: 구성원에서 이 기기를 빼고, 중계에서 기기를 지웁니다. */
export async function detach(engine: Engine) {
  const dev = engine.session.deviceId;
  const m = engine.state.member(engine.session.memberId);
  if (m) {
    await engine.save(T.MEMBER, m.id, {
      deviceIds: m.deviceIds.filter((d) => d !== dev),
      webDeviceIds: m.webDeviceIds.filter((d) => d !== dev),
    });
    await engine.sync();
  }
  try { await engine.relay.unregister(); } catch { /* 이미 빠진 기기 — PC 쪽 정리는 그대로 진행 */ }
}
