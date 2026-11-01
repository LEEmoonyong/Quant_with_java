import { useEffect, useRef } from 'react';
import {
  createChart,
  CandlestickSeries,
  LineSeries,
  HistogramSeries,
  createSeriesMarkers,
} from 'lightweight-charts';
import type { Time } from 'lightweight-charts';
import { sma, bollinger, rsi, macd, ichimoku, toLineData, type Candle } from '../../utils/indicators';

export interface IndicatorToggles {
  ma: boolean;
  bollinger: boolean;
  ichimoku: boolean;
  volume: boolean;
  rsi: boolean;
  macd: boolean;
}

export interface TradeMarker {
  timestamp: string;
  side: 'BUY' | 'SELL';
  price: number;
  quantity: number;
}

interface Props {
  candles: Candle[];
  indicators: IndicatorToggles;
  markers: TradeMarker[];
  showMarkers: boolean;
  height?: number;
}

function toTime(ts: string): number {
  if (!ts) return 0;
  let s = ts.trim().replace(' ', 'T');
  s = s.replace(/\.(\d+)/, (_m, frac: string) => `.${(frac + '000').slice(0, 3)}`);
  const hasTz = s.endsWith('Z') || /[+-]\d{2}:\d{2}$/.test(s);
  if (!hasTz) s = `${s}Z`;
  const ms = new Date(s).getTime();
  return Number.isNaN(ms) ? 0 : Math.floor(ms / 1000);
}

