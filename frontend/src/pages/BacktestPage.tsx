import { useState, useEffect } from 'react';
import { api } from '../api';
import { EquityChart } from '../components/EquityChart';
import { MetricsCard } from '../components/MetricsCard';
import { ExtendedMetricsCard } from '../components/ExtendedMetricsCard';
import { TradeTable } from '../components/TradeTable';
import { BenchmarkCompareSection } from '../components/BenchmarkCompareSection';
import { DrawdownChart } from '../components/charts/DrawdownChart';
import { MonthlyReturnHeatmap } from '../components/charts/MonthlyReturnHeatmap';
import { BacktestCandleChart } from '../components/charts/BacktestCandleChart';
import { ChartErrorBoundary } from '../components/ChartErrorBoundary';
import { MaeMfeAnalysis } from '../components/analytics/MaeMfeAnalysis';
import { MonteCarloPanel } from '../components/analytics/MonteCarloPanel';
import { SeasonalityPanel } from '../components/analytics/SeasonalityPanel';
import { useBacktestChartData } from '../hooks/useBacktestChartData';
import { useParamPreset } from '../hooks/useParamPreset';
import { summarizeUniverse } from '../utils/universeSummary';
import type {
  BacktestResponseDto,
  BacktestInterval,
  UserStrategyDefinition,
  SingleMarketBacktestRequestDto,
  UniverseDto,
} from '../types';

const INTERVAL_OPTIONS: { value: BacktestInterval; label: string }[] = [
  { value: '1m', label: '1분봉' }, { value: '5m', label: '5분봉' }, { value: '15m', label: '15분봉' },
  { value: '30m', label: '30분봉' }, { value: '1h', label: '1시간봉' }, { value: '4h', label: '4시간봉' },
  { value: '1d', label: '일봉' }, { value: '1w', label: '주봉' },
];

function formatDate(d: Date): string {
  return d.toISOString().slice(0, 10);
}

function quickDateRange(months: number): { start: string; end: string } {
  const end = new Date();
  const start = new Date();
  start.setMonth(start.getMonth() - months);
  return { start: formatDate(start), end: formatDate(end) };
}

function extractUniverseSelections(universe?: UniverseDto | null): {
  selectedSectors: string[];
  selectedIndustries: string[];
  selectedSymbols: string[];
} {
  const selectedSectors = new Set<string>();
  const selectedIndustries = new Set<string>();
  const selectedSymbols = new Set<string>();

  if (!universe) return { selectedSectors: [], selectedIndustries: [], selectedSymbols: [] };

  const symbols = universe.symbols ?? [];
  for (const s of symbols) {
    const t = (s ?? '').trim();
    if (t) selectedSymbols.add(t);
  }

  const blocks = universe.sectorIndustrySelections ?? [];
  if (blocks.length > 0) {
    for (const b of blocks) {
      if (b?.sector) selectedSectors.add(b.sector);
      for (const ind of b?.industries ?? []) {
        if (!ind) continue;
        if (ind === 'ANY') continue;
        selectedIndustries.add(ind);
      }
    }
    return {
      selectedSectors: Array.from(selectedSectors),
      selectedIndustries: Array.from(selectedIndustries),
      selectedSymbols: Array.from(selectedSymbols),
    };
  }

  if (universe.selectedSector) selectedSectors.add(universe.selectedSector);
  if (universe.selectedIndustry && universe.selectedIndustry !== 'ANY') selectedIndustries.add(universe.selectedIndustry);

  return {
    selectedSectors: Array.from(selectedSectors),
    selectedIndustries: Array.from(selectedIndustries),
    selectedSymbols: Array.from(selectedSymbols),
  };
}

