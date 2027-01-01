/**
 * 화면 흐름: 처음 → 연결(Join) → 누구의 PC(Pick) → 장부(Main). 다시 열면 잠금(Lock) → 장부.
 * 비밀값과 가구 키는 잠금을 푼 동안만 메모리에 두고, 15분 동안 손대지 않으면 잠급니다(DECISIONS.md D-43).
 */
import { useEffect, useRef, useState } from "preact/hooks";
import { SealKey, unb64 } from "../crypto/crypto";
import { MIN_PASSWORD, type Secrets, type Vault, lockSecrets, noteUnlock, unlockSecrets, waitLeft } from "../crypto/vault";
import { Relay } from "../relay/relay";
import { Engine, tabLink } from "../sync/engine";
import { JoinError, attachTo, claimInvite, detach, takeInviteFromUrl } from "../sync/join";
import { IdbStore, type OpStore } from "../sync/store";
import { Main } from "./Main";
import { Bird, Scene } from "./Scene";
import { type SceneModel, jitter } from "../scene/scene";

const IDLE_LOCK_MS = 15 * 60_000;
/** 앱의 'PC에서 보기' 링크로 열렸으면 그 초대(주소창에서는 바로 지움). */
const bootInvite = takeInviteFromUrl();

type Phase =
  | { k: "boot" }
  | { k: "fatal"; msg: string }
  | { k: "join" }
  | { k: "lock"; vault: Vault }
  | { k: "pick"; engine: Engine; secrets: Secrets; password: string }
  | { k: "main"; engine: Engine; secrets: Secrets };

async function startEngine(store: OpStore, s: Secrets): Promise<Engine> {
  const relay = new Relay(s.relay, () => s.token);
  const hk = await SealKey.of(unb64(s.hk));
  const engine = new Engine(relay, store, hk,
    { spaceId: s.spaceId, installId: s.installId, deviceId: s.deviceId, memberId: s.memberId }, tabLink(s.spaceId));
  try {
    await engine.load();
  } catch (e) {
    void engine.close(); // 열지 못한 엔진이 탭 통로에 붙어 남지 않게
    throw e;
  }
  return engine;
}

export function App() {
  const [phase, setPhase] = useState<Phase>({ k: "boot" });
  const store = useRef<OpStore | null>(null);

  useEffect(() => {
    (async () => {
      try {
        store.current = await IdbStore.open();
        const vault = await store.current.getMeta<Vault>("vault");
        setPhase(vault ? { k: "lock", vault } : { k: "join" });
      } catch {
        setPhase({ k: "fatal", msg: "이 브라우저에 저장할 수 없어요. 시크릿 창이 아닌 일반 창에서 열어 주세요." });
      }
    })();
  }, []);

  const lock = async () => {
    const vault = await store.current!.getMeta<Vault>("vault");
    setPhase(vault ? { k: "lock", vault } : { k: "join" });
  };

  // 잠그거나 연결을 끊어 엔진을 버리면 다른 탭과의 통로도 닫습니다(버린 엔진이 가구 키를 쥔 채 남지 않게).
  const engine = phase.k === "main" || phase.k === "pick" ? phase.engine : null;
  useEffect(() => () => { void engine?.close(); }, [engine]);

  // 손대지 않으면 잠그기.
  useEffect(() => {
    if (phase.k !== "main" && phase.k !== "pick") return;
    let last = Date.now();
    const touch = () => { last = Date.now(); };
    const evs = ["pointerdown", "keydown", "wheel", "pointermove"];
    evs.forEach((e) => window.addEventListener(e, touch, { passive: true }));
    const t = window.setInterval(() => { if (Date.now() - last > IDLE_LOCK_MS) void lock(); }, 20_000);
    return () => { evs.forEach((e) => window.removeEventListener(e, touch)); window.clearInterval(t); };
  }, [phase.k]);

  switch (phase.k) {
    case "boot": return <Splash text="여는 중…" />;
    case "fatal": return <Splash text={phase.msg} />;
    case "join":
      return <Join onJoined={async (secrets, password) => {
        const s = store.current!;
        await s.clear();
        await s.setMeta("vault", await lockSecrets(secrets, password));
        const engine = await startEngine(s, secrets);
        await engine.sync();
        setPhase({ k: "pick", engine, secrets, password });
      }} />;
    case "lock":
      return <Lock vault={phase.vault} onUnlock={async (secrets, password) => {
        const engine = await startEngine(store.current!, secrets);
        void engine.sync();
        // 연결한 뒤 사람을 고르기 전에 닫았으면 고르기부터.
        if (!secrets.memberId) setPhase({ k: "pick", engine, secrets, password });
        else setPhase({ k: "main", engine, secrets });
      }} onReset={async () => { await store.current!.clear(); setPhase({ k: "join" }); }} />;
    case "pick":
      return <Pick engine={phase.engine} onPick={async (memberId) => {
        await attachTo(phase.engine, memberId);
        const secrets = { ...phase.secrets, memberId };
        phase.engine.session.memberId = memberId;
        await store.current!.setMeta("vault", await lockSecrets(secrets, phase.password));
        setPhase({ k: "main", engine: phase.engine, secrets });
      }} />;
    case "main":
      return <Main engine={phase.engine} secrets={phase.secrets} store={store.current!} onLock={lock}
        onDisconnect={async () => {
          await detach(phase.engine);
          await store.current!.clear();
          setPhase({ k: "join" });
        }}
        onForget={async () => { await store.current!.clear(); setPhase({ k: "join" }); }} />;
  }
}

