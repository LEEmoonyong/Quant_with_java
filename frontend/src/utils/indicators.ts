/**
 * 차트 오버레이용 기술적 지표 계산.
 * 백엔드 IndicatorService와 별개로, 차트에서 즉시 켜고 끌 수 있도록 프론트에서 계산한다.
 */

export interface Candle {
  timestamp: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface LinePoint {
  time: number;
  value: number;
}

/** 단순이동평균 */
export function sma(values: number[], period: number): (number | null)[] {
  const out: (number | null)[] = new Array(values.length).fill(null);
  let sum = 0;
  for (let i = 0; i < values.length; i++) {
    sum += values[i];
    if (i >= period) sum -= values[i - period];
    if (i >= period - 1) out[i] = sum / period;
  }
  return out;
}

/** 지수이동평균 */
export function ema(values: number[], period: number): (number | null)[] {
  const out: (number | null)[] = new Array(values.length).fill(null);
  if (values.length < period) return out;
  const k = 2 / (period + 1);
  let prev = values.slice(0, period).reduce((a, b) => a + b, 0) / period;
  out[period - 1] = prev;
  for (let i = period; i < values.length; i++) {
    prev = values[i] * k + prev * (1 - k);
    out[i] = prev;
  }
  return out;
}

/** 볼린저 밴드 (상단/중간/하단) */
export function bollinger(values: number[], period = 20, mult = 2) {
  const mid = sma(values, period);
  const upper: (number | null)[] = new Array(values.length).fill(null);
  const lower: (number | null)[] = new Array(values.length).fill(null);
  for (let i = period - 1; i < values.length; i++) {
    const slice = values.slice(i - period + 1, i + 1);
    const m = mid[i];
    if (m == null) continue;
    const variance = slice.reduce((a, v) => a + (v - m) ** 2, 0) / period;
    const sd = Math.sqrt(variance);
    upper[i] = m + mult * sd;
    lower[i] = m - mult * sd;
  }
  return { upper, mid, lower };
}

/** RSI (Wilder) */
export function rsi(values: number[], period = 14): (number | null)[] {
  const out: (number | null)[] = new Array(values.length).fill(null);
  if (values.length <= period) return out;
  let gain = 0;
  let loss = 0;
  for (let i = 1; i <= period; i++) {
    const d = values[i] - values[i - 1];
    if (d >= 0) gain += d;
    else loss -= d;
  }
  let avgGain = gain / period;
  let avgLoss = loss / period;
  out[period] = avgLoss === 0 ? 100 : 100 - 100 / (1 + avgGain / avgLoss);
  for (let i = period + 1; i < values.length; i++) {
    const d = values[i] - values[i - 1];
    const g = d > 0 ? d : 0;
    const l = d < 0 ? -d : 0;
    avgGain = (avgGain * (period - 1) + g) / period;
    avgLoss = (avgLoss * (period - 1) + l) / period;
    out[i] = avgLoss === 0 ? 100 : 100 - 100 / (1 + avgGain / avgLoss);
  }
  return out;
}

/** MACD (line, signal, histogram) */
export function macd(values: number[], fast = 12, slow = 26, signalPeriod = 9) {
  const emaFast = ema(values, fast);
  const emaSlow = ema(values, slow);
  const line: (number | null)[] = values.map((_, i) =>
    emaFast[i] != null && emaSlow[i] != null ? (emaFast[i] as number) - (emaSlow[i] as number) : null
  );
  // signal은 line의 유효 구간에 대해서만 EMA를 계산한다
  const firstValid = line.findIndex((v) => v != null);
  const signal: (number | null)[] = new Array(values.length).fill(null);
  if (firstValid >= 0) {
    const valid = line.slice(firstValid).map((v) => v as number);
    const sig = ema(valid, signalPeriod);
    sig.forEach((v, i) => {
      signal[firstValid + i] = v;
    });
  }
  const hist: (number | null)[] = values.map((_, i) =>
    line[i] != null && signal[i] != null ? (line[i] as number) - (signal[i] as number) : null
  );
  return { line, signal, hist };
}

/**
 * 일목균형표.
 * 전환선(9), 기준선(26), 선행스팬A/B, 후행스팬(26).
 * 선행스팬은 26봉 앞으로 이동하지만, 차트 정렬을 단순하게 유지하려고
 * 여기서는 이동하지 않은 원본 값을 반환한다(시각적 구름은 근사).
 */
export function ichimoku(candles: Candle[], conv = 9, base = 26, spanB = 52) {
  const n = candles.length;
  const hi = candles.map((c) => c.high);
  const lo = candles.map((c) => c.low);

  const midpoint = (period: number, i: number): number | null => {
    if (i < period - 1) return null;
    let h = -Infinity;
    let l = Infinity;
    for (let j = i - period + 1; j <= i; j++) {
      if (hi[j] > h) h = hi[j];
      if (lo[j] < l) l = lo[j];
    }
    return (h + l) / 2;
  };

  const tenkan: (number | null)[] = new Array(n).fill(null);
  const kijun: (number | null)[] = new Array(n).fill(null);
  const senkouA: (number | null)[] = new Array(n).fill(null);
  const senkouB: (number | null)[] = new Array(n).fill(null);
  const chikou: (number | null)[] = new Array(n).fill(null);

  for (let i = 0; i < n; i++) {
    tenkan[i] = midpoint(conv, i);
    kijun[i] = midpoint(base, i);
    senkouB[i] = midpoint(spanB, i);
    if (tenkan[i] != null && kijun[i] != null) {
      senkouA[i] = ((tenkan[i] as number) + (kijun[i] as number)) / 2;
    }
    // 후행스팬: 현재 종가를 26봉 뒤로
    if (i - base >= 0) chikou[i - base] = candles[i].close;
  }
  return { tenkan, kijun, senkouA, senkouB, chikou };
}

/** null을 걸러 lightweight-charts용 라인 데이터로 변환 */
export function toLineData(times: number[], values: (number | null)[]): LinePoint[] {
  const out: LinePoint[] = [];
  for (let i = 0; i < values.length; i++) {
    const v = values[i];
    if (v != null && Number.isFinite(v)) out.push({ time: times[i], value: v });
  }
  return out;
}
