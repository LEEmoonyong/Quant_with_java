import { useEffect, useRef, useMemo } from 'react';
import { createChart, CandlestickSeries, createSeriesMarkers } from 'lightweight-charts';
import type { Time } from 'lightweight-charts';

interface Props {
  candles: Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume: number }>;
  markers: Array<{ timestamp: string; side: string; price: number; quantity: number; tradeIndex: number; label: string }>;
  height?: number;
  showVolume?: boolean;
  /** symbol, timeframe, priceMode, actualLoadedRange 표시용 */
  marketContext?: { symbol?: string; timeframe?: string; priceMode?: string | null; actualLoadedStart?: string | null; actualLoadedEnd?: string | null } | null;
}

function toChartTime(ts: string): number {
  if (!ts) return 0;

  // 1) 공백 구분자 → T로 통일 ("2026-04-24 09:30:00" 대응)
  let s = ts.trim().replace(' ', 'T');

  // 2) 소수부를 ms(3자리)로 통일
  //    .123456789 → .123
  //    .12        → .120
  //    .1         → .100
  s = s.replace(/\.(\d+)/, (_: string, frac: string) => `.${(frac + '000').slice(0, 3)}`);

  // 3) timezone이 없으면 Z를 붙여 UTC로 파싱
  //    - "....Z" (UTC) 또는 "....+09:00" (offset)이면 그대로 둔다
  const hasTz = s.endsWith('Z') || /[+-]\d{2}:\d{2}$/.test(s);
  if (!hasTz) s = `${s}Z`;

  const ms = new Date(s).getTime();
  if (!Number.isNaN(ms) && ms > 0) return Math.floor(ms / 1000);

  // 4) 그래도 실패하면 수동 파싱 fallback (초 단위까지만)
  const match = ts.match(/(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})/);
  if (match) {
    const y = Number(match[1]);
    const mo = Number(match[2]);
    const d = Number(match[3]);
    const h = Number(match[4]);
    const mi = Number(match[5]);
    const sec = Number(match[6]);
    return Math.floor(Date.UTC(y, mo - 1, d, h, mi, sec) / 1000);
  }

  // 5) 완전 실패 시 디버그 로그
  console.warn('[toChartTime] 파싱 실패한 timestamp:', ts);
  return 0;
}