/** 연결·잠금 화면의 보기 그림: 이 달의 꽃이 핀 가지. 장부를 열기 전이라 실제 숫자와 아무 관련이 없습니다. */
const sample: Omit<SceneModel, "dark"> = (() => {
  const now = new Date(), n = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate();
  const days = Array.from({ length: n }, (_, i) => ({ spent: i % 7 === 3 || i % 11 === 5 ? 0 : Math.round(20_000 + 55_000 * (1 + jitter(i, 5))), income: i === 9 || i === 16 ? 1 : 0, planned: i % 6 === 2 }));
  return { days, today: Math.floor((n * 2) / 3), free: 0.44, reserved: 0.1, month: now.getMonth() + 1, birds: [{ color: 0, sings: true }, { color: 1, sings: true }], eggs: [0.5] };
})();
function GateScene() {
  return <div class="gate-scene" aria-hidden="true"><Scene model={sample} id="gate" summary="" /></div>;
}

function Splash({ text }: { text: string }) {
  return <div class="splash"><img src="art/art_family.webp" alt="" width="160" height="160" /><p>{text}</p></div>;
}

function Join({ onJoined }: { onJoined: (s: Secrets, password: string) => Promise<void> }) {
  const [link, setLink] = useState(bootInvite ?? "");
  const [pw, setPw] = useState("");
  const [pw2, setPw2] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const submit = async (e: Event) => {
    e.preventDefault();
    setErr(null);
    if (pw.length < MIN_PASSWORD) return setErr(`웹 잠금 비밀번호는 ${MIN_PASSWORD}자 이상으로 정해 주세요.`);
    if (pw !== pw2) return setErr("두 비밀번호가 달라요.");
    setBusy(true);
    try {
      await onJoined(await claimInvite(__RELAY__, link), pw);
    } catch (x) {
      setErr(x instanceof JoinError ? x.message : `연결하지 못했어요 (${x instanceof Error ? x.message : String(x)})`);
    } finally {
      setBusy(false);
    }
  };
  return (
    <div class="gate"><GateScene />
      <form class="gate-card" onSubmit={submit}>
        <div class="brand"><img src="icon-192.png" alt="" width="36" height="36" />둥지 PC</div>
        <h1>PC에서 가계부 보기</h1>
        {bootInvite && <p class="info">폰에서 보낸 연결 링크를 받았어요. 이 PC에서 쓸 잠금 비밀번호만 정하면 돼요(30분 안에, 한 번만).</p>}
        <ol class="steps">
          <li>폰에서 둥지 → 가족 → <b>PC에서 보기</b> → <b>PC로 보내기</b>(카카오톡 '나와의 채팅')</li>
          <li>PC 카카오톡에서 그 링크를 누르면 여기로 와요. 아니면 링크를 아래에 붙여 넣기</li>
          <li>이 PC에서만 쓸 잠금 비밀번호 정하기</li>
        </ol>
        <label for="link">초대 링크</label>
        <input id="link" value={link} onInput={(e) => setLink(e.currentTarget.value)} placeholder="https://jeiel85.github.io/doran/join/#m.…" autoComplete="off" required />
        <label for="pw">웹 잠금 비밀번호</label>
        <input id="pw" type="password" value={pw} onInput={(e) => setPw(e.currentTarget.value)} autoComplete="new-password" required />
        <label for="pw2">비밀번호 확인</label>
        <input id="pw2" type="password" value={pw2} onInput={(e) => setPw2(e.currentTarget.value)} autoComplete="new-password" required />
        {err && <p class="err" role="alert">{err}</p>}
        <button class="btn primary" disabled={busy}>{busy ? "연결하는 중…" : "연결하기"}</button>
        <p class="fine">가계부 내용은 이 브라우저 안에서만 풀려요. 서버에는 암호문만 있어요.
          <b> 회사·PC방처럼 여럿이 쓰는 PC에서는 연결하지 마세요.</b> 비밀번호를 잊으면 폰에서 새 링크로 다시 연결하면 돼요.</p>
      </form>
    </div>
  );
}

