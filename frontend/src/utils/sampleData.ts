import type { BarDto } from '../types';

export function generateSampleBars(count: number, seed?: number): BarDto[] {
  const bars: BarDto[] = [];
  let price = 100;
  const start = new Date('2024-01-01T09:00:00');
  const rng = seed !== undefined ? seededRandom(seed) : Math.random;

  for (let i = 0; i < count; i++) {
    const change = (rng() - 0.48) * 2;
    const open = price;
    price = price * (1 + change / 100);
    const high = Math.max(open, price) * (1 + rng() * 0.01);
    const low = Math.min(open, price) * (1 - rng() * 0.01);
    const date = new Date(start);
    date.setDate(date.getDate() + i);
    bars.push({
      timestamp: date.toISOString().slice(0, 19),
      open: Math.round(open * 100) / 100,
      high: Math.round(high * 100) / 100,
      low: Math.round(low * 100) / 100,
      close: Math.round(price * 100) / 100,
      volume: Math.floor(rng() * 1_000_000) + 500_000,
    });
  }
  return bars;
}

function seededRandom(seed: number) {
  return () => {
    seed = (seed * 9301 + 49297) % 233280;
    return seed / 233280;
  };
}

export const DEFAULT_BAR_COUNT = 200;

/** interval별 거래일당 대략적인 봉 개수 (6.5시간 기준) */
const BARS_PER_DAY: Record<string, number> = {
  '1m': 390,
  '5m': 78,
  '15m': 26,
  '30m': 13,
  '1h': 7,
  '4h': 2,
  '1d': 1,
  '1w': 1,
};

const MAX_SAMPLE_BARS = 10_000;

/**
 * 시작일~종료일 구간에 대해 interval에 맞는 샘플 봉 생성.
 * 1분봉 등 장기간 시 제한 적용.
 */
export function generateSampleBarsForRange(
  startDate: string,
  endDate: string,
  interval: string,
  seed?: number
): BarDto[] {
  const start = new Date(startDate + 'T09:00:00');
  const end = new Date(endDate + 'T15:30:00');
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || start > end) {
    return [];
  }
  const days = Math.ceil((end.getTime() - start.getTime()) / (24 * 60 * 60 * 1000)) + 1;
  const barsPerDay = BARS_PER_DAY[interval.toLowerCase()] ?? 1;
  let count: number;
  if (interval.toLowerCase() === '1w') {
    count = Math.ceil(days / 7);
  } else {
    count = days * barsPerDay;
  }
  count = Math.min(Math.max(count, 50), MAX_SAMPLE_BARS);
  const rng = seed !== undefined ? seededRandom(seed) : Math.random;
  const bars: BarDto[] = [];
  let price = 100;
  const msPerBar = (end.getTime() - start.getTime()) / count;

  for (let i = 0; i < count; i++) {
    const change = (rng() - 0.48) * 2;
    const open = price;
    price = price * (1 + change / 100);
    const high = Math.max(open, price) * (1 + rng() * 0.01);
    const low = Math.min(open, price) * (1 - rng() * 0.01);
    const t = new Date(start.getTime() + i * msPerBar);
    bars.push({
      timestamp: t.toISOString().slice(0, 19),
      open: Math.round(open * 100) / 100,
      high: Math.round(high * 100) / 100,
      low: Math.round(low * 100) / 100,
      close: Math.round(price * 100) / 100,
      volume: Math.floor(rng() * 1_000_000) + 500_000,
    });
  }
  return bars;
}

/**
 * 멀티 종목 샘플 데이터. 각 종목이 동일 날짜 구간의 바를 가짐.
 */
export function generateSampleBarsBySymbol(
  symbols: string[],
  count: number,
  basePrice = 100
): Record<string, BarDto[]> {
  const result: Record<string, BarDto[]> = {};
  const start = new Date('2024-01-01T09:00:00');

  for (const symbol of symbols) {
    const bars: BarDto[] = [];
    let price = basePrice * (0.8 + Math.random() * 0.4);
    const rng = seededRandom(symbol.length * 1000 + count);

    for (let i = 0; i < count; i++) {
      const change = (rng() - 0.48) * 2;
      const open = price;
      price = price * (1 + change / 100);
      const high = Math.max(open, price) * (1 + rng() * 0.01);
      const low = Math.min(open, price) * (1 - rng() * 0.01);
      const date = new Date(start);
      date.setDate(date.getDate() + i);
      bars.push({
        timestamp: date.toISOString().slice(0, 19),
        open: Math.round(open * 100) / 100,
        high: Math.round(high * 100) / 100,
        low: Math.round(low * 100) / 100,
        close: Math.round(price * 100) / 100,
        volume: Math.floor(rng() * 1_000_000) + 500_000,
      });
    }
    result[symbol] = bars;
  }
  return result;
}
