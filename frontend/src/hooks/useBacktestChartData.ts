import { useMemo } from 'react';

const MAX_POINTS = 800;
const SAFE_MIN = 1e-12;

function isFiniteNumber(v: number): boolean {
  return typeof v === 'number' && Number.isFinite(v) && !Number.isNaN(v);
}

/** NaN/Infinity 제거 및 downsampling */
export function sanitizeEquityCurve(curve: number[] | undefined): number[] {
  if (!curve || !Array.isArray(curve)) return [];
  const filtered = curve.filter((v) => isFiniteNumber(v) && v >= -SAFE_MIN);
  if (filtered.length <= MAX_POINTS) return filtered;
  const step = Math.ceil(filtered.length / MAX_POINTS);
  const out: number[] = [];
  for (let i = 0; i < filtered.length; i += step) {
    out.push(Math.max(SAFE_MIN, filtered[i]));
  }
  return out;
}

/** Drawdown series용 equity 기반 계산 */
export function computeDrawdownData(equity: number[]): { index: number; drawdown: number }[] {
  if (equity.length === 0) return [];
  const initial = Math.max(equity[0], SAFE_MIN);
  let peak = initial;
  return equity.map((e, i) => {
    const v = Math.max(initial * 0.001, e);
    if (v > peak) peak = v;
    const dd = peak > SAFE_MIN ? ((peak - v) / peak) * 100 : 0;
    return { index: i, drawdown: -Math.min(100, dd) };
  });
}

/** 캔들 데이터 validation. 백엔드 candleSeries를 그대로 사용, 마지막 봉 보존. */
export function sanitizeCandles(
  candles: Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume?: number }> | undefined
): Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume: number }> {
  if (!candles || !Array.isArray(candles)) return [];
  const out: Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume: number }> = [];
  for (const c of candles) {
    if (!c?.timestamp || typeof c.timestamp !== 'string') continue;
    const o = Number(c.open);
    const h = Number(c.high);
    const l = Number(c.low);
    const cl = Number(c.close);
    const v = Number(c.volume) || 0;
    if (!isFiniteNumber(o) || !isFiniteNumber(h) || !isFiniteNumber(l) || !isFiniteNumber(cl)) continue;
    if (h < l) continue;

    // flat bar 제거 (open=high=low=close 인 완전 평탄 봉)
    // VirtualEtfSeriesBuilder에서 구성종목 데이터가 없는 구간에 생성되던 "가짜 봉"을 차트에서 제외한다.
    if (o === h && h === l && l === cl) continue;

    out.push({
      timestamp: c.timestamp,
      open: o,
      high: h,
      low: l,
      close: cl,
      volume: v >= 0 ? v : 0,
    });
  }
  if (out.length <= MAX_POINTS) return out;
  const step = Math.ceil((out.length - 1) / (MAX_POINTS - 1));
  const sampled: typeof out = [];
  for (let i = 0; i < out.length; i += step) sampled.push(out[i]);
  if (out.length > 0 && (sampled.length === 0 || sampled[sampled.length - 1].timestamp !== out[out.length - 1].timestamp)) {
    sampled.push(out[out.length - 1]);
  }
  return sampled;
}

/** Trade markers validation */
export function sanitizeTradeMarkers(
  markers: Array<{ timestamp: string; side: string; price: number; quantity: number; tradeIndex?: number; label?: string }> | undefined
): Array<{ timestamp: string; side: string; price: number; quantity: number; tradeIndex: number; label: string }> {
  if (!markers || !Array.isArray(markers)) return [];
  const MAX_MARKERS = 500;
  return markers
    .filter((m) => m?.timestamp && isFiniteNumber(Number(m.price)))
    .slice(0, MAX_MARKERS)
    .map((m) => ({
      timestamp: String(m.timestamp),
      side: String(m.side || ''),
      price: Number(m.price),
      quantity: Number(m.quantity) || 0,
      tradeIndex: typeof m.tradeIndex === 'number' ? m.tradeIndex : 0,
      label: String(m.label ?? ''),
    }));
}

export function useBacktestChartData(result: {
  equityCurve?: number[];
  candleSeries?: Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume?: number }>;
  tradeMarkers?: Array<{ timestamp: string; side: string; price: number; quantity: number; tradeIndex?: number; label?: string }>;
} | null) {
  return useMemo(() => {
    if (!result) return { equity: [], drawdown: [], candles: [], markers: [] };
    try {
      const equity = sanitizeEquityCurve(result.equityCurve);
      const drawdown = computeDrawdownData(equity);
      const candles = sanitizeCandles(result.candleSeries);
      const markers = sanitizeTradeMarkers(result.tradeMarkers);
      return { equity, drawdown, candles, markers };
    } catch (e) {
      console.error('useBacktestChartData:', e);
      return { equity: [], drawdown: [], candles: [], markers: [] };
    }
  }, [result]);
}