function Lock({ vault, onUnlock, onReset }: { vault: Vault; onUnlock: (s: Secrets, password: string) => Promise<void>; onReset: () => Promise<void> }) {
  const [pw, setPw] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const [resetAsk, setResetAsk] = useState(false);
  const submit = async (e: Event) => {
    e.preventDefault();
    // 연달아 틀리면 잠시 기다리게 합니다(#112).
    const wait = waitLeft();
    if (wait > 0) { setErr(`여러 번 틀려서 ${Math.ceil(wait / 1000)}초 뒤에 다시 넣을 수 있어요.`); return; }
    setBusy(true);
    setErr(null);
    try {
      const s = await unlockSecrets(vault, pw);
      noteUnlock(s !== null);
      if (!s) {
        const next = waitLeft();
        setErr(next > 0 ? `비밀번호가 맞지 않아요. ${Math.ceil(next / 1000)}초 뒤에 다시 넣을 수 있어요.` : "비밀번호가 맞지 않아요.");
        setBusy(false);
        return;
      }
      await onUnlock(s, pw);
    } catch (x) {
      setErr(`열지 못했어요 (${x instanceof Error ? x.message : String(x)})`);
      setBusy(false);
    }
  };
  return (
    <div class="gate"><GateScene />
      <form class="gate-card" onSubmit={submit}>
        <div class="brand"><img src="icon-192.png" alt="" width="36" height="36" />둥지 PC</div>
        <h1>잠겨 있어요</h1>
        {bootInvite && <p class="info">이 PC는 이미 연결돼 있어요. 받은 링크로 처음부터 다시 연결하려면 아래 '비밀번호를 잊었어요'로 지운 뒤 연결하세요.</p>}
        <label for="unlock">웹 잠금 비밀번호</label>
        <input id="unlock" type="password" value={pw} onInput={(e) => setPw(e.currentTarget.value)} autoComplete="current-password" autoFocus required />
        {err && <p class="err" role="alert">{err}</p>}
        <button class="btn primary" disabled={busy}>{busy ? "여는 중…" : "열기"}</button>
        {!resetAsk ? (
          <button type="button" class="btn link" onClick={() => setResetAsk(true)}>비밀번호를 잊었어요</button>
        ) : (
          <div class="confirm">
            <p>이 PC에 저장된 가계부 사본과 키를 지우고 처음부터 다시 연결해요. 가족 장부는 그대로예요.
              폰의 가족 화면에 이 PC가 남아 있으면 '내보내기'로 빼 주세요.</p>
            <div class="row">
              <button type="button" class="btn danger" onClick={() => void onReset()}>지우고 다시 연결</button>
              <button type="button" class="btn" onClick={() => setResetAsk(false)}>취소</button>
            </div>
          </div>
        )}
      </form>
    </div>
  );
}

function Pick({ engine, onPick }: { engine: Engine; onPick: (memberId: string) => Promise<void> }) {
  const [, force] = useState(0);
  const [busy, setBusy] = useState(false);
  useEffect(() => engine.subscribe(() => force((n) => n + 1)), [engine]);
  const members = engine.state.activeMembers.filter((m) => m.role !== "sender");
  // 장부를 아직 못 받았으면(첫 연결이 끊겼을 때) 몇 초마다 다시 받습니다.
  useEffect(() => {
    if (members.length > 0) return;
    const t = window.setInterval(() => void engine.sync(), 5_000);
    return () => window.clearInterval(t);
  }, [engine, members.length]);
  return (
    <div class="gate"><GateScene />
      <div class="gate-card">
        <div class="brand"><img src="icon-192.png" alt="" width="36" height="36" />둥지 PC</div>
        <h1>누구의 PC인가요?</h1>
        <p class="muted">고른 사람의 기기로 연결돼요. 새 사람을 만들지 않아요.</p>
        {members.length === 0 && <p class="muted">가족 장부를 받는 중이에요… {engine.status.phase === "offline" ? "(서버에 닿지 않아요)" : ""}</p>}
        <div class="pick">
          {members.map((m) => (
            <button key={m.id} class="btn pick-btn" disabled={busy} onClick={async () => { setBusy(true); await onPick(m.id); }}>
              <Bird color={m.color} size={40} />{m.name}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
