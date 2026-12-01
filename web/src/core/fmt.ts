/** 폰의 Fmt(core/Core.kt)와 같은 금액 표기. */
const comma = new Intl.NumberFormat("ko-KR");

export const num = (n: number) => comma.format(n);
export const won = (n: number) => `${comma.format(n)}원`;

/** 달력 칸: 100만 원 아래는 원 단위(쉼표), 그 위는 만 단위, 1억 위는 억(Fmt.cell). */
export function cell(amount: number): string {
  const a = Math.abs(amount);
  let s: string;
  if (a >= 100_000_000) s = `${(a / 100_000_000).toFixed(1)}억`.replace(".0억", "억");
  else if (a >= 1_000_000) s = `${comma.format(Math.floor(a / 10_000))}만`;
  else s = comma.format(a);
  return amount < 0 ? `-${s}` : s;
}

export function relative(ms: number, now = Date.now()): string {
  const m = Math.floor((now - ms) / 60_000);
  if (m < 1) return "방금";
  if (m < 60) return `${m}분 전`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h}시간 전`;
  return `${Math.floor(h / 24)}일 전`;
}