export function BacktestCandleChart({ candles, markers, height = 360, marketContext }: Props) {
  const containerRef = useRef<HTMLDivElement>(null);
  const chartRef = useRef<ReturnType<typeof createChart> | null>(null);

  // number 기반 내부 타입, setData 호출 시점에만 Time으로 캐스팅
  const candleData = useMemo(() => {
    const mapped = candles.map((c) => ({
      time: toChartTime(c.timestamp),   // number
      open: c.open,
      high: c.high,
      low: c.low,
      close: c.close,
    }));

    const failed = mapped.filter((c) => c.time === 0);
    if (failed.length > 0) {
      console.warn('[CandleChart] 파싱 실패 캔들 수:', failed.length);
      const sample = candles.find((c) => toChartTime(c.timestamp) === 0)?.timestamp;
      if (sample) console.warn('[CandleChart] 실패 예시 (원본):', sample);
    }

    const valid = mapped.filter((c) =>
      c.time > 0 &&
      Number.isFinite(c.open) &&
      Number.isFinite(c.high) &&
      Number.isFinite(c.low) &&
      Number.isFinite(c.close) &&
      !(c.open === c.high && c.high === c.low && c.low === c.close)
    );
    valid.sort((a, b) => a.time - b.time);

    if (import.meta.env.DEV) {
      const flatCount = mapped.filter((c) => c.open === c.high && c.high === c.low && c.low === c.close).length;
      console.log('[CandleChart] 전체:', candles.length, '| 유효:', valid.length, '| 제거됨:', candles.length - valid.length, '| flat 제거:', flatCount);
      if (valid.length > 0) {
        console.log('[CandleChart] 첫 캔들 time:', new Date(valid[0].time * 1000).toISOString());
        console.log('[CandleChart] 마지막 캔들 time:', new Date(valid[valid.length - 1].time * 1000).toISOString());
      }
    }

    return valid;
  }, [candles]);

  const markerData = useMemo((): Array<{ time: Time; position: 'aboveBar' | 'belowBar'; color: string; shape: 'arrowDown' | 'arrowUp' | 'circle'; text: string; price?: number }> => {
    const times = [...new Set(candleData.map((c) => c.time))].sort((a, b) => a - b);
    const snapToCandle = (t: number): number => {  // returns number, cast to Time at use site
      if (times.includes(t)) return t;
      if (times.length === 0) return t;
      let best = times[0];
      for (const ct of times) {
        if (Math.abs(ct - t) < Math.abs(best - t)) best = ct;
      }
      return best;
    };
    return markers.map((m) => {
      const t = toChartTime(m.timestamp);
      const isForceClose = m.side === 'FORCE_CLOSE';
      return {
        time: snapToCandle(t) as Time,
        position: (m.side === 'BUY' ? 'belowBar' : 'aboveBar') as 'aboveBar' | 'belowBar',
        color: m.side === 'BUY' ? '#26a69a' : (isForceClose ? '#FFA500' : '#ef5350'),
        shape: (m.side === 'BUY' ? 'arrowUp' : (isForceClose ? 'circle' : 'arrowDown')) as 'arrowUp' | 'arrowDown' | 'circle',
        text: isForceClose
          ? `CLOSE @ ${m.price.toFixed(2)} (종료)`
          : `${m.side} @ ${m.price.toFixed(2)} x${m.quantity}`,
        price: m.price,
      };
    });
  }, [markers, candleData]);

  useEffect(() => {
    if (!containerRef.current || candleData.length === 0) return;
    const container = containerRef.current;
    const chart = createChart(container, {
      width: container.clientWidth,
      height,
      layout: { background: { color: 'transparent' }, textColor: 'var(--text-muted, #8b949e)' },
      grid: { vertLines: { color: 'var(--border, #2a3142)' }, horzLines: { color: 'var(--border, #2a3142)' } },
      rightPriceScale: { borderColor: 'var(--border, #2a3142)' },
      timeScale: { borderColor: 'var(--border, #2a3142)', timeVisible: true },
      crosshair: { mode: 1 },
    });
    chartRef.current = chart;

    const candlestickSeries = chart.addSeries(CandlestickSeries, {
      upColor: '#26a69a',
      downColor: '#ef5350',
      borderUpColor: '#26a69a',
      borderDownColor: '#ef5350',
    });
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    candlestickSeries.setData(candleData as any);
    chart.timeScale().fitContent();

    if (markerData.length > 0) {
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      const seriesMarkers = createSeriesMarkers(candlestickSeries as any, markerData);
      seriesMarkers.setMarkers(markerData);
    }

    const handleResize = () => {
      if (container && chartRef.current) chartRef.current.applyOptions({ width: container.clientWidth });
    };
    window.addEventListener('resize', handleResize);
    return () => {
      window.removeEventListener('resize', handleResize);
      chart.remove();
      chartRef.current = null;
    };
  }, [candleData, markerData, height]);

  if (candles.length === 0) {
    return (
      <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, color: 'var(--text-muted)' }}>
        캔들 데이터가 없습니다.
      </div>
    );
  }

  const headerParts: string[] = ['캔들차트 + 매수/매도 시점'];
  if (marketContext?.symbol) headerParts.push(marketContext.symbol);
  if (marketContext?.timeframe) headerParts.push(marketContext.timeframe);
  if (marketContext?.priceMode) headerParts.push(`(${marketContext.priceMode})`);
  const loadedRange = marketContext?.actualLoadedStart && marketContext?.actualLoadedEnd
    ? `${marketContext.actualLoadedStart.slice(0, 10)} ~ ${marketContext.actualLoadedEnd.slice(0, 16)}`
    : null;

  return (
    <div>
      <h4 style={{ margin: '0 0 0.5rem', fontSize: '0.95rem' }}>{headerParts.join(' ')}</h4>
      {loadedRange && (
        <div style={{ marginBottom: 4, fontSize: '0.8rem', color: 'var(--text-muted)' }}>Loaded: {loadedRange}</div>
      )}
      <div ref={containerRef} style={{ width: '100%', height }} />
    </div>
  );
}
