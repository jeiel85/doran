/**
 * 날짜는 폰처럼 이 기기의 시간대(한국)로 셉니다. LocalDate 대신 "YYYY-MM-DD" 문자열을 씁니다 —
 * 사전순 비교가 날짜순이고 Map 키로 바로 쓸 수 있습니다.
 */
export type Day = string;
export interface YM { y: number; m: number } // m: 1~12

const pad = (n: number, w = 2) => String(n).padStart(w, "0");

export function dayOf(ms: number): Day {
  const d = new Date(ms);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function parseDay(day: Day): { y: number; m: number; d: number } {
  const [y, m, d] = day.split("-").map(Number);
  return { y, m, d };
}

export function makeDay(y: number, m: number, d: number): Day {
  const dt = new Date(y, m - 1, d);
  return `${dt.getFullYear()}-${pad(dt.getMonth() + 1)}-${pad(dt.getDate())}`;
}

/** 그날 0시(이 기기 시간대)의 밀리초. 폰의 Fmt.millis(LocalDate). */
export function millis(day: Day): number {
  const { y, m, d } = parseDay(day);
  return new Date(y, m - 1, d).getTime();
}

export function addDays(day: Day, n: number): Day {
  const { y, m, d } = parseDay(day);
  return makeDay(y, m, d + n);
}

/** 일=0 … 토=6 */
export function weekday(day: Day): number {
  const { y, m, d } = parseDay(day);
  return new Date(y, m - 1, d).getDay();
}

export function daysBetween(a: Day, b: Day): number {
  return Math.round((millis(b) - millis(a)) / 86_400_000);
}

export const ymOf = (day: Day): YM => { const { y, m } = parseDay(day); return { y, m }; };
export function addMonths(ym: YM, n: number): YM {
  const t = ym.y * 12 + (ym.m - 1) + n;
  return { y: Math.floor(t / 12), m: (t % 12) + 1 };
}
export const ymKey = (ym: YM) => `${ym.y}${pad(ym.m)}`;
export const atDay = (ym: YM, d: number): Day => makeDay(ym.y, ym.m, d);
export const lastDay = (ym: YM): Day => makeDay(ym.y, ym.m + 1, 0);
export const todayDay = (): Day => dayOf(Date.now());

export function dateTimeText(ms: number): string {
  const d = new Date(ms);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** <input type="datetime-local">의 값. */
export function toLocalInput(ms: number): string {
  return dateTimeText(ms).replace(" ", "T");
}
export function fromLocalInput(v: string): number | null {
  const t = new Date(v).getTime();
  return Number.isFinite(t) ? t : null;
}