export function TradingChart({ candles, indicators, markers, showMarkers, height = 460 }: Props) {
  const mainRef = useRef<HTMLDivElement>(null);
  const rsiRef = useRef<HTMLDivElement>(null);
  const macdRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!mainRef.current || candles.length === 0) return;

    const style = getComputedStyle(document.documentElement);
    const textColor = style.getPropertyValue('--text').trim() || '#d1d5db';
    const gridColor = style.getPropertyValue('--border').trim() || '#2a2e39';

    const baseOptions = {
      layout: { background: { color: 'transparent' }, textColor },
      grid: { vertLines: { color: gridColor }, horzLines: { color: gridColor } },
      rightPriceScale: { borderColor: gridColor },
      timeScale: { borderColor: gridColor, timeVisible: true, secondsVisible: false },
      crosshair: { mode: 0 as const },
    };

    const chart = createChart(mainRef.current, {
      ...baseOptions,
      width: mainRef.current.clientWidth,
      height,
    });

    const times = candles.map((c) => toTime(c.timestamp));
    const closes = candles.map((c) => c.close);

    const candleSeries = chart.addSeries(CandlestickSeries, {
      upColor: '#ef4444',
      downColor: '#3b82f6',
      borderUpColor: '#ef4444',
      borderDownColor: '#3b82f6',
      wickUpColor: '#ef4444',
      wickDownColor: '#3b82f6',
    });
    candleSeries.setData(
      candles.map((c, i) => ({
        time: times[i] as Time,
        open: c.open,
        high: c.high,
        low: c.low,
        close: c.close,
      }))
    );

    // 거래량 (메인 차트 하단 오버레이)
    if (indicators.volume) {
      const volSeries = chart.addSeries(HistogramSeries, {
        priceFormat: { type: 'volume' },
        priceScaleId: 'vol',
      });
      chart.priceScale('vol').applyOptions({ scaleMargins: { top: 0.82, bottom: 0 } });
      volSeries.setData(
        candles.map((c, i) => ({
          time: times[i] as Time,
          value: c.volume,
          color: c.close >= c.open ? 'rgba(239,68,68,0.45)' : 'rgba(59,130,246,0.45)',
        }))
      );
    }

    // 이동평균선 5 / 20 / 60
    if (indicators.ma) {
      const maConfigs = [
        { p: 5, color: '#f59e0b' },
        { p: 20, color: '#10b981' },
        { p: 60, color: '#8b5cf6' },
      ];
      maConfigs.forEach(({ p, color }) => {
        const s = chart.addSeries(LineSeries, { color, lineWidth: 1, priceLineVisible: false, lastValueVisible: false });
        s.setData(toLineData(times, sma(closes, p)).map((d) => ({ time: d.time as Time, value: d.value })));
      });
    }

    // 볼린저 밴드
    if (indicators.bollinger) {
      const bb = bollinger(closes, 20, 2);
      const mk = (vals: (number | null)[], color: string, width: 1 | 2 = 1) => {
        const s = chart.addSeries(LineSeries, { color, lineWidth: width, priceLineVisible: false, lastValueVisible: false });
        s.setData(toLineData(times, vals).map((d) => ({ time: d.time as Time, value: d.value })));
      };
      mk(bb.upper, 'rgba(148,163,184,0.9)');
      mk(bb.mid, 'rgba(148,163,184,0.5)');
      mk(bb.lower, 'rgba(148,163,184,0.9)');
    }

    // 일목균형표
    if (indicators.ichimoku) {
      const ich = ichimoku(candles);
      const mk = (vals: (number | null)[], color: string) => {
        const s = chart.addSeries(LineSeries, { color, lineWidth: 1, priceLineVisible: false, lastValueVisible: false });
        s.setData(toLineData(times, vals).map((d) => ({ time: d.time as Time, value: d.value })));
      };
      mk(ich.tenkan, '#ef4444');   // 전환선
      mk(ich.kijun, '#3b82f6');    // 기준선
      mk(ich.senkouA, 'rgba(16,185,129,0.7)');
      mk(ich.senkouB, 'rgba(245,158,11,0.7)');
      mk(ich.chikou, 'rgba(148,163,184,0.7)');
    }

    // 매매 내역 마커
    if (showMarkers && markers.length > 0) {
      createSeriesMarkers(
        candleSeries,
        markers.map((m) => ({
          time: toTime(m.timestamp) as Time,
          position: m.side === 'BUY' ? ('belowBar' as const) : ('aboveBar' as const),
          color: m.side === 'BUY' ? '#ef4444' : '#3b82f6',
          shape: m.side === 'BUY' ? ('arrowUp' as const) : ('arrowDown' as const),
          text: `${m.side === 'BUY' ? '매수' : '매도'} ${m.quantity}`,
        }))
      );
    }

    chart.timeScale().fitContent();

    // 보조 차트: RSI
    let rsiChart: ReturnType<typeof createChart> | null = null;
    if (indicators.rsi && rsiRef.current) {
      rsiChart = createChart(rsiRef.current, {
        ...baseOptions,
        width: rsiRef.current.clientWidth,
        height: 120,
      });
      const s = rsiChart.addSeries(LineSeries, { color: '#a855f7', lineWidth: 1 });
      s.setData(toLineData(times, rsi(closes, 14)).map((d) => ({ time: d.time as Time, value: d.value })));
      s.createPriceLine({ price: 70, color: 'rgba(239,68,68,0.5)', lineWidth: 1, lineStyle: 2, axisLabelVisible: true, title: '70' });
      s.createPriceLine({ price: 30, color: 'rgba(59,130,246,0.5)', lineWidth: 1, lineStyle: 2, axisLabelVisible: true, title: '30' });
      rsiChart.timeScale().fitContent();
    }

    // 보조 차트: MACD
    let macdChart: ReturnType<typeof createChart> | null = null;
    if (indicators.macd && macdRef.current) {
      macdChart = createChart(macdRef.current, {
        ...baseOptions,
        width: macdRef.current.clientWidth,
        height: 120,
      });
      const m = macd(closes);
      const histSeries = macdChart.addSeries(HistogramSeries, {});
      histSeries.setData(
        toLineData(times, m.hist).map((d) => ({
          time: d.time as Time,
          value: d.value,
          color: d.value >= 0 ? 'rgba(239,68,68,0.6)' : 'rgba(59,130,246,0.6)',
        }))
      );
      const lineS = macdChart.addSeries(LineSeries, { color: '#f59e0b', lineWidth: 1 });
      lineS.setData(toLineData(times, m.line).map((d) => ({ time: d.time as Time, value: d.value })));
      const sigS = macdChart.addSeries(LineSeries, { color: '#10b981', lineWidth: 1 });
      sigS.setData(toLineData(times, m.signal).map((d) => ({ time: d.time as Time, value: d.value })));
      macdChart.timeScale().fitContent();
    }

    // 메인/보조 차트 시간축 동기화
    const subCharts = [rsiChart, macdChart].filter(Boolean) as ReturnType<typeof createChart>[];
    const syncHandler = (range: unknown) => {
      subCharts.forEach((c) => {
        try {
          c.timeScale().setVisibleLogicalRange(range as never);
        } catch { /* 차트가 아직 준비되지 않은 경우 무시 */ }
      });
    };
    chart.timeScale().subscribeVisibleLogicalRangeChange(syncHandler);

    const onResize = () => {
      if (mainRef.current) chart.applyOptions({ width: mainRef.current.clientWidth });
      if (rsiChart && rsiRef.current) rsiChart.applyOptions({ width: rsiRef.current.clientWidth });
      if (macdChart && macdRef.current) macdChart.applyOptions({ width: macdRef.current.clientWidth });
    };
    window.addEventListener('resize', onResize);

    return () => {
      window.removeEventListener('resize', onResize);
      chart.remove();
      rsiChart?.remove();
      macdChart?.remove();
    };
  }, [candles, indicators, markers, showMarkers, height]);

  return (
    <div className="flex flex-col gap-1">
      <div ref={mainRef} style={{ width: '100%' }} />
      {indicators.rsi && (
        <div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', padding: '2px 4px' }}>RSI(14)</div>
          <div ref={rsiRef} style={{ width: '100%' }} />
        </div>
      )}
      {indicators.macd && (
        <div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', padding: '2px 4px' }}>MACD(12,26,9)</div>
          <div ref={macdRef} style={{ width: '100%' }} />
        </div>
      )}
    </div>
  );
}
