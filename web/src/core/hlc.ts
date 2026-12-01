/**
 * 하이브리드 논리 시계. 폰의 Hlc(core/Core.kt)와 같은 문자열 "ms(13)-counter(5)-device"라
 * 사전순 비교가 곧 시간순 비교입니다(DECISIONS.md D-2).
 */
export class Hlc {
  private lastMs = 0;
  private counter = 0;

  constructor(private readonly device: string, private readonly clock: () => number = Date.now) {}

  next(): string {
    const now = this.clock();
    if (now > this.lastMs) {
      this.lastMs = now;
      this.counter = 0;
    } else {
      this.counter++;
      if (this.counter > 99_999) { this.lastMs++; this.counter = 0; }
    }
    return Hlc.format(this.lastMs, this.counter, this.device);
  }

  /** 다른 기기의 시각이 앞서 있으면 따라가서, 내 다음 수정이 그보다 늦게 정렬되게 합니다. */
  observe(remote: string) {
    const [msText, cText] = remote.split("-");
    const ms = Number(msText);
    const c = Number(cText);
    if (!Number.isFinite(ms) || !Number.isFinite(c)) return;
    if (ms > this.lastMs || (ms === this.lastMs && c > this.counter)) {
      this.lastMs = ms;
      this.counter = c;
    }
  }

  static format(ms: number, counter: number, device: string) {
    return `${String(ms).padStart(13, "0")}-${String(counter).padStart(5, "0")}-${device}`;
  }
}

export const SEED = "0000000000000-00000-seed";