function BacktestChartsSection({ result }: { result: BacktestResponseDto }) {
  const chartData = useBacktestChartData(result);
  if (!result.equityCurve?.length) return null;
  return (
    <>
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))',
          gap: '1.5rem',
          marginTop: '1.5rem',
        }}
      >
        <ChartErrorBoundary chartName="자산 곡선">
          <div>
            <h4 style={{ marginBottom: '0.5rem' }}>자산 곡선</h4>
            <EquityChart equityCurve={chartData.equity} />
          </div>
        </ChartErrorBoundary>
        <ChartErrorBoundary chartName="드로우다운 곡선">
          <div>
            <DrawdownChart equityCurve={chartData.equity} />
          </div>
        </ChartErrorBoundary>
      </div>
      {chartData.candles.length > 0 && (
        <ChartErrorBoundary chartName="캔들차트">
          <div style={{ marginTop: '1.5rem' }}>
            <BacktestCandleChart
              candles={chartData.candles}
              markers={chartData.markers}
              height={360}
              marketContext={result.marketContext ?? undefined}
            />
          </div>
        </ChartErrorBoundary>
      )}
    </>
  );
}

const MAX_TRADE_LOGS_RENDER = 400;

export function BacktestPage() {
  const { presets, addPreset, loadPreset } = useParamPreset();
  const [strategies, setStrategies] = useState<{ id: string; name: string }[]>([]);
  const [strategyId, setStrategyId] = useState<string>('');
  const [initialCapital, setInitialCapital] = useState(10_000_000);
  const [leverage, setLeverage] = useState(1);
  const [interval, setInterval] = useState<BacktestInterval>('1d');
  const today = formatDate(new Date());
  const thirtyDaysAgo = formatDate(new Date(Date.now() - 30 * 24 * 60 * 60 * 1000));
  const [startDate, setStartDate] = useState(thirtyDaysAgo);
  const [endDate, setEndDate] = useState(today);
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<BacktestResponseDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showAllTradeLogs, setShowAllTradeLogs] = useState(false);
  const [selectedBuilderStrategy, setSelectedBuilderStrategy] = useState<UserStrategyDefinition | null>(null);

  useEffect(() => {
    api.getUserStrategies().then((list) => {
      const mapped = list.map((s) => ({ id: s.id, name: s.name }));
      setStrategies(mapped);
      if (mapped.length > 0 && !strategyId) {
        setStrategyId(mapped[0].id);
      }
    }).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const builderUniverse = selectedBuilderStrategy?.universe ?? null;

  useEffect(() => {
    if (!strategyId) {
      setSelectedBuilderStrategy(null);
      return;
    }
    api.getUserStrategy(strategyId).then(setSelectedBuilderStrategy).catch(() => setSelectedBuilderStrategy(null));
  }, [strategyId]);

  const buildRequest = (): SingleMarketBacktestRequestDto => {
    const { selectedSectors, selectedIndustries } = extractUniverseSelections(builderUniverse);
    return {
      strategy: { strategyType: 'BUILDER', params: { strategyId } },
      config: { initialCapital, feeRate: 0.001, slippageRate: 0.0005, leverage },
      interval,
      startDate,
      endDate,
      selectedSectors,
      selectedIndustries,
    };
  };

  const canRun = (): boolean => {
    if (!strategyId) return false;
    const { selectedSectors, selectedIndustries, selectedSymbols } = extractUniverseSelections(builderUniverse);
    if (selectedSectors.length === 0 && selectedIndustries.length === 0 && selectedSymbols.length === 0) return false;
    if (!startDate || !endDate) return false;
    const s = new Date(startDate);
    const e = new Date(endDate);
    if (s > e || e > new Date()) return false;
    return true;
  };

  const validationError = (): string | null => {
    if (!strategyId) return '전략을 선택해 주세요.';
    const { selectedSectors, selectedIndustries, selectedSymbols } = extractUniverseSelections(builderUniverse);
    if (selectedSectors.length === 0 && selectedIndustries.length === 0 && selectedSymbols.length === 0) {
      return '선택된 전략에 섹터/산업/종목이 비어 있습니다. Strategy Builder에서 유니버스를 설정해 주세요.';
    }
    if (!startDate) return '시작일을 입력해 주세요.';
    if (!endDate) return '종료일을 입력해 주세요.';
    const s = new Date(startDate);
    const e = new Date(endDate);
    if (s > e) return '시작일이 종료일보다 늦습니다.';
    if (e > new Date()) return '종료일은 오늘 이후로 설정할 수 없습니다.';
    return null;
  };

  const handleStartDateChange = (v: string) => {
    setStartDate(v);
    if (v && endDate && new Date(v) > new Date(endDate)) setEndDate(v);
  };

  const handleEndDateChange = (v: string) => {
    const d = new Date(v);
    if (d > new Date()) setEndDate(today);
    else setEndDate(v);
  };

  const run = async () => {
    setLoading(true);
    setError(null);
    setResult(null);
    setShowAllTradeLogs(false);
    try {
      const payload = buildRequest();
      if (import.meta.env.DEV) {
        console.log('[Backtest] payload', payload);
      }
      const res = await api.runBacktest(payload);
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류 발생');
    } finally {
      setLoading(false);
    }
  };

  const downloadReport = async () => {
    if (!result) return;
    try {
      const text = await api.generateReport(result, []);
      const blob = new Blob([text], { type: 'text/plain;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'backtest_report.txt';
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(e instanceof Error ? e.message : '리포트 생성 실패');
    }
  };

  return (
    <div className="card">
      <h2>단일 전략 백테스트</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        Strategy Builder에서 만든 전략을 선택해 백테스트를 실행합니다. 종목/Virtual ETF는 전략에 저장된 유니버스가 자동 사용됩니다.
      </p>

      <div style={{ marginBottom: '1rem', padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
        <h4 style={{ margin: '0 0 0.75rem 0', fontSize: '0.95rem' }}>백테스트 기간 설정</h4>
        <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>봉 타입</label>
            <select value={interval} onChange={(e) => setInterval(e.target.value as BacktestInterval)} style={{ width: '100%' }}>
              {INTERVAL_OPTIONS.map((o) => (
                <option key={o.value} value={o.value}>{o.label}</option>
              ))}
            </select>
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>시작일</label>
            <input type="date" value={startDate} onChange={(e) => handleStartDateChange(e.target.value)} style={{ width: '100%' }} />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>종료일</label>
            <input type="date" value={endDate} onChange={(e) => handleEndDateChange(e.target.value)} max={today} style={{ width: '100%' }} />
          </div>
          <div style={{ display: 'flex', alignItems: 'flex-end', gap: 4, flexWrap: 'wrap' }}>
            {[
              { months: 1, label: '1개월' },
              { months: 3, label: '3개월' },
              { months: 6, label: '6개월' },
              { months: 12, label: '1년' },
            ].map(({ months, label }) => (
              <button key={months} type="button" onClick={() => { const r = quickDateRange(months); handleStartDateChange(r.start); setEndDate(r.end); }} style={{ background: 'var(--surface-hover)', padding: '6px 10px', fontSize: '0.85rem' }}>{label}</button>
            ))}
          </div>
        </div>
        {(interval === '1m' || interval === '5m') && (
          <div style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: 'var(--text-muted)' }}>
            {interval === '1m' ? '1분봉은 조회 가능 기간이 제한될 수 있습니다.' : '5분봉은 긴 기간 시 제한될 수 있습니다.'}
          </div>
        )}
        <div style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: 'var(--text-muted)' }}>
          전략 생성 화면에서 저장한 유니버스·기업가치 조건으로 대상 종목이 결정됩니다.
        </div>
      </div>

      {selectedBuilderStrategy && (
        <div style={{ marginBottom: '1rem', padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, border: '1px solid var(--border)' }}>
          <h4 style={{ margin: '0 0 0.5rem 0', fontSize: '0.95rem' }}>선택 전략 요약</h4>
          <div style={{ display: 'grid', gap: '0.5rem', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', fontSize: '0.85rem' }}>
            <div>
              <strong>유니버스</strong>: {summarizeUniverse(selectedBuilderStrategy.universe).text}
            </div>
            <div>
              <strong>기업가치</strong>: {selectedBuilderStrategy.valuationStrategyGroups?.length
                ? `${selectedBuilderStrategy.valuationStrategyGroups.length}개 그룹 (그룹 간 OR)`
                : selectedBuilderStrategy.valuationFilters?.length
                  ? `${selectedBuilderStrategy.valuationFilters.length}개 조건 (${selectedBuilderStrategy.valuationCombine ?? 'AND'})`
                  : '없음'}
            </div>
            <div>
              <strong>리스크</strong>: 손절 {selectedBuilderStrategy.stopLossPct ?? 0}% / 익절 {selectedBuilderStrategy.takeProfitPct ?? 0}% / 트레일링스탑 {selectedBuilderStrategy.trailingStopPct ?? 0}%
            </div>
            {(selectedBuilderStrategy.entryRuleGroups?.length || selectedBuilderStrategy.exitRuleGroups?.length) ? (
              <div>
                <strong>Rules</strong>: Entry 그룹 {selectedBuilderStrategy.entryRuleGroups?.length ?? 0}개 / Exit 그룹 {selectedBuilderStrategy.exitRuleGroups?.length ?? 0}개
              </div>
            ) : null}
          </div>
        </div>
      )}

      <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))' }}>
        <div style={{ gridColumn: '1 / -1' }}>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>전략</label>
          <div style={{ display: 'flex', gap: 4, alignItems: 'center', flexWrap: 'wrap' }}>
            <select value={strategyId} onChange={(e) => setStrategyId(e.target.value)} style={{ minWidth: 240 }}>
              {strategies.length === 0 && <option value="">(등록된 전략 없음)</option>}
              {strategies.map((s) => (
                <option key={s.id} value={s.id}>{s.name}</option>
              ))}
            </select>
            {presets.length > 0 && (
              <select
                style={{ minWidth: 120 }}
                onChange={(e) => {
                  const id = e.target.value;
                  if (!id) return;
                  const p = loadPreset(id);
                  if (p && p.params && typeof p.params === 'object' && 'strategyId' in p.params) {
                    setStrategyId(String(p.params.strategyId));
                    if (p.config?.initialCapital) setInitialCapital(p.config.initialCapital);
                  }
                  e.target.value = '';
                }}
              >
                <option value="">파라미터 불러오기</option>
                {presets.map((p) => (
                  <option key={p.id} value={p.id}>{p.name}</option>
                ))}
              </select>
            )}
          </div>
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>초기자본</label>
          <input type="number" value={initialCapital} onChange={(e) => setInitialCapital(Number(e.target.value))} step={100000} />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>레버리지</label>
          <input type="number" value={leverage} onChange={(e) => setLeverage(Number(e.target.value))} min={0.1} max={10} step={0.1} />
        </div>
      </div>
      <div style={{ marginTop: '1rem', display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
        {validationError() && <span style={{ color: 'var(--error)', fontSize: '0.9rem' }}>{validationError()}</span>}
        <button
          onClick={run}
          disabled={loading || !canRun()}
          style={{ background: 'var(--accent)', color: 'white' }}
        >
          {loading ? '실행 중...' : '실행'}
        </button>
        <button
          onClick={() => {
            const name = prompt('프리셋 이름');
            if (name) {
              addPreset({
                name,
                strategyType: 'BUILDER',
                params: { strategyId },
                config: { initialCapital, feeRate: 0.001, slippageRate: 0.0005, leverage },
              });
            }
          }}
          style={{ background: 'var(--surface-hover)' }}
        >
          파라미터 저장
        </button>
      </div>
      {error && <div style={{ marginTop: '1rem', color: 'var(--error)' }}>{error}</div>}
      {result && (
        <ChartErrorBoundary chartName="결과" fullPage>
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <div style={{ display: 'flex', gap: '0.5rem', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' }}>
            <h3 style={{ margin: 0 }}>{result.strategyName}</h3>
            <div style={{ display: 'flex', gap: '0.5rem' }} className="no-print">
              <button onClick={() => window.print()} style={{ background: 'var(--surface-hover)' }}>🖨️ PDF / 인쇄</button>
              <button onClick={downloadReport} style={{ background: 'var(--surface-hover)' }}>리포트 다운로드</button>
            </div>
          </div>
          {(result.marketContext || result.appliedOptions || result.validationSummary || result.virtualEtfSummary) && (
            <div style={{ marginBottom: '1rem', padding: '0.75rem', background: 'var(--surface-hover)', borderRadius: 8, fontSize: '0.9rem' }}>
              <div style={{ marginBottom: 8, padding: '8px 0', borderBottom: '1px solid var(--border)' }}>
                <strong>Execution</strong>
                <div style={{ marginTop: 4 }}>
                  Instrument: {result.virtualEtfSummary ? 'SYNTHETIC_VIRTUAL_ETF' : 'SINGLE_SYMBOL'}
                </div>
              </div>
              {result.virtualEtfSummary && (
                <div style={{ marginBottom: 8, padding: '8px 0', borderBottom: '1px solid var(--border)' }}>
                  <strong>Virtual ETF 요약</strong>
                  <div style={{ marginTop: 4 }}>
                    SourceType: {result.virtualEtfSummary.sourceType}
                  </div>
                  <div style={{ marginTop: 4 }}>Virtual ETF: enabled · 기준가 {result.virtualEtfSummary.basePrice} · {result.virtualEtfSummary.weighting === 'EQUAL' ? '동일가중' : result.virtualEtfSummary.weighting}</div>
                  {result.virtualEtfSummary.selectionSummary && (
                    <div style={{ marginTop: 4, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                      Selection: {result.virtualEtfSummary.selectionSummary}
                    </div>
                  )}
                  <div style={{ marginTop: 4, fontSize: '0.85rem' }}>
                    Constituents: {result.virtualEtfSummary.constituents?.join(', ') ?? '-'}
                  </div>
                  {(result.virtualEtfSummary.selectionBreakdown ?? []).some((b) => (b.warnings ?? []).length > 0) && (
                    <div style={{ marginTop: 6, fontSize: '0.85rem' }}>
                      {(result.virtualEtfSummary.selectionBreakdown ?? [])
                        .flatMap((b) => b.warnings ?? [])
                        .slice(0, 8)
                        .map((w, idx) => (
                          <div key={idx} style={{ color: 'var(--warning, #856404)' }}>⚠️ {w}</div>
                        ))}
                    </div>
                  )}
                </div>
              )}
              {result.marketContext && (
                <div style={{ marginBottom: 8, padding: '8px 0', borderBottom: '1px solid var(--border)' }}>
                  <strong>백테스트 조건 (데이터 정합성)</strong>
                  {(result.marketContext.priceMode === 'synthetic' || result.marketContext.dataSource?.includes('sample')) && (
                    <div style={{ marginTop: 4, padding: 6, background: 'rgba(255,193,7,0.15)', borderRadius: 4, fontSize: '0.85rem' }}>
                      ⚠️ 합성(synthetic) 데이터 사용 중 — 실제 시장 가격이 아닙니다.
                    </div>
                  )}
                  {result.marketContext.priceMode === 'composite-from-real' && (
                    <div style={{ marginTop: 4, padding: 6, background: 'rgba(13,110,253,0.10)', borderRadius: 4, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                      ℹ️ Virtual ETF (실제 시장 데이터로부터 합성) — 구성종목의 실제 가격 평균 수익률 기반.
                    </div>
                  )}
                  <div style={{ marginTop: 4 }}>
                    {result.marketContext.symbol} / {result.marketContext.timeframe} / {result.marketContext.startDate} ~ {result.marketContext.endDate} / {result.marketContext.loadedBarCount.toLocaleString()} bars / {result.marketContext.dataSource}
                    {result.marketContext.priceMode && ` / ${result.marketContext.priceMode}`}
                  </div>
                  {(result.marketContext.actualLoadedStart || result.marketContext.actualLoadedEnd) && (
                    <div style={{ marginTop: 4, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                      Loaded: {result.marketContext.actualLoadedStart ?? '-'} ~ {result.marketContext.actualLoadedEnd ?? '-'}
                    </div>
                  )}
                  {result.marketContext.lastCandleClose != null && (
                    <div style={{ marginTop: 4, fontSize: '0.85rem' }}>
                      Last Candle Close: {result.marketContext.lastCandleClose.toFixed(2)}
                    </div>
                  )}
                </div>
              )}
              <strong>적용 옵션</strong>
              {result.appliedOptions && (
                <div style={{ marginTop: 4 }}>
                  {result.appliedOptions.async && ' 비동기'}
                  {result.appliedOptions.eventDriven && ' · 이벤트 기반'}
                  {result.appliedOptions.debugLog && ' · 디버그 로그'}
                  {result.appliedOptions.risk && ' · 리스크 관리'}
                  {result.appliedOptions.regime && ' · 레짐 필터'}
                  {result.appliedOptions.dataSource && ` · 데이터: ${result.appliedOptions.dataSource}`}
                </div>
              )}
              {result.validationSummary && (
                <div style={{ marginTop: 4 }}>검증: {result.validationSummary.message}</div>
              )}
              {result.debugSummary && result.debugSummary.totalEntries > 0 && (
                <div style={{ marginTop: 4 }}>디버그 로그: {result.debugSummary.totalEntries}건</div>
              )}
            </div>
          )}
          <MetricsCard result={result} />
          {result.extendedMetrics && (
            <div style={{ marginTop: '1rem' }}>
              <h4 style={{ marginBottom: '0.5rem' }}>확장 지표</h4>
              <ExtendedMetricsCard extended={result.extendedMetrics} />
            </div>
          )}
          <BacktestChartsSection result={result} />
          {result.extendedMetrics?.monthlyReturns && Object.keys(result.extendedMetrics.monthlyReturns).length > 0 && (
            <div style={{ marginTop: '1.5rem' }}>
              <div className="card">
                <MonthlyReturnHeatmap monthlyReturns={result.extendedMetrics.monthlyReturns} />
              </div>
            </div>
          )}
          {result.tradeLogs && result.tradeLogs.length > 0 && (
            <div style={{ marginTop: '1.5rem' }} className="card">
              <MaeMfeAnalysis tradeLogs={result.tradeLogs} />
            </div>
          )}
          {result.tradeLogs && result.tradeLogs.length > 0 && (
            <div style={{ marginTop: '1.5rem' }} className="card">
              <MonteCarloPanel
                tradeLogs={result.tradeLogs}
                actualReturn={result.totalReturn}
                actualMdd={result.maxDrawdown}
              />
            </div>
          )}
          {((result.equityCurvePoints && result.equityCurvePoints.length > 1) ||
            (result.tradeLogs && result.tradeLogs.length > 0)) && (
            <div style={{ marginTop: '1.5rem' }} className="card">
              <SeasonalityPanel
                equityCurvePoints={result.equityCurvePoints}
                tradeLogs={result.tradeLogs}
              />
            </div>
          )}
          {result.trades && result.trades.length > 0 && (
            <div style={{ marginTop: '1.5rem' }} className="card">
              <TradeTable trades={result.trades} />
            </div>
          )}
          {result.tradeLogs && result.tradeLogs.length > 0 && (
            <div style={{ marginTop: '1.5rem' }} className="card">
              <h4 style={{ margin: '0 0 0.75rem 0' }}>상세 거래 로그 (청산 사유, MFE/MAE)</h4>
              <div style={{ overflowX: 'auto' }}>
                <table style={{ width: '100%', fontSize: '0.85rem', borderCollapse: 'collapse' }}>
                  <thead>
                    <tr style={{ borderBottom: '1px solid var(--border)' }}>
                      <th style={{ textAlign: 'left', padding: '6px 8px' }}>#</th>
                      <th style={{ textAlign: 'left', padding: '6px 8px' }}>진입</th>
                      <th style={{ textAlign: 'left', padding: '6px 8px' }}>청산</th>
                      <th style={{ textAlign: 'right', padding: '6px 8px' }}>수익률 %</th>
                      <th style={{ textAlign: 'right', padding: '6px 8px' }}>bars</th>
                      <th style={{ textAlign: 'right', padding: '6px 8px' }}>MFE %</th>
                      <th style={{ textAlign: 'right', padding: '6px 8px' }}>MAE %</th>
                      <th style={{ textAlign: 'left', padding: '6px 8px' }}>청산 사유</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(result.tradeLogs.length > MAX_TRADE_LOGS_RENDER && !showAllTradeLogs
                      ? result.tradeLogs.slice(0, MAX_TRADE_LOGS_RENDER)
                      : result.tradeLogs
                    ).map((t, i) => (
                      <tr key={t.tradeId || i} style={{ borderBottom: '1px solid var(--border)' }}>
                        <td style={{ padding: '6px 8px' }}>{i + 1}</td>
                        <td style={{ padding: '6px 8px' }}>{t.entryTime}</td>
                        <td style={{ padding: '6px 8px' }}>{t.exitTime}</td>
                        <td style={{ textAlign: 'right', padding: '6px 8px', color: t.netPnl >= 0 ? 'var(--success)' : 'var(--error)' }}>{t.returnPercent.toFixed(2)}%</td>
                        <td style={{ textAlign: 'right', padding: '6px 8px' }}>{t.barsHeld}</td>
                        <td style={{ textAlign: 'right', padding: '6px 8px' }}>{t.mfePercent != null ? t.mfePercent.toFixed(2) : '-'}</td>
                        <td style={{ textAlign: 'right', padding: '6px 8px' }}>{t.maePercent != null ? t.maePercent.toFixed(2) : '-'}</td>
                        <td style={{ padding: '6px 8px' }}>{t.exitReason}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {result.tradeLogs.length > MAX_TRADE_LOGS_RENDER && !showAllTradeLogs && (
                <div style={{ marginTop: 8, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                  표시 제한: {MAX_TRADE_LOGS_RENDER}건만 렌더링합니다.
                  <button
                    type="button"
                    onClick={() => setShowAllTradeLogs(true)}
                    style={{ marginLeft: 8, padding: '2px 8px', background: 'var(--surface-hover)' }}
                  >
                    전체 보기
                  </button>
                </div>
              )}
            </div>
          )}
          {result.diagnostics && (
            <div style={{ marginTop: '1rem', padding: '0.75rem', background: 'var(--surface-hover)', borderRadius: 8, fontSize: '0.85rem' }}>
              <strong>진단</strong>
              {(result.diagnostics.initialCapital != null || result.diagnostics.positionSizingMode != null) && (
                <div style={{ marginTop: 8, padding: '8px 0', borderBottom: '1px solid var(--border, #eee)' }}>
                  <strong>자본/사이징 요약</strong>
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))', gap: '0.5rem', marginTop: 4 }}>
                    {result.diagnostics.initialCapital != null && <div>초기 자본: <strong>{result.diagnostics.initialCapital.toLocaleString()}</strong></div>}
                    {result.diagnostics.positionSizingMode != null && <div>사이징 모드: <strong>{result.diagnostics.positionSizingMode}</strong></div>}
                    {result.diagnostics.positionSizeValue != null && <div>사이즈 값: <strong>{result.diagnostics.positionSizeValue}</strong></div>}
                    <div>진입 체결: <strong>{result.diagnostics.signalCountEntry ?? 0}</strong></div>
                    <div>자본/사이징 스킵: <strong>{result.diagnostics.skippedSignalsByCapital ?? 0}</strong></div>
                  </div>
                </div>
              )}
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))', gap: '0.5rem', marginTop: 8 }}>
                <div>진입 신호(원시): <strong>{result.diagnostics.rawEntrySignalCount ?? 0}</strong></div>
                <div>청산 신호(원시): <strong>{result.diagnostics.rawExitSignalCount ?? 0}</strong></div>
                <div>진입 체결: <strong>{result.diagnostics.signalCountEntry ?? 0}</strong></div>
                <div>청산 체결: <strong>{result.diagnostics.signalCountExit ?? 0}</strong></div>
                <div>warmup 스킵: {result.diagnostics.skippedSignalsByWarmup ?? 0}</div>
                <div>자본/사이징 스킵: {result.diagnostics.skippedSignalsByCapital ?? 0}</div>
              </div>
              <div style={{ marginTop: 8 }}>{result.diagnostics.fillPolicy}</div>
              <div style={{ marginTop: 2 }}>{result.diagnostics.intrabarConflictPolicy}</div>
              {result.diagnostics.warnings?.length ? (
                <div style={{
                  marginTop: 8,
                  padding: 8,
                  background: 'var(--surface-hover)',
                  border: '1px solid var(--border)',
                  borderLeft: '3px solid #d29922',
                  borderRadius: 6,
                  color: 'inherit',
                }}>
                  <strong style={{ color: '#d29922' }}>⚠️ 경고</strong>
                  <ul style={{ margin: '4px 0 0 0', paddingLeft: '1.2rem' }}>
                    {result.diagnostics.warnings.map((w, i) => <li key={i}>{w}</li>)}
                  </ul>
                </div>
              ) : null}
              {result.diagnostics.recentRejectedEntries && result.diagnostics.recentRejectedEntries.length > 0 && (
                <div style={{ marginTop: 12 }}>
                  <strong>거부된 진입 (최근 {result.diagnostics.recentRejectedEntries.length}건)</strong>
                  <div style={{ overflowX: 'auto', marginTop: 6 }}>
                    <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.8rem' }}>
                      <thead>
                        <tr style={{ borderBottom: '1px solid var(--border)' }}>
                          <th style={{ textAlign: 'left', padding: '6px 8px' }}>시간</th>
                          <th style={{ textAlign: 'right', padding: '6px 8px' }}>가격</th>
                          <th style={{ textAlign: 'right', padding: '6px 8px' }}>가용자본</th>
                          <th style={{ textAlign: 'right', padding: '6px 8px' }}>계산수량</th>
                          <th style={{ textAlign: 'right', padding: '6px 8px' }}>예상총비용</th>
                          <th style={{ textAlign: 'left', padding: '6px 8px' }}>거부 사유</th>
                          <th style={{ textAlign: 'left', padding: '6px 8px' }}>설명</th>
                        </tr>
                      </thead>
                      <tbody>
                        {result.diagnostics.recentRejectedEntries.map((r, i) => (
                          <tr key={i} style={{ borderBottom: '1px solid var(--border, #eee)' }}>
                            <td style={{ padding: '6px 8px' }}>{r.timestamp ?? '-'}</td>
                            <td style={{ textAlign: 'right', padding: '6px 8px' }}>{r.rawFillPrice.toFixed(2)}</td>
                            <td style={{ textAlign: 'right', padding: '6px 8px' }}>{r.availableCash.toLocaleString()}</td>
                            <td style={{ textAlign: 'right', padding: '6px 8px' }}>{r.calculatedQuantity}</td>
                            <td style={{ textAlign: 'right', padding: '6px 8px' }}>{r.estimatedTotalCost.toLocaleString(undefined, { maximumFractionDigits: 0 })}</td>
                            <td style={{ padding: '6px 8px' }}>{r.rejectedReason}</td>
                            <td style={{ padding: '6px 8px', maxWidth: 200 }} title={r.explanation ?? ''}>{r.explanation ?? '-'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              )}
            </div>
          )}
          {result.equityCurve && result.equityCurve.length > 0 && (
            <BenchmarkCompareSection result={result} />
          )}
        </div>
        </ChartErrorBoundary>
      )}
    </div>
  );
}
