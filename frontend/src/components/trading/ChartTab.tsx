import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { useToast } from '../ui/Toast';
import { TradingChart, type IndicatorToggles, type TradeMarker } from './TradingChart';
import type { Candle } from '../../utils/indicators';

/** 기본 종목: 나스닥 100 지수 추종 ETF (지수 자체는 시세 API가 제공하지 않아 QQQ로 대체) */
const DEFAULT_SYMBOL = 'QQQ';

const TIMEFRAMES: { id: string; label: string; days: number }[] = [
  { id: 'M1', label: '1분', days: 7 },
  { id: 'M5', label: '5분', days: 30 },
  { id: 'M15', label: '15분', days: 40 },
  { id: 'H1', label: '1시간', days: 90 },
  { id: 'D1', label: '일', days: 400 },
  { id: 'W1', label: '주', days: 1500 },
];

const INDICATOR_LABELS: { key: keyof IndicatorToggles; label: string }[] = [
  { key: 'ma', label: '이동평균선' },
  { key: 'bollinger', label: '볼린저밴드' },
  { key: 'ichimoku', label: '일목균형표' },
  { key: 'volume', label: '거래량' },
  { key: 'rsi', label: 'RSI' },
  { key: 'macd', label: 'MACD' },
];

export function ChartTab() {
  const [symbol, setSymbol] = useState(DEFAULT_SYMBOL);
  const [searchInput, setSearchInput] = useState('');
  const [timeframe, setTimeframe] = useState('D1');
  const [candles, setCandles] = useState<Candle[]>([]);
  const [dataSource, setDataSource] = useState('');
  const [loading, setLoading] = useState(true);
  const [showMarkers, setShowMarkers] = useState(true);
  const [markers, setMarkers] = useState<TradeMarker[]>([]);
  const [indicators, setIndicators] = useState<IndicatorToggles>({
    ma: true,
    bollinger: false,
    ichimoku: false,
    volume: true,
    rsi: false,
    macd: false,
  });
  const toast = useToast();

  const load = useCallback(
    async (sym: string, tf: string) => {
      setLoading(true);
      const days = TIMEFRAMES.find((t) => t.id === tf)?.days ?? 200;
      try {
        const r = await api.getCandles(sym, tf, days);
        if (r.candles.length === 0) {
          toast.error(`${sym} ${tf} 데이터를 가져오지 못했습니다. (분봉은 최근 구간만 제공됩니다)`);
        }
        setCandles(r.candles);
        setDataSource(r.dataSource ?? '');
      } catch (e) {
        toast.error(e instanceof Error ? e.message : '차트 로드 실패');
        setCandles([]);
      } finally {
        setLoading(false);
      }
    },
    [toast]
  );

  useEffect(() => {
    load(symbol, timeframe);
  }, [symbol, timeframe, load]);

  // 이 계좌의 체결 내역을 마커로
  useEffect(() => {
    api.getTradingExecutions(symbol)
      .then((list) =>
        setMarkers(
          list.map((p) => ({
            timestamp: p.decidedAt ?? p.createdAt,
            side: p.side,
            price: p.limitPrice,
            quantity: p.quantity,
          }))
        )
      )
      .catch(() => setMarkers([]));
  }, [symbol]);

  const applySearch = () => {
    const s = searchInput.trim().toUpperCase();
    if (!s) return;
    setSymbol(s);
    setSearchInput('');
  };

  const toggleIndicator = (key: keyof IndicatorToggles) =>
    setIndicators((prev) => ({ ...prev, [key]: !prev[key] }));

  const last = candles[candles.length - 1];
  const prev = candles[candles.length - 2];
  const changePct = last && prev && prev.close > 0 ? ((last.close / prev.close - 1) * 100) : null;

  return (
    <div className="flex flex-col gap-3">
      {/* 헤더: 종목 정보 + 검색 */}
      <div className="card">
        <div className="flex flex-wrap items-center gap-3">
          <div>
            <div className="flex items-baseline gap-2">
              <strong style={{ fontSize: '1.25rem' }}>{symbol}</strong>
              {last && <span style={{ fontSize: '1.1rem' }}>${last.close.toFixed(2)}</span>}
              {changePct != null && (
                <span style={{ color: changePct >= 0 ? '#ef4444' : '#3b82f6', fontSize: '0.9rem' }}>
                  {changePct >= 0 ? '+' : ''}{changePct.toFixed(2)}%
                </span>
              )}
            </div>
            {dataSource && (
              <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                출처: {dataSource} · {candles.length}봉
              </span>
            )}
          </div>

          <div style={{ marginLeft: 'auto', display: 'flex', gap: 6 }}>
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') applySearch(); }}
              placeholder="티커 검색 (예: AAPL)"
              style={{ width: 170, padding: '6px 10px' }}
            />
            <button type="button" onClick={applySearch} style={{ padding: '6px 14px' }}>
              검색
            </button>
          </div>
        </div>
      </div>

      {/* 툴바: 봉 주기 + 지표 + 매매내역 */}
      <div className="card">
        <div className="flex flex-wrap items-center gap-4">
          <div className="flex items-center gap-1">
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginRight: 4 }}>주기</span>
            {TIMEFRAMES.map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => setTimeframe(t.id)}
                style={{
                  padding: '4px 10px',
                  fontSize: '0.85rem',
                  background: timeframe === t.id ? 'var(--accent)' : 'var(--surface-hover)',
                  color: timeframe === t.id ? 'white' : 'var(--text)',
                }}
              >
                {t.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap items-center gap-1">
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginRight: 4 }}>지표</span>
            {INDICATOR_LABELS.map(({ key, label }) => (
              <button
                key={key}
                type="button"
                onClick={() => toggleIndicator(key)}
                style={{
                  padding: '4px 10px',
                  fontSize: '0.85rem',
                  background: indicators[key] ? 'var(--accent)' : 'var(--surface-hover)',
                  color: indicators[key] ? 'white' : 'var(--text)',
                }}
              >
                {label}
              </button>
            ))}
          </div>

          <label className="flex items-center gap-1" style={{ fontSize: '0.85rem', cursor: 'pointer' }}>
            <input type="checkbox" checked={showMarkers} onChange={(e) => setShowMarkers(e.target.checked)} />
            매매내역 표시 {markers.length > 0 && `(${markers.length})`}
          </label>
        </div>
      </div>

      {/* 차트 */}
      <div className="card">
        {loading ? (
          <div style={{ height: 460, display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)' }}>
            차트 불러오는 중...
          </div>
        ) : candles.length === 0 ? (
          <div style={{ height: 460, display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)' }}>
            데이터가 없습니다. 다른 종목이나 주기를 선택해보세요.
          </div>
        ) : (
          <TradingChart
            candles={candles}
            indicators={indicators}
            markers={markers}
            showMarkers={showMarkers}
          />
        )}
      </div>
    </div>
  );
}
