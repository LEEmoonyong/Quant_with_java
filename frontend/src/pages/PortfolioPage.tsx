import { useCallback, useEffect, useRef, useState } from 'react';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend,
  PieChart, Pie, Cell,
} from 'recharts';
import { api } from '../api';
import type { SymbolInfo } from '../types';
import {
  usePortfolioStore, newEmptyPortfolio,
  type AssetLot, type CashLot, type UserPortfolio,
} from '../hooks/usePortfolioStore';
import {
  CURRENCY_PRESETS, ALTERNATIVE_PRESETS, BOND_PRESETS,
  type CurrencyCode, type AlternativeKind, type BondPreset,
} from '../hooks/modelCatalogs';

type Category = 'EQUITY' | 'BOND' | 'ALTERNATIVE' | 'CASH';

const CATEGORY_LABEL: Record<Category, string> = {
  EQUITY: '주식',
  BOND: '채권',
  ALTERNATIVE: '대체자산',
  CASH: '현금',
};

const CATEGORY_COLOR: Record<Category, string> = {
  EQUITY: '#3b82f6',
  BOND: '#22c55e',
  ALTERNATIVE: '#fbbf24',
  CASH: '#94a3b8',
};

interface LotEvaluation {
  lot: AssetLot;
  // 거래 통화 기준
  currentPrice: number;
  currentValueNative: number;
  costBasisNative: number;
  // KRW 환산 (총계·손익 계산에 사용)
  currentValueKrw: number;
  costBasisKrw: number;
  pnlKrw: number;
  returnPctKrw: number;
  // 적용된 환율
  fxNow: number;       // 최신 환율 (currency → KRW)
  fxBuy: number;       // 매수일 환율 (currency → KRW)
  holdingDays: number;
  hasMarketData: boolean;
  asOfDate: string | null;
}

function fxKey(currency: CurrencyCode, date: string) {
  return `${currency}|${date}`;
}

/**
 * 티커(및 거래소)로부터 거래 통화 자동 추정.
 * - .KS / .KQ → KRW, .T → JPY, .SS/.SZ → CNY, .L → GBP, .PA/.DE/.AS → EUR
 * - 6자리 숫자 티커 → KRW (한국 종목)
 * - 거래소 힌트 (KOSPI/KOSDAQ/KRX/TOKYO 등)
 * - 기본값 USD
 */
function currencyForSymbol(symbol: string, exchange?: string): CurrencyCode {
  const s = (symbol || '').toUpperCase();
  if (s.endsWith('.KS') || s.endsWith('.KQ')) return 'KRW';
  if (s.endsWith('.T')) return 'JPY';
  if (s.endsWith('.SS') || s.endsWith('.SZ')) return 'CNY';
  if (s.endsWith('.L')) return 'GBP';
  if (s.endsWith('.PA') || s.endsWith('.DE') || s.endsWith('.AS') || s.endsWith('.MI')) return 'EUR';
  if (/^\d{6}$/.test(s)) return 'KRW';
  if (exchange) {
    const e = exchange.toUpperCase();
    if (e.includes('KRX') || e.includes('KOSPI') || e.includes('KOSDAQ') || e.includes('KOREA')) return 'KRW';
    if (e.includes('TOKYO') || e.includes('JAPAN') || e.includes('JPX')) return 'JPY';
    if (e.includes('LONDON') || e.includes('LSE')) return 'GBP';
    if (e.includes('FRANKFURT') || e.includes('PARIS') || e.includes('XETRA') || e.includes('EURO')) return 'EUR';
    if (e.includes('SHANGHAI') || e.includes('SHENZHEN') || e.includes('HKEX') || e.includes('HONG')) return 'CNY';
  }
  return 'USD';
}

function currencyUnit(c: CurrencyCode): string {
  return c === 'KRW' ? '원' : ` ${c}`;
}

export function PortfolioPage() {
  const { portfolios, activePortfolio, loaded, upsert, remove, selectActive } = usePortfolioStore();
  const [quotes, setQuotes] = useState<Record<string, { close: number; date: string | null }>>({});
  const [fxLatest, setFxLatest] = useState<Partial<Record<CurrencyCode, number>>>({});
  const [fxAtDate, setFxAtDate] = useState<Record<string, number>>({}); // key: `${currency}|${date}`
  const [loadingPrices, setLoadingPrices] = useState(false);
  const [priceError, setPriceError] = useState<string | null>(null);
  const [historyData, setHistoryData] = useState<Array<Record<string, number | string>>>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);

  // 포트폴리오 내용 변경을 감지하는 fingerprint (lot 수정/추가/삭제, 현금 변경 모두 반응)
  const portfolioFingerprint = activePortfolio
    ? activePortfolio.id + '|' +
      activePortfolio.lots.map((l) => `${l.id}:${l.symbol}:${l.buyDate}:${l.buyPrice}:${l.quantity}:${l.currency}:${l.manualCurrentValue ?? ''}`).join(',') + '|' +
      activePortfolio.cashLots.map((c) => `${c.id}:${c.currency}:${c.amount}`).join(',')
    : '';

  useEffect(() => {
    if (!activePortfolio) return;
    void refreshPrices(activePortfolio);
    void rebuildHistory(activePortfolio);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [portfolioFingerprint]);

  async function refreshPrices(p: UserPortfolio) {
    setLoadingPrices(true);
    setPriceError(null);
    try {
      // 1) 사용 통화 수집
      const currencies = new Set<CurrencyCode>();
      for (const l of p.lots) currencies.add(l.currency);
      for (const c of p.cashLots) currencies.add(c.currency);
      currencies.delete('KRW');

      // 2) 최신 환율 + 매수일 환율 병렬 조회
      const fxLatestNext: Partial<Record<CurrencyCode, number>> = { KRW: 1 };
      const fxAtDateNext: Record<string, number> = {};

      const latestFxQueries = Array.from(currencies).map(async (ccy) => {
        const preset = CURRENCY_PRESETS.find((c) => c.code === ccy);
        if (!preset?.fxSymbolToKrw) return;
        try {
          const q = await api.getLatestQuote(preset.fxSymbolToKrw);
          if (q.close > 0) fxLatestNext[ccy] = q.close;
        } catch { /* ignore */ }
      });

      const buyDateFxKeys = new Set<string>();
      const buyDateFxQueries: Promise<void>[] = [];
      for (const l of p.lots) {
        if (l.currency === 'KRW') continue;
        const key = fxKey(l.currency, l.buyDate);
        if (buyDateFxKeys.has(key)) continue;
        buyDateFxKeys.add(key);
        const preset = CURRENCY_PRESETS.find((c) => c.code === l.currency);
        if (!preset?.fxSymbolToKrw) continue;
        buyDateFxQueries.push((async () => {
          try {
            const r = await api.getPriceAt(preset.fxSymbolToKrw!, l.buyDate);
            if (r.close > 0) fxAtDateNext[key] = r.close;
          } catch { /* ignore */ }
        })());
      }

      // 3) 종목 최신가 병렬 조회
      const symbols = Array.from(new Set(
        p.lots.filter((l) => l.symbol && l.altKind !== 'REAL_ESTATE').map((l) => l.symbol)
      ));
      const quotesNext: Record<string, { close: number; date: string | null }> = {};
      const quoteQueries = symbols.map(async (s) => {
        try {
          const q = await api.getLatestQuote(s);
          quotesNext[s] = { close: q.close, date: q.date };
        } catch {
          quotesNext[s] = { close: 0, date: null };
        }
      });

      await Promise.all([...latestFxQueries, ...buyDateFxQueries, ...quoteQueries]);

      setFxLatest(fxLatestNext);
      setFxAtDate(fxAtDateNext);
      setQuotes(quotesNext);
    } catch (e) {
      setPriceError(e instanceof Error ? e.message : '가격 조회 실패');
    } finally {
      setLoadingPrices(false);
    }
  }

  async function rebuildHistory(p: UserPortfolio) {
    setHistoryError(null);
    if (p.lots.length === 0 && p.cashLots.length === 0) { setHistoryData([]); return; }
    setHistoryLoading(true);
    try {
      // 1) 시간 범위 결정 (lot의 최초 매수일 ~ 오늘. lot이 없으면 30일 전 ~ 오늘)
      const buyDates = p.lots.map((l) => l.buyDate).filter((d) => d).sort();
      const todayStr = new Date().toISOString().slice(0, 10);
      const earliest = buyDates[0] ?? new Date(Date.now() - 30 * 86400000).toISOString().slice(0, 10);
      const end = todayStr;

      // 2) 시장가 종목 가격 이력 병렬 조회
      const marketLots = p.lots.filter((l) => l.symbol && l.altKind !== 'REAL_ESTATE');
      const symbols = Array.from(new Set(marketLots.map((l) => l.symbol)));
      let fetchFailures = 0;
      const histories = await Promise.all(symbols.map(async (sym) => {
        try {
          const h = await api.getQuoteHistory(sym, earliest, end);
          if (h.length === 0) fetchFailures++;
          return [sym, h] as const;
        } catch {
          fetchFailures++;
          return [sym, []] as const;
        }
      }));
      const histMap: Record<string, Map<string, number>> = {};
      const marketDates = new Set<string>();
      for (const [sym, h] of histories) {
        const m = new Map<string, number>();
        for (const pt of h) { m.set(pt.date, pt.close); marketDates.add(pt.date); }
        histMap[sym] = m;
      }

      // 3) 환율 이력 (KRW 외 통화)
      const currencies = new Set<CurrencyCode>();
      for (const l of p.lots) if (l.currency !== 'KRW') currencies.add(l.currency);
      for (const c of p.cashLots) if (c.currency !== 'KRW') currencies.add(c.currency);
      const fxHistories = await Promise.all(Array.from(currencies).map(async (ccy) => {
        const preset = CURRENCY_PRESETS.find((c) => c.code === ccy);
        if (!preset?.fxSymbolToKrw) return [ccy, new Map<string, number>()] as const;
        try {
          const h = await api.getQuoteHistory(preset.fxSymbolToKrw, earliest, end);
          const m = new Map<string, number>();
          for (const pt of h) { m.set(pt.date, pt.close); marketDates.add(pt.date); }
          return [ccy, m] as const;
        } catch {
          return [ccy, new Map<string, number>()] as const;
        }
      }));
      const fxHistMap = new Map<CurrencyCode, Map<string, number>>(fxHistories);

      // 4) 날짜 스켈레톤 결정
      // - 시장 데이터가 있으면 시장 영업일 기준
      // - 없으면 [earliest, today] 사이의 영업일을 직접 생성 (월~금)
      let sortedDates: string[];
      if (marketDates.size > 0) {
        sortedDates = Array.from(marketDates).filter((d) => d >= earliest && d <= end).sort();
      } else {
        sortedDates = [];
        const startMs = Date.parse(earliest);
        const endMs = Date.parse(end);
        if (Number.isFinite(startMs) && Number.isFinite(endMs) && startMs <= endMs) {
          for (let t = startMs; t <= endMs; t += 86400000) {
            const dt = new Date(t);
            const dow = dt.getUTCDay();
            if (dow === 0 || dow === 6) continue;
            sortedDates.push(dt.toISOString().slice(0, 10));
          }
        }
      }
      // 시장 데이터가 한 종목도 안 들어왔는데 시장가 lot이 있으면 경고만 표시 (차트는 매수가 기준으로 그려짐)
      if (symbols.length > 0 && fetchFailures === symbols.length) {
        setHistoryError('일부 종목의 가격 이력을 가져오지 못해 매수가 기준으로 표시됩니다.');
      }

      if (sortedDates.length === 0) {
        setHistoryData([]);
        return;
      }

      // 5) 헬퍼: 해당 날짜 또는 그 이전 가장 가까운 값
      const lookupOrPrev = (m: Map<string, number> | undefined, dateIdx: number, fallback: number) => {
        if (!m || m.size === 0) return fallback;
        const d = sortedDates[dateIdx];
        const v = m.get(d);
        if (v != null) return v;
        for (let i = dateIdx - 1; i >= 0; i--) {
          const c = m.get(sortedDates[i]);
          if (c != null) return c;
        }
        // 그래도 못 찾으면 가장 이른 가용 값
        const firstKey = Array.from(m.keys()).sort()[0];
        const firstVal = firstKey != null ? m.get(firstKey) : undefined;
        return firstVal ?? fallback;
      };

      // 6) 일자별 KRW 환산 평가액 계산
      const rows: Array<Record<string, number | string>> = [];
      for (let idx = 0; idx < sortedDates.length; idx++) {
        const date = sortedDates[idx];
        let total = 0;
        for (const lot of marketLots) {
          if (lot.buyDate > date) continue;
          const close = lookupOrPrev(histMap[lot.symbol], idx, lot.buyPrice);
          const fx = lot.currency === 'KRW' ? 1 : lookupOrPrev(fxHistMap.get(lot.currency), idx, fxLatest[lot.currency] ?? 1);
          total += close * lot.quantity * fx;
        }
        for (const lot of p.lots) {
          if (lot.altKind !== 'REAL_ESTATE') continue;
          if (lot.buyDate > date) continue;
          total += (lot.manualCurrentValue ?? lot.buyPrice * lot.quantity);
        }
        for (const c of p.cashLots) {
          const fx = c.currency === 'KRW' ? 1 : lookupOrPrev(fxHistMap.get(c.currency), idx, fxLatest[c.currency] ?? 1);
          total += c.amount * fx;
        }
        rows.push({ date, total });
      }
      setHistoryData(rows);
    } catch (e) {
      setHistoryError(e instanceof Error ? e.message : '자산 곡선 생성 실패');
    } finally {
      setHistoryLoading(false);
    }
  }

  if (!loaded || !activePortfolio) {
    return (
      <div className="card">
        <h2>포트폴리오</h2>
        <p style={{ color: 'var(--text-muted)' }}>포트폴리오 로딩 중...</p>
      </div>
    );
  }

  const evaluations: LotEvaluation[] = activePortfolio.lots.map((lot) => {
    const today = new Date();
    const buy = new Date(lot.buyDate);
    const holdingDays = Math.max(0, Math.floor((today.getTime() - buy.getTime()) / 86400000));
    let currentPrice = lot.buyPrice;
    let asOfDate: string | null = null;
    let hasMarketData = false;
    if (lot.altKind === 'REAL_ESTATE') {
      if (lot.manualCurrentValue != null && lot.quantity > 0) {
        currentPrice = lot.manualCurrentValue / lot.quantity;
      }
    } else if (lot.symbol && quotes[lot.symbol] && quotes[lot.symbol].close > 0) {
      currentPrice = quotes[lot.symbol].close;
      asOfDate = quotes[lot.symbol].date;
      hasMarketData = true;
    }
    const currentValueNative = currentPrice * lot.quantity;
    const costBasisNative = lot.buyPrice * lot.quantity;

    const fxNow = lot.currency === 'KRW' ? 1 : (fxLatest[lot.currency] ?? 1);
    // 매수일 환율: 없으면 최신 환율로 폴백 → P&L에서 FX 변동 영향 0 처리
    const fxBuy = lot.currency === 'KRW' ? 1 : (fxAtDate[fxKey(lot.currency, lot.buyDate)] ?? fxNow);

    const currentValueKrw = currentValueNative * fxNow;
    const costBasisKrw = costBasisNative * fxBuy;
    const pnlKrw = currentValueKrw - costBasisKrw;
    const returnPctKrw = costBasisKrw > 0 ? (pnlKrw / costBasisKrw) * 100 : 0;
    return {
      lot, currentPrice, currentValueNative, costBasisNative,
      currentValueKrw, costBasisKrw, pnlKrw, returnPctKrw,
      fxNow, fxBuy, holdingDays, hasMarketData, asOfDate,
    };
  });

  const categoryStats = (cat: Category) => {
    if (cat === 'CASH') {
      const value = activePortfolio.cashLots.reduce((s, c) => {
        const fx = c.currency === 'KRW' ? 1 : (fxLatest[c.currency] ?? 1);
        return s + c.amount * fx;
      }, 0);
      return { value, cost: value, pnl: 0, count: activePortfolio.cashLots.length };
    }
    const evs = evaluations.filter((e) => e.lot.category === cat);
    const value = evs.reduce((s, e) => s + e.currentValueKrw, 0);
    const cost = evs.reduce((s, e) => s + e.costBasisKrw, 0);
    return { value, cost, pnl: value - cost, count: evs.length };
  };

  const stats = {
    EQUITY: categoryStats('EQUITY'),
    BOND: categoryStats('BOND'),
    ALTERNATIVE: categoryStats('ALTERNATIVE'),
    CASH: categoryStats('CASH'),
  };
  const totalValue = stats.EQUITY.value + stats.BOND.value + stats.ALTERNATIVE.value + stats.CASH.value;
  const totalCost = stats.EQUITY.cost + stats.BOND.cost + stats.ALTERNATIVE.cost + stats.CASH.cost;
  const totalPnl = totalValue - totalCost;
  const totalReturnPct = totalCost > 0 ? (totalPnl / totalCost) * 100 : 0;
  const totalLots = stats.EQUITY.count + stats.BOND.count + stats.ALTERNATIVE.count + stats.CASH.count;

  // 파이용 데이터: 카테고리별 평가액 + 내부 종목/통화 상세
  const pieData = (['EQUITY', 'BOND', 'ALTERNATIVE', 'CASH'] as Category[])
    .map((c) => {
      let detail: Array<{ label: string; value: number; pct: number; extra?: string }> = [];
      const catValue = stats[c].value;
      if (c === 'CASH') {
        detail = activePortfolio.cashLots.map((cash) => {
          const fx = cash.currency === 'KRW' ? 1 : (fxLatest[cash.currency] ?? 1);
          const v = cash.amount * fx;
          return {
            label: cash.displayName,
            value: v,
            pct: catValue > 0 ? (v / catValue) * 100 : 0,
            extra: cash.currency !== 'KRW' ? `${cash.amount.toLocaleString('ko-KR', { maximumFractionDigits: 0 })} ${cash.currency}` : undefined,
          };
        });
      } else {
        detail = evaluations
          .filter((e) => e.lot.category === c)
          .map((e) => ({
            label: e.lot.displayName,
            value: e.currentValueKrw,
            pct: catValue > 0 ? (e.currentValueKrw / catValue) * 100 : 0,
            extra: e.lot.currency !== 'KRW'
              ? `${(e.currentPrice * e.lot.quantity).toLocaleString('ko-KR', { maximumFractionDigits: 0 })} ${e.lot.currency}`
              : undefined,
          }));
      }
      detail.sort((a, b) => b.value - a.value);
      return { name: CATEGORY_LABEL[c], value: catValue, color: CATEGORY_COLOR[c], detail };
    })
    .filter((d) => d.value > 0);

  const sortedByReturn = [...evaluations].filter((e) => e.costBasisKrw > 0).sort((a, b) => b.returnPctKrw - a.returnPctKrw);
  const bestPerformer = sortedByReturn[0] ?? null;
  const worstPerformer = sortedByReturn.length > 1 ? sortedByReturn[sortedByReturn.length - 1] : null;

  const handleExportCsv = () => {
    const rows: string[] = ['카테고리,종목,심볼,통화,매수일,매수가(거래통화),수량,현재가(거래통화),매수일환율,최신환율,평가액(KRW),손익(KRW),수익률(%)'];
    for (const e of evaluations) {
      rows.push([
        CATEGORY_LABEL[e.lot.category as Category],
        e.lot.displayName,
        e.lot.symbol || '-',
        e.lot.currency,
        e.lot.buyDate,
        e.lot.buyPrice,
        e.lot.quantity,
        e.currentPrice.toFixed(4),
        e.fxBuy.toFixed(4),
        e.fxNow.toFixed(4),
        e.currentValueKrw.toFixed(0),
        e.pnlKrw.toFixed(0),
        e.returnPctKrw.toFixed(2),
      ].join(','));
    }
    for (const c of activePortfolio.cashLots) {
      const fx = c.currency === 'KRW' ? 1 : (fxLatest[c.currency] ?? 1);
      rows.push(['현금', c.displayName, '-', c.currency, '', '', '', '', '', fx.toFixed(4), (c.amount * fx).toFixed(0), '0', '0'].join(','));
    }
    const blob = new Blob(['﻿' + rows.join('\n')], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${activePortfolio.name}_${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const fmtMoney = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });
  const fmtPrice = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 4 });
  const fmtPct = (v: number) => (v >= 0 ? '+' : '') + v.toFixed(2) + '%';

  const updatePortfolio = (mut: (p: UserPortfolio) => UserPortfolio) => {
    upsert(mut({ ...activePortfolio }));
  };

  return (
    <div className="card">
      {/* 헤더 */}
      <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap', marginBottom: 12 }}>
        <h2 style={{ margin: 0 }}>포트폴리오</h2>
        <select value={activePortfolio.id} onChange={(e) => selectActive(e.target.value)} style={{ minWidth: 180 }}>
          {portfolios.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
        <input type="text" value={activePortfolio.name}
          onChange={(e) => updatePortfolio((p) => ({ ...p, name: e.target.value }))}
          style={{ minWidth: 160 }} placeholder="포트폴리오 이름" />
        <button onClick={() => { const np = newEmptyPortfolio(`내 포트폴리오 ${portfolios.length + 1}`); upsert(np); selectActive(np.id); }}
          style={{ padding: '6px 12px' }}>+ 새 포트폴리오</button>
        {portfolios.length > 1 && (
          <button onClick={() => { if (window.confirm(`'${activePortfolio.name}' 삭제?`)) remove(activePortfolio.id); }}
            style={{ padding: '6px 12px', background: 'var(--surface-hover)' }}>삭제</button>
        )}
        <button onClick={() => activePortfolio && refreshPrices(activePortfolio).then(() => rebuildHistory(activePortfolio))}
          disabled={loadingPrices}
          style={{ padding: '6px 12px', marginLeft: 'auto', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 6 }}>
          {loadingPrices ? '갱신 중...' : '가격 새로고침'}
        </button>
        <button onClick={handleExportCsv} style={{ padding: '6px 12px' }}>CSV 내보내기</button>
      </div>

      {/* 적용 환율 표시 */}
      {Object.keys(fxLatest).filter((c) => c !== 'KRW').length > 0 && (
        <div style={{ marginBottom: 10, padding: '6px 10px', background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 6, fontSize: '0.75rem', display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
          <span style={{ color: 'var(--text-muted)' }}>💱 적용 환율 (최신):</span>
          {(Object.entries(fxLatest) as [CurrencyCode, number][])
            .filter(([c, v]) => c !== 'KRW' && v && v > 0)
            .map(([c, v]) => (
              <span key={c} style={{ fontFamily: 'var(--font-mono)' }}>
                1 {c} = ₩{v.toFixed(2)}
              </span>
            ))}
        </div>
      )}

      {priceError && (
        <div style={{ padding: 10, background: 'var(--surface)', borderLeft: '3px solid var(--error, #ef4444)', borderRadius: 6, marginBottom: 12, fontSize: '0.85rem' }}>
          <strong style={{ color: 'var(--error, #ef4444)' }}>가격 조회 오류:</strong> {priceError}
        </div>
      )}

      {/* 요약 카드 */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 10, marginBottom: 12 }}>
        <SummaryCard label="총 평가액" value={fmtMoney(totalValue) + '원'} />
        <SummaryCard label="총 매수금" value={fmtMoney(totalCost) + '원'} />
        <SummaryCard label="총 손익" value={(totalPnl >= 0 ? '+' : '') + fmtMoney(totalPnl) + '원'}
          color={totalPnl >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)'} />
        <SummaryCard label="총 수익률" value={fmtPct(totalReturnPct)}
          color={totalReturnPct >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)'} />
        <SummaryCard label="보유 자산 수" value={`${totalLots}개`} />
      </div>

      {/* 최고/최저 성과 */}
      {bestPerformer && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 10, marginBottom: 12 }}>
          <PerformerCard label="🚀 최고 수익 자산" lot={bestPerformer} fmtMoney={fmtMoney} />
          {worstPerformer && <PerformerCard label="📉 최저 수익 자산" lot={worstPerformer} fmtMoney={fmtMoney} />}
        </div>
      )}

      {/* 파이 + 자산 곡선 */}
      <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 1fr) minmax(0, 2fr)', gap: 12, marginBottom: 12 }}>
        <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12, position: 'relative', zIndex: 10 }}>
          <h4 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>카테고리별 비중 (평가액)</h4>
          {pieData.length === 0 ? (
            <div style={{ height: 240, display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
              자산을 추가하면 비중이 표시됩니다
            </div>
          ) : (
            <div style={{ width: '100%', height: 240 }}>
              <ResponsiveContainer>
                <PieChart>
                  <Pie data={pieData} dataKey="value" nameKey="name" cx="50%" cy="50%"
                    outerRadius="80%" innerRadius="50%" paddingAngle={2} isAnimationActive={false}
                    label={(e: { name: string; value: number }) => {
                      const pct = totalValue > 0 ? (e.value / totalValue * 100) : 0;
                      // 비중이 너무 작으면 라벨을 숨겨 겹침을 방지 (범례에서 정확한 값 확인 가능)
                      if (pct < 3) return '';
                      return `${e.name} ${pct.toFixed(0)}%`;
                    }}
                    labelLine={false}
                  >
                    {pieData.map((d) => (
                      <Cell key={d.name} fill={d.color} stroke="var(--surface)" strokeWidth={2} />
                    ))}
                  </Pie>
                  <Tooltip
                    content={<CategoryPieTooltip totalValue={totalValue} fmtMoney={fmtMoney} />}
                    wrapperStyle={{ zIndex: 1000, pointerEvents: 'none' }}
                    allowEscapeViewBox={{ x: true, y: true }}
                  />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
          <div style={{ marginTop: 8, display: 'flex', flexDirection: 'column', gap: 4 }}>
            {(['EQUITY', 'BOND', 'ALTERNATIVE', 'CASH'] as Category[]).map((c) => (
              <div key={c} style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.8rem' }}>
                <span style={{ width: 10, height: 10, borderRadius: '50%', background: CATEGORY_COLOR[c] }} />
                <span style={{ flex: 1 }}>{CATEGORY_LABEL[c]}</span>
                <span style={{ fontFamily: 'var(--font-mono)' }}>{fmtMoney(stats[c].value)}원</span>
                <span style={{ fontFamily: 'var(--font-mono)', color: 'var(--text-muted)', minWidth: 50, textAlign: 'right' }}>
                  {totalValue > 0 ? (stats[c].value / totalValue * 100).toFixed(1) : '0.0'}%
                </span>
              </div>
            ))}
          </div>
        </div>

        <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <h4 style={{ margin: 0, fontSize: '0.9rem' }}>포트폴리오 자산 곡선</h4>
            {historyLoading && <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>로딩 중...</span>}
          </div>
          {historyError && (
            <div style={{ padding: 6, marginBottom: 8, background: 'var(--surface-hover)', borderLeft: '3px solid #d29922', borderRadius: 4, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
              ⚠️ {historyError}
            </div>
          )}
          {historyData.length === 0 ? (
            <div style={{ height: 240, display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
              {historyLoading ? '자산 곡선 계산 중...' : '자산을 추가하면 자산 곡선이 표시됩니다'}
            </div>
          ) : (
            <div style={{ width: '100%', height: 280 }}>
              <ResponsiveContainer>
                <LineChart data={historyData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="date" stroke="var(--text-muted)" tick={{ fontSize: 10 }} interval="preserveStartEnd" />
                  <YAxis stroke="var(--text-muted)" tick={{ fontSize: 11 }}
                    tickFormatter={(v) => (v / 1_000_000).toFixed(1) + 'M'} />
                  <Tooltip
                    contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
                    formatter={(val: number) => fmtMoney(val) + '원'}
                  />
                  <Legend wrapperStyle={{ fontSize: '0.75rem' }} />
                  <Line type="monotone" dataKey="total" name="총 평가액" stroke="var(--accent)" strokeWidth={2} dot={false} isAnimationActive={false} />
                </LineChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      <CategorySection category="EQUITY" evaluations={evaluations.filter((e) => e.lot.category === 'EQUITY')}
        onAddLot={(lot) => updatePortfolio((p) => ({ ...p, lots: [...p.lots, lot] }))}
        onRemoveLot={(id) => updatePortfolio((p) => ({ ...p, lots: p.lots.filter((l) => l.id !== id) }))}
        onUpdateLot={(u) => updatePortfolio((p) => ({ ...p, lots: p.lots.map((l) => l.id === u.id ? u : l) }))}
        fmtMoney={fmtMoney} fmtPrice={fmtPrice} fmtPct={fmtPct} />
      <CategorySection category="BOND" evaluations={evaluations.filter((e) => e.lot.category === 'BOND')}
        onAddLot={(lot) => updatePortfolio((p) => ({ ...p, lots: [...p.lots, lot] }))}
        onRemoveLot={(id) => updatePortfolio((p) => ({ ...p, lots: p.lots.filter((l) => l.id !== id) }))}
        onUpdateLot={(u) => updatePortfolio((p) => ({ ...p, lots: p.lots.map((l) => l.id === u.id ? u : l) }))}
        fmtMoney={fmtMoney} fmtPrice={fmtPrice} fmtPct={fmtPct} />
      <CategorySection category="ALTERNATIVE" evaluations={evaluations.filter((e) => e.lot.category === 'ALTERNATIVE')}
        onAddLot={(lot) => updatePortfolio((p) => ({ ...p, lots: [...p.lots, lot] }))}
        onRemoveLot={(id) => updatePortfolio((p) => ({ ...p, lots: p.lots.filter((l) => l.id !== id) }))}
        onUpdateLot={(u) => updatePortfolio((p) => ({ ...p, lots: p.lots.map((l) => l.id === u.id ? u : l) }))}
        fmtMoney={fmtMoney} fmtPrice={fmtPrice} fmtPct={fmtPct} />
      <CashSection cashLots={activePortfolio.cashLots} fxLatest={fxLatest}
        onAdd={(c) => updatePortfolio((p) => ({ ...p, cashLots: [...p.cashLots, c] }))}
        onRemove={(id) => updatePortfolio((p) => ({ ...p, cashLots: p.cashLots.filter((c) => c.id !== id) }))}
        onUpdate={(u) => updatePortfolio((p) => ({ ...p, cashLots: p.cashLots.map((c) => c.id === u.id ? u : c) }))}
        fmtMoney={fmtMoney} />

      <div style={{ marginTop: 12, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
        💾 데이터는 브라우저 로컬 스토리지에 저장됩니다. 정기적으로 CSV로 백업하세요.
        시장 심볼 예시: 미국 — AAPL, MSFT / 한국 — 005930.KS (삼성전자), 035720.KS (카카오) / ETF — TLT, GLD
      </div>
    </div>
  );
}

interface PieTooltipDatum {
  name: string;
  value: number;
  color: string;
  detail: Array<{ label: string; value: number; pct: number; extra?: string }>;
}

function CategoryPieTooltip({ active, payload, totalValue, fmtMoney }: {
  active?: boolean;
  payload?: Array<{ payload: PieTooltipDatum }>;
  totalValue: number;
  fmtMoney: (n: number) => string;
}) {
  if (!active || !payload || !payload.length) return null;
  const d = payload[0].payload;
  const pct = totalValue > 0 ? (d.value / totalValue) * 100 : 0;
  return (
    <div style={{
      background: 'var(--surface)',
      border: '1px solid var(--border)',
      borderRadius: 8,
      padding: '8px 12px',
      fontSize: '0.85rem',
      minWidth: 220,
      boxShadow: '0 4px 16px rgba(0,0,0,0.25)',
    }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 600, marginBottom: 6 }}>
        <span style={{ width: 10, height: 10, borderRadius: '50%', background: d.color }} />
        {d.name}
        <span style={{ color: 'var(--text-muted)', fontWeight: 400, marginLeft: 'auto', fontFamily: 'var(--font-mono)' }}>
          {fmtMoney(d.value)}원 ({pct.toFixed(1)}%)
        </span>
      </div>
      {d.detail.length > 0 ? (
        <ul style={{ listStyle: 'none', margin: 0, padding: 0 }}>
          {d.detail.map((s, i) => (
            <li key={i} style={{
              display: 'flex', justifyContent: 'space-between', gap: 8,
              fontSize: '0.78rem', padding: '2px 0', color: 'var(--text-muted)',
            }}>
              <span style={{ flex: 1, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {s.label}
                {s.extra && <span style={{ marginLeft: 4, opacity: 0.7, fontFamily: 'var(--font-mono)' }}>({s.extra})</span>}
              </span>
              <span style={{ fontFamily: 'var(--font-mono)', whiteSpace: 'nowrap' }}>
                {fmtMoney(s.value)}원
                <span style={{ marginLeft: 6, opacity: 0.7 }}>{s.pct.toFixed(1)}%</span>
              </span>
            </li>
          ))}
        </ul>
      ) : (
        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>보유 항목 없음</div>
      )}
    </div>
  );
}

function SummaryCard({ label, value, color }: { label: string; value: string; color?: string }) {
  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: '8px 12px' }}>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{label}</div>
      <div style={{ fontWeight: 600, fontFamily: 'var(--font-mono)', color: color ?? 'inherit', fontSize: '1.05rem', marginTop: 2 }}>
        {value}
      </div>
    </div>
  );
}

function PerformerCard({ label, lot, fmtMoney }: { label: string; lot: LotEvaluation; fmtMoney: (n: number) => string }) {
  const color = lot.returnPctKrw >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)';
  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderLeft: `3px solid ${color}`, borderRadius: 8, padding: '8px 12px' }}>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{label}</div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: 8, marginTop: 2 }}>
        <span style={{ fontWeight: 600 }}>{lot.lot.displayName}</span>
        <span style={{ fontFamily: 'var(--font-mono)', fontWeight: 600, color }}>
          {(lot.returnPctKrw >= 0 ? '+' : '') + lot.returnPctKrw.toFixed(2)}%
        </span>
      </div>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)' }}>
        손익 {(lot.pnlKrw >= 0 ? '+' : '') + fmtMoney(lot.pnlKrw)}원 · {lot.holdingDays}일 보유
      </div>
    </div>
  );
}

interface CategorySectionProps {
  category: Category;
  evaluations: LotEvaluation[];
  onAddLot: (lot: AssetLot) => void;
  onRemoveLot: (id: string) => void;
  onUpdateLot: (lot: AssetLot) => void;
  fmtMoney: (n: number) => string;
  fmtPrice: (n: number) => string;
  fmtPct: (n: number) => string;
}

function CategorySection({ category, evaluations, onAddLot, onRemoveLot, onUpdateLot, fmtMoney, fmtPrice, fmtPct }: CategorySectionProps) {
  const [adding, setAdding] = useState(false);
  const [expanded, setExpanded] = useState(true);

  if (category === 'CASH') return null; // 현금은 별도 컴포넌트

  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12, marginBottom: 12 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }}>
        <span style={{ width: 12, height: 12, borderRadius: '50%', background: CATEGORY_COLOR[category] }} />
        <h4 style={{ margin: 0, fontSize: '0.95rem' }}>{CATEGORY_LABEL[category]} ({evaluations.length})</h4>
        <button onClick={() => setExpanded((v) => !v)}
          style={{ padding: '2px 8px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}>
          {expanded ? '접기' : '펼치기'}
        </button>
        <button onClick={() => setAdding(true)}
          style={{ marginLeft: 'auto', padding: '4px 10px', fontSize: '0.8rem', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4 }}>
          + {CATEGORY_LABEL[category]} 추가
        </button>
      </div>

      {adding && (
        <AddLotForm category={category} onCancel={() => setAdding(false)}
          onSubmit={(lot) => { onAddLot(lot); setAdding(false); }} />
      )}

      {expanded && evaluations.length > 0 && (
        <div>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.82rem', tableLayout: 'fixed' }}>
            <colgroup>
              <col style={{ width: '20%' }} />
              <col style={{ width: '13%' }} />
              <col style={{ width: '11%' }} />
              <col style={{ width: '9%' }} />
              <col style={{ width: '13%' }} />
              <col style={{ width: '14%' }} />
              <col style={{ width: '13%' }} />
              <col style={{ width: '7%' }} />
            </colgroup>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border)' }}>
                <th style={{ padding: '6px 6px', textAlign: 'left' }}>종목</th>
                <th style={{ padding: '6px 6px', textAlign: 'left' }}>매수일</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}>매수가</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}>수량</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}>현재가</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}>평가액</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}>손익 / 수익률</th>
                <th style={{ padding: '6px 6px', textAlign: 'right' }}></th>
              </tr>
            </thead>
            <tbody>
              {evaluations.map((e) => (
                <LotRow key={e.lot.id} evaluation={e}
                  onRemove={() => onRemoveLot(e.lot.id)} onUpdate={onUpdateLot}
                  fmtMoney={fmtMoney} fmtPrice={fmtPrice} fmtPct={fmtPct} />
              ))}
            </tbody>
          </table>
        </div>
      )}
      {expanded && evaluations.length === 0 && !adding && (
        <div style={{ padding: 12, textAlign: 'center', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
          보유 {CATEGORY_LABEL[category]}이(가) 없습니다. 우측 상단 버튼으로 추가하세요.
        </div>
      )}
    </div>
  );
}

function LotRow({ evaluation, onRemove, onUpdate, fmtMoney, fmtPrice, fmtPct }: {
  evaluation: LotEvaluation;
  onRemove: () => void;
  onUpdate: (lot: AssetLot) => void;
  fmtMoney: (n: number) => string;
  fmtPrice: (n: number) => string;
  fmtPct: (n: number) => string;
}) {
  const { lot, currentPrice, currentValueKrw, pnlKrw, returnPctKrw, fxNow, fxBuy, holdingDays, hasMarketData, asOfDate } = evaluation;
  const [editing, setEditing] = useState(false);
  const pnlColor = pnlKrw >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)';
  const isForeign = lot.currency !== 'KRW';

  if (editing) {
    return (
      <EditLotRow lot={lot}
        onSave={(u) => { onUpdate(u); setEditing(false); }}
        onCancel={() => setEditing(false)} />
    );
  }

  const cellStyle: React.CSSProperties = { padding: '6px 6px', verticalAlign: 'top', wordBreak: 'break-word' };
  const monoR: React.CSSProperties = { ...cellStyle, textAlign: 'right', fontFamily: 'var(--font-mono)' };

  return (
    <tr style={{ borderBottom: '1px solid var(--border)' }}>
      <td style={cellStyle}>
        <div style={{ fontWeight: 500 }}>{lot.displayName}</div>
        <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)' }}>
          {lot.symbol || (lot.altKind === 'REAL_ESTATE' ? '부동산' : '-')}
        </div>
        {lot.note && <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>{lot.note}</div>}
      </td>
      <td style={{ ...cellStyle, fontFamily: 'var(--font-mono)' }}>
        <div>{lot.buyDate}</div>
        <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>{holdingDays}일 보유</div>
      </td>
      <td style={monoR}>
        {fmtPrice(lot.buyPrice)}<span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{currencyUnit(lot.currency)}</span>
        {isForeign && fxBuy > 0 && (
          <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>@₩{fxBuy.toFixed(0)}</div>
        )}
      </td>
      <td style={monoR}>{lot.quantity}</td>
      <td style={monoR}>
        {fmtPrice(currentPrice)}<span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{currencyUnit(lot.currency)}</span>
        {hasMarketData
          ? <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>
              {asOfDate}{isForeign && ` @₩${fxNow.toFixed(0)}`}
            </div>
          : <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>{lot.altKind === 'REAL_ESTATE' ? '수동' : '데이터 없음'}</div>
        }
      </td>
      <td style={monoR}>
        {fmtMoney(currentValueKrw)}원
        {isForeign && (
          <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>
            {fmtPrice(currentPrice * lot.quantity)} {lot.currency}
          </div>
        )}
      </td>
      <td style={{ ...monoR, color: pnlColor }}>
        <div>{(pnlKrw >= 0 ? '+' : '') + fmtMoney(pnlKrw)}</div>
        <div style={{ fontWeight: 600 }}>{fmtPct(returnPctKrw)}</div>
      </td>
      <td style={{ ...cellStyle, textAlign: 'right', whiteSpace: 'nowrap' }}>
        <button onClick={() => setEditing(true)} title="수정"
          style={{ padding: '2px 6px', fontSize: '0.75rem', marginRight: 2, background: 'transparent', border: '1px solid var(--border)', borderRadius: 4 }}>✏️</button>
        <button onClick={() => { if (window.confirm(`'${lot.displayName}' 삭제?`)) onRemove(); }} title="삭제"
          style={{ padding: '2px 6px', fontSize: '0.75rem', background: 'transparent', border: '1px solid var(--border)', borderRadius: 4 }}>🗑️</button>
      </td>
    </tr>
  );
}

/**
 * 수정 모드 row: 테이블 컬럼에 정렬된 셀로 렌더링.
 * 컬럼 구성: 종목(티커) | 매수일 | 매수가 | 수량 | 메모(colSpan=3) | 저장/취소
 */
function EditLotRow({ lot, onSave, onCancel }: { lot: AssetLot; onSave: (lot: AssetLot) => void; onCancel: () => void }) {
  const [draft, setDraft] = useState<AssetLot>(lot);
  const cellStyle: React.CSSProperties = { padding: '6px 6px', verticalAlign: 'top' };

  const handleSymbolChange = (raw: string) => {
    const symbol = raw.toUpperCase();
    const newCcy = draft.altKind === 'REAL_ESTATE' ? draft.currency : currencyForSymbol(symbol);
    setDraft({ ...draft, symbol, currency: newCcy, displayName: symbol || draft.displayName });
  };

  const handleSymbolPick = (s: SymbolInfo) => {
    setDraft({
      ...draft,
      symbol: s.ticker.toUpperCase(),
      displayName: s.name,
      currency: currencyForSymbol(s.ticker, s.exchange),
    });
  };

  return (
    <tr style={{ borderBottom: '1px solid var(--border)', background: 'var(--surface-hover)' }}>
      <td style={cellStyle}>
        {draft.altKind === 'REAL_ESTATE' ? (
          <input value={draft.displayName} onChange={(e) => setDraft({ ...draft, displayName: e.target.value })}
            placeholder="부동산 이름" style={{ width: '100%', fontSize: '0.8rem' }} />
        ) : (
          <TickerAutocomplete
            value={draft.symbol}
            onType={handleSymbolChange}
            onPick={handleSymbolPick}
          />
        )}
        <div style={{ marginTop: 4, fontSize: '0.65rem', color: 'var(--text-muted)' }}>
          {draft.altKind === 'REAL_ESTATE' ? '부동산' : (draft.displayName !== draft.symbol ? draft.displayName : ' ')}
          {' '}<span style={{ padding: '0 4px', background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 3, fontFamily: 'var(--font-mono)' }}>{draft.currency}</span>
        </div>
      </td>
      <td style={cellStyle}>
        <input type="date" value={draft.buyDate}
          onChange={(e) => setDraft({ ...draft, buyDate: e.target.value })}
          style={{ width: '100%', fontSize: '0.8rem' }} />
      </td>
      <td style={cellStyle}>
        <input type="number" step="0.01" value={draft.buyPrice || ''}
          onChange={(e) => setDraft({ ...draft, buyPrice: parseFloat(e.target.value) || 0 })}
          style={{ width: '100%', fontSize: '0.8rem', textAlign: 'right' }} />
      </td>
      <td style={cellStyle}>
        <input type="number" step="0.0001" value={draft.quantity || ''}
          onChange={(e) => setDraft({ ...draft, quantity: parseFloat(e.target.value) || 0 })}
          style={{ width: '100%', fontSize: '0.8rem', textAlign: 'right' }} />
      </td>
      <td style={cellStyle} colSpan={3}>
        <input value={draft.note ?? ''}
          onChange={(e) => setDraft({ ...draft, note: e.target.value })}
          placeholder="메모"
          style={{ width: '100%', fontSize: '0.8rem' }} />
        {draft.altKind === 'REAL_ESTATE' && (
          <input type="number" step="1" value={draft.manualCurrentValue ?? ''}
            onChange={(e) => setDraft({ ...draft, manualCurrentValue: parseFloat(e.target.value) || 0 })}
            placeholder="현재 평가액 (수동)"
            style={{ width: '100%', fontSize: '0.8rem', marginTop: 4 }} />
        )}
      </td>
      <td style={{ ...cellStyle, textAlign: 'right', whiteSpace: 'nowrap' }}>
        <button onClick={() => onSave(draft)}
          style={{ padding: '4px 8px', fontSize: '0.75rem', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4, marginRight: 2 }}>저장</button>
        <button onClick={onCancel} style={{ padding: '4px 8px', fontSize: '0.75rem' }}>취소</button>
      </td>
    </tr>
  );
}

function AddLotForm({ category, onCancel, onSubmit }: {
  category: 'EQUITY' | 'BOND' | 'ALTERNATIVE';
  onCancel: () => void;
  onSubmit: (lot: AssetLot) => void;
}) {
  // 선택된 종목 (검색/프리셋 통일)
  const [picked, setPicked] = useState<{ symbol: string; displayName: string } | null>(null);
  const [pickedPrice, setPickedPrice] = useState<PriceState | null>(null);
  const [altKind, setAltKind] = useState<AlternativeKind>('GOLD');
  const [realEstateName, setRealEstateName] = useState('부동산');
  const [buyDate, setBuyDate] = useState(new Date().toISOString().slice(0, 10));
  const [buyPrice, setBuyPrice] = useState(0);
  const [quantity, setQuantity] = useState(0);
  const [currency, setCurrency] = useState<CurrencyCode>('KRW');
  const [manualCurrentValue, setManualCurrentValue] = useState(0);
  const [note, setNote] = useState('');
  const [fetching, setFetching] = useState(false);

  const isRealEstate = category === 'ALTERNATIVE' && altKind === 'REAL_ESTATE';

  // 대체자산 종류 변경 시 자동 선택 처리
  useEffect(() => {
    if (category !== 'ALTERNATIVE') return;
    const preset = ALTERNATIVE_PRESETS.find((a) => a.kind === altKind && a.symbol);
    if (preset?.symbol) {
      setPicked({ symbol: preset.symbol, displayName: preset.name });
      setCurrency(currencyForSymbol(preset.symbol));
    } else {
      setPicked(null);
      setCurrency('KRW'); // 부동산은 기본 원화
    }
  }, [altKind, category]);

  // picked 변경 시 현재가 자동 조회
  useEffect(() => {
    if (!picked) { setPickedPrice(null); return; }
    let cancelled = false;
    setPickedPrice('loading');
    api.getLatestQuote(picked.symbol).then((quote) => {
      if (cancelled) return;
      setPickedPrice({ close: quote.close, date: quote.date });
    }).catch(() => {
      if (cancelled) return;
      setPickedPrice({ close: 0, date: null });
    });
    return () => { cancelled = true; };
  }, [picked]);

  const autoFillBuyPrice = async () => {
    const sym = picked?.symbol;
    if (!sym || !buyDate) return;
    setFetching(true);
    try {
      const p = await api.getPriceAt(sym, buyDate);
      if (p.close > 0) setBuyPrice(p.close);
    } catch { /* ignore */ }
    finally { setFetching(false); }
  };

  const submit = () => {
    if (isRealEstate) {
      if (!realEstateName.trim()) { alert('부동산 이름을 입력하세요.'); return; }
    } else {
      if (!picked) { alert('종목을 선택하세요.'); return; }
    }
    if (quantity <= 0) { alert('수량을 입력하세요.'); return; }
    if (buyPrice <= 0) { alert('매수가를 입력하세요.'); return; }
    const lot: AssetLot = {
      id: crypto.randomUUID(),
      category,
      symbol: isRealEstate ? '' : picked!.symbol,
      displayName: isRealEstate ? realEstateName.trim() : picked!.displayName,
      buyDate, buyPrice, quantity, currency,
      note: note.trim() || undefined,
    };
    if (isRealEstate) {
      lot.altKind = 'REAL_ESTATE';
      if (manualCurrentValue > 0) lot.manualCurrentValue = manualCurrentValue;
    } else if (category === 'ALTERNATIVE') {
      lot.altKind = altKind;
    }
    onSubmit(lot);
  };

  return (
    <div style={{ background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 6, padding: 10, marginBottom: 8 }}>
      {/* 종목 선택 영역 */}
      <div style={{ marginBottom: 10 }}>
        {category === 'ALTERNATIVE' && (
          <div style={{ marginBottom: 8 }}>
            <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>대체자산 종류</label>
            <select value={altKind} onChange={(e) => setAltKind(e.target.value as AlternativeKind)} style={{ width: '100%' }}>
              {ALTERNATIVE_PRESETS.map((a) => (
                <option key={`${a.kind}-${a.symbol ?? 'manual'}`} value={a.kind}>{a.name}</option>
              ))}
            </select>
          </div>
        )}

        {isRealEstate ? (
          <div>
            <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>부동산 이름</label>
            <input value={realEstateName} onChange={(e) => setRealEstateName(e.target.value)}
              placeholder="예: 서울 마포구 아파트" style={{ width: '100%' }} />
          </div>
        ) : picked ? (
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, padding: '8px 10px', background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 6, flexWrap: 'wrap' }}>
            <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>선택됨</span>
            <strong style={{ fontFamily: 'var(--font-mono)' }}>{picked.symbol}</strong>
            <span style={{ flex: 1, fontSize: '0.85rem' }}>{picked.displayName}</span>
            <span style={{ fontSize: '0.7rem', padding: '2px 6px', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4, fontFamily: 'var(--font-mono)' }}>
              {currency}
            </span>
            <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>현재가</span>
            <PriceTag state={pickedPrice ?? undefined} />
            {category !== 'ALTERNATIVE' && (
              <button onClick={() => setPicked(null)} style={{ padding: '2px 8px', fontSize: '0.75rem' }}>다시 선택</button>
            )}
          </div>
        ) : category === 'EQUITY' ? (
          <SymbolSearchPicker onPick={(s) => {
            setPicked({ symbol: s.ticker, displayName: s.name });
            setCurrency(currencyForSymbol(s.ticker, s.exchange));
          }} />
        ) : category === 'BOND' ? (
          <BondPresetPicker onPick={(b) => {
            setPicked({ symbol: b.symbol, displayName: b.name });
            setCurrency(currencyForSymbol(b.symbol));
          }} />
        ) : null}
      </div>

      {/* 매수 정보 */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 8 }}>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>매수일</label>
          <input type="date" value={buyDate} onChange={(e) => setBuyDate(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>
            매수가 (1주당)
            {!isRealEstate && picked && (
              <button type="button" onClick={autoFillBuyPrice} disabled={fetching}
                style={{ marginLeft: 6, padding: '0 6px', fontSize: '0.65rem', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 3 }}>
                {fetching ? '...' : '매수일 종가'}
              </button>
            )}
          </label>
          <input type="number" step="0.01" value={buyPrice || ''}
            onChange={(e) => setBuyPrice(parseFloat(e.target.value) || 0)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>수량</label>
          <input type="number" step="0.0001" value={quantity || ''}
            onChange={(e) => setQuantity(parseFloat(e.target.value) || 0)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>통화</label>
          {isRealEstate ? (
            <select value={currency} onChange={(e) => setCurrency(e.target.value as CurrencyCode)} style={{ width: '100%' }}>
              {CURRENCY_PRESETS.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
            </select>
          ) : (
            <input value={picked ? CURRENCY_PRESETS.find((c) => c.code === currency)?.name ?? currency : '종목 선택 후 자동 결정'}
              readOnly tabIndex={-1}
              style={{ width: '100%', background: 'var(--surface)', color: 'var(--text-muted)', cursor: 'not-allowed' }}
              title="종목의 거래 통화로 자동 잠금됩니다" />
          )}
        </div>
        {isRealEstate && (
          <div>
            <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>현재 평가액 (수동)</label>
            <input type="number" step="1" value={manualCurrentValue || ''}
              onChange={(e) => setManualCurrentValue(parseFloat(e.target.value) || 0)}
              placeholder="입력 안하면 매수액 유지" style={{ width: '100%' }} />
          </div>
        )}
        <div style={{ gridColumn: '1 / -1' }}>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>메모 (선택)</label>
          <input value={note} onChange={(e) => setNote(e.target.value)}
            placeholder="매수 이유, 목표가 등" style={{ width: '100%' }} />
        </div>
      </div>
      <div style={{ display: 'flex', gap: 6, marginTop: 8, justifyContent: 'flex-end' }}>
        <button onClick={onCancel} style={{ padding: '6px 12px' }}>취소</button>
        <button onClick={submit}
          style={{ padding: '6px 12px', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4 }}>추가</button>
      </div>
    </div>
  );
}

type PriceState = 'loading' | { close: number; date: string | null };

function PriceTag({ state }: { state: PriceState | undefined }) {
  if (state === 'loading') {
    return <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)' }}>가격 조회 중...</span>;
  }
  if (!state || state.close <= 0) {
    return <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>가격 없음</span>;
  }
  return (
    <span style={{ fontSize: '0.8rem', fontFamily: 'var(--font-mono)', fontWeight: 600 }}>
      {state.close.toLocaleString('en-US', { maximumFractionDigits: 4 })}
      {state.date && <span style={{ marginLeft: 4, fontSize: '0.65rem', color: 'var(--text-muted)', fontWeight: 400 }}>{state.date}</span>}
    </span>
  );
}

/**
 * 인라인 티커 입력 + 연관 검색어 드롭다운.
 * 직접 타이핑(onType)도 되고, 후보를 클릭(onPick)하면 종목명/통화까지 함께 채워진다.
 * 수정 모드처럼 좁은 셀 안에서 쓰기 위해 절대 위치 드롭다운으로 띄운다.
 */
function TickerAutocomplete({ value, onType, onPick }: {
  value: string;
  onType: (raw: string) => void;
  onPick: (s: SymbolInfo) => void;
}) {
  const [list, setList] = useState<SymbolInfo[]>([]);
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const seqRef = useRef(0);

  const fetchList = useCallback(async (query: string) => {
    if (!query.trim()) { setList([]); setLoading(false); return; }
    const seq = ++seqRef.current;
    setLoading(true);
    try {
      const r = await api.searchSymbols(query);
      if (seq !== seqRef.current) return;
      setList(r.slice(0, 20));
    } catch {
      if (seq === seqRef.current) setList([]);
    } finally {
      if (seq === seqRef.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => fetchList(value), 250);
    return () => { if (debounceRef.current) clearTimeout(debounceRef.current); };
  }, [value, fetchList]);

  const showDropdown = open && value.trim() !== '' && (loading || list.length > 0);

  return (
    <div style={{ position: 'relative' }}>
      <input
        value={value}
        onChange={(e) => { onType(e.target.value); setOpen(true); }}
        onFocus={() => setOpen(true)}
        onBlur={() => setOpen(false)}
        placeholder="티커"
        style={{ width: '100%', fontSize: '0.8rem', fontFamily: 'var(--font-mono)' }}
      />
      {showDropdown && (
        <div style={{
          position: 'absolute', top: '100%', left: 0, right: 0, zIndex: 50,
          background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 6,
          marginTop: 2, maxHeight: 220, overflowY: 'auto', boxShadow: '0 6px 16px rgba(0,0,0,0.3)',
          minWidth: 240,
        }}>
          {loading && list.length === 0 && (
            <div style={{ padding: 8, fontSize: '0.75rem', color: 'var(--text-muted)' }}>검색 중...</div>
          )}
          {list.map((s) => (
            <div key={s.ticker}
              // onMouseDown + preventDefault: input의 blur보다 먼저 실행되도록 (클릭 누락 방지)
              onMouseDown={(e) => { e.preventDefault(); onPick(s); setOpen(false); }}
              style={{ padding: '6px 8px', cursor: 'pointer', fontSize: '0.8rem', display: 'flex', gap: 6, alignItems: 'center', borderBottom: '1px solid var(--border)' }}
              onMouseEnter={(e) => (e.currentTarget.style.background = 'var(--surface-hover)')}
              onMouseLeave={(e) => (e.currentTarget.style.background = 'transparent')}
            >
              <strong style={{ fontFamily: 'var(--font-mono)', minWidth: 56 }}>{s.ticker}</strong>
              <span style={{ flex: 1, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{s.name}</span>
              {s.exchange && <span style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>{s.exchange}</span>}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

function SymbolSearchPicker({ onPick }: { onPick: (s: SymbolInfo) => void }) {
  const [q, setQ] = useState('');
  const [list, setList] = useState<SymbolInfo[]>([]);
  const [loading, setLoading] = useState(false);
  const [prices, setPrices] = useState<Record<string, PriceState>>({});
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const seqRef = useRef(0);

  const fetchList = useCallback(async (query: string) => {
    if (!query.trim()) {
      setList([]);
      setPrices({});
      setLoading(false);
      return;
    }
    const seq = ++seqRef.current;
    setLoading(true);
    try {
      const r = await api.searchSymbols(query);
      if (seq !== seqRef.current) return;
      const slice = r.slice(0, 40);
      setList(slice);
      // 가격 placeholder를 loading으로 표시 후 병렬 조회
      const initial: Record<string, PriceState> = {};
      for (const s of slice) initial[s.ticker] = 'loading';
      setPrices(initial);
      for (const s of slice) {
        api.getLatestQuote(s.ticker).then((quote) => {
          if (seq !== seqRef.current) return;
          setPrices((prev) => ({ ...prev, [s.ticker]: { close: quote.close, date: quote.date } }));
        }).catch(() => {
          if (seq !== seqRef.current) return;
          setPrices((prev) => ({ ...prev, [s.ticker]: { close: 0, date: null } }));
        });
      }
    } catch {
      if (seq === seqRef.current) setList([]);
    } finally {
      if (seq === seqRef.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => fetchList(q), 250);
    return () => { if (debounceRef.current) clearTimeout(debounceRef.current); };
  }, [q, fetchList]);

  return (
    <div style={{ background: 'var(--surface)', borderRadius: 6, border: '1px solid var(--border)' }}>
      <input
        type="text" value={q} onChange={(e) => setQ(e.target.value)}
        placeholder="티커 또는 종목명 검색 (예: AAPL, 삼성)"
        autoFocus
        style={{ width: '100%', padding: '8px 10px', fontSize: '0.85rem', background: 'transparent', border: 'none', borderBottom: '1px solid var(--border)' }}
      />
      <div style={{ maxHeight: 240, overflowY: 'auto' }}>
        {q.trim() === '' && (
          <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>티커 또는 종목명을 입력하세요</div>
        )}
        {q.trim() !== '' && loading && <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>검색 중...</div>}
        {q.trim() !== '' && !loading && list.length === 0 && (
          <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>검색 결과 없음</div>
        )}
        {q.trim() !== '' && !loading && list.map((s) => (
          <div key={s.ticker} onClick={() => onPick(s)}
            style={{ padding: '8px 10px', cursor: 'pointer', fontSize: '0.85rem', borderBottom: '1px solid var(--border)', display: 'flex', alignItems: 'center', gap: 8 }}
            onMouseEnter={(e) => (e.currentTarget.style.background = 'var(--surface-hover)')}
            onMouseLeave={(e) => (e.currentTarget.style.background = 'transparent')}
          >
            <strong style={{ fontFamily: 'var(--font-mono)', minWidth: 60 }}>{s.ticker}</strong>
            <span style={{ flex: 1 }}>{s.name}</span>
            {s.exchange && <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{s.exchange}</span>}
            <PriceTag state={prices[s.ticker]} />
          </div>
        ))}
      </div>
    </div>
  );
}

function BondPresetPicker({ onPick }: { onPick: (b: BondPreset) => void }) {
  const [q, setQ] = useState('');
  const [prices, setPrices] = useState<Record<string, PriceState>>({});

  useEffect(() => {
    let cancelled = false;
    const init: Record<string, PriceState> = {};
    for (const b of BOND_PRESETS) init[b.symbol] = 'loading';
    setPrices(init);
    for (const b of BOND_PRESETS) {
      api.getLatestQuote(b.symbol).then((quote) => {
        if (cancelled) return;
        setPrices((prev) => ({ ...prev, [b.symbol]: { close: quote.close, date: quote.date } }));
      }).catch(() => {
        if (cancelled) return;
        setPrices((prev) => ({ ...prev, [b.symbol]: { close: 0, date: null } }));
      });
    }
    return () => { cancelled = true; };
  }, []);

  const filtered = BOND_PRESETS.filter((b) => {
    if (!q.trim()) return true;
    const needle = q.toLowerCase();
    return b.symbol.toLowerCase().includes(needle)
      || b.name.toLowerCase().includes(needle)
      || (b.duration ?? '').toLowerCase().includes(needle);
  });

  return (
    <div style={{ background: 'var(--surface)', borderRadius: 6, border: '1px solid var(--border)' }}>
      <input
        type="text" value={q} onChange={(e) => setQ(e.target.value)}
        placeholder="채권 검색 (예: TLT, 국채, 회사채)"
        autoFocus
        style={{ width: '100%', padding: '8px 10px', fontSize: '0.85rem', background: 'transparent', border: 'none', borderBottom: '1px solid var(--border)' }}
      />
      <div style={{ maxHeight: 260, overflowY: 'auto' }}>
        {filtered.length === 0 && <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>검색 결과 없음</div>}
        {filtered.map((b) => (
          <div key={b.symbol} onClick={() => onPick(b)}
            style={{ padding: '8px 10px', cursor: 'pointer', fontSize: '0.85rem', borderBottom: '1px solid var(--border)', display: 'flex', gap: 8, alignItems: 'center' }}
            onMouseEnter={(e) => (e.currentTarget.style.background = 'var(--surface-hover)')}
            onMouseLeave={(e) => (e.currentTarget.style.background = 'transparent')}
          >
            <strong style={{ fontFamily: 'var(--font-mono)', minWidth: 50 }}>{b.symbol}</strong>
            <span style={{ flex: 1 }}>{b.name}</span>
            {b.duration && <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{b.duration}</span>}
            <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)' }}>
              yield {b.yieldPct.toFixed(2)}%
            </span>
            <PriceTag state={prices[b.symbol]} />
          </div>
        ))}
      </div>
    </div>
  );
}

function CashSection({ cashLots, fxLatest, onAdd, onRemove, onUpdate, fmtMoney }: {
  cashLots: CashLot[];
  fxLatest: Partial<Record<CurrencyCode, number>>;
  onAdd: (lot: CashLot) => void;
  onRemove: (id: string) => void;
  onUpdate: (lot: CashLot) => void;
  fmtMoney: (n: number) => string;
}) {
  const [adding, setAdding] = useState(false);
  const [editId, setEditId] = useState<string | null>(null);
  const total = cashLots.reduce((s, c) => {
    const fx = c.currency === 'KRW' ? 1 : (fxLatest[c.currency] ?? 1);
    return s + c.amount * fx;
  }, 0);

  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12, marginBottom: 12 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }}>
        <span style={{ width: 12, height: 12, borderRadius: '50%', background: CATEGORY_COLOR.CASH }} />
        <h4 style={{ margin: 0, fontSize: '0.95rem' }}>현금 ({cashLots.length}) · 합계 {fmtMoney(total)}원</h4>
        <button onClick={() => setAdding(true)}
          style={{ marginLeft: 'auto', padding: '4px 10px', fontSize: '0.8rem', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4 }}>
          + 현금 추가
        </button>
      </div>
      {adding && (
        <AddCashForm onCancel={() => setAdding(false)} onSubmit={(c) => { onAdd(c); setAdding(false); }} />
      )}
      {cashLots.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.82rem', tableLayout: 'fixed' }}>
          <colgroup>
            <col style={{ width: '24%' }} />
            <col style={{ width: '8%' }} />
            <col style={{ width: '24%' }} />
            <col style={{ width: '10%' }} />
            <col style={{ width: '24%' }} />
            <col style={{ width: '10%' }} />
          </colgroup>
          <thead>
            <tr style={{ borderBottom: '1px solid var(--border)' }}>
              <th style={{ padding: '6px 6px', textAlign: 'left' }}>이름</th>
              <th style={{ padding: '6px 6px', textAlign: 'left' }}>통화</th>
              <th style={{ padding: '6px 6px', textAlign: 'right' }}>금액</th>
              <th style={{ padding: '6px 6px', textAlign: 'right' }}>이자율</th>
              <th style={{ padding: '6px 6px', textAlign: 'left' }}>메모</th>
              <th style={{ padding: '6px 6px', textAlign: 'right' }}></th>
            </tr>
          </thead>
          <tbody>
            {cashLots.map((c) => editId === c.id ? (
              <tr key={c.id} style={{ background: 'var(--surface-hover)' }}>
                <td colSpan={6} style={{ padding: 8 }}>
                  <CashInlineEdit lot={c} onSave={(u) => { onUpdate(u); setEditId(null); }} onCancel={() => setEditId(null)} />
                </td>
              </tr>
            ) : (
              <tr key={c.id} style={{ borderBottom: '1px solid var(--border)' }}>
                <td style={{ padding: '6px 6px', wordBreak: 'break-word' }}>{c.displayName}</td>
                <td style={{ padding: '6px 6px', fontFamily: 'var(--font-mono)' }}>{c.currency}</td>
                <td style={{ padding: '6px 6px', textAlign: 'right', fontFamily: 'var(--font-mono)', verticalAlign: 'top' }}>
                  {fmtMoney(c.amount)} {c.currency}
                  {c.currency !== 'KRW' && (
                    <div style={{ fontSize: '0.65rem', color: 'var(--text-muted)' }}>
                      ≈ {fmtMoney(c.amount * (fxLatest[c.currency] ?? 1))}원 @₩{(fxLatest[c.currency] ?? 0).toFixed(0)}
                    </div>
                  )}
                </td>
                <td style={{ padding: '6px 6px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{c.annualRatePct.toFixed(2)}%</td>
                <td style={{ padding: '6px 6px', fontSize: '0.75rem', color: 'var(--text-muted)', wordBreak: 'break-word' }}>{c.note}</td>
                <td style={{ padding: '6px 6px', textAlign: 'right', whiteSpace: 'nowrap' }}>
                  <button onClick={() => setEditId(c.id)} title="수정"
                    style={{ padding: '2px 6px', fontSize: '0.75rem', marginRight: 2, background: 'transparent', border: '1px solid var(--border)', borderRadius: 4 }}>✏️</button>
                  <button onClick={() => { if (window.confirm(`'${c.displayName}' 삭제?`)) onRemove(c.id); }} title="삭제"
                    style={{ padding: '2px 6px', fontSize: '0.75rem', background: 'transparent', border: '1px solid var(--border)', borderRadius: 4 }}>🗑️</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
}

function CashInlineEdit({ lot, onSave, onCancel }: { lot: CashLot; onSave: (lot: CashLot) => void; onCancel: () => void }) {
  const [draft, setDraft] = useState<CashLot>(lot);
  return (
    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center', fontSize: '0.85rem' }}>
      <input value={draft.displayName} onChange={(e) => setDraft({ ...draft, displayName: e.target.value })}
        placeholder="이름" style={{ width: 140 }} />
      <select value={draft.currency} onChange={(e) => setDraft({ ...draft, currency: e.target.value as CurrencyCode })}>
        {CURRENCY_PRESETS.map((c) => <option key={c.code} value={c.code}>{c.code}</option>)}
      </select>
      <input type="number" step="1" value={draft.amount}
        onChange={(e) => setDraft({ ...draft, amount: parseFloat(e.target.value) || 0 })}
        placeholder="금액" style={{ width: 140 }} />
      <input type="number" step="0.01" value={draft.annualRatePct}
        onChange={(e) => setDraft({ ...draft, annualRatePct: parseFloat(e.target.value) || 0 })}
        placeholder="이자율%" style={{ width: 90 }} />
      <input value={draft.note ?? ''} onChange={(e) => setDraft({ ...draft, note: e.target.value })}
        placeholder="메모" style={{ flex: 1, minWidth: 120 }} />
      <button onClick={() => onSave(draft)}
        style={{ padding: '4px 10px', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4 }}>저장</button>
      <button onClick={onCancel} style={{ padding: '4px 10px' }}>취소</button>
    </div>
  );
}

function AddCashForm({ onCancel, onSubmit }: { onCancel: () => void; onSubmit: (lot: CashLot) => void }) {
  const [currency, setCurrency] = useState<CurrencyCode>('KRW');
  const [displayName, setDisplayName] = useState('원화 예금');
  const [amount, setAmount] = useState(0);
  const [annualRatePct, setAnnualRatePct] = useState(3.5);
  const [note, setNote] = useState('');

  const submit = () => {
    if (!displayName.trim()) { alert('이름을 입력하세요.'); return; }
    if (amount <= 0) { alert('금액을 입력하세요.'); return; }
    onSubmit({
      id: crypto.randomUUID(),
      currency, displayName: displayName.trim(),
      amount, annualRatePct,
      note: note.trim() || undefined,
    });
  };

  return (
    <div style={{ background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 6, padding: 10, marginBottom: 8 }}>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 8 }}>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>이름</label>
          <input value={displayName} onChange={(e) => setDisplayName(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>통화</label>
          <select value={currency} onChange={(e) => {
            const c = e.target.value as CurrencyCode;
            setCurrency(c);
            const preset = CURRENCY_PRESETS.find((x) => x.code === c);
            if (preset) setAnnualRatePct(preset.annualRatePct);
          }} style={{ width: '100%' }}>
            {CURRENCY_PRESETS.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
          </select>
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>금액</label>
          <input type="number" step="1" value={amount || ''}
            onChange={(e) => setAmount(parseFloat(e.target.value) || 0)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>연 이자율 (%)</label>
          <input type="number" step="0.01" value={annualRatePct}
            onChange={(e) => setAnnualRatePct(parseFloat(e.target.value) || 0)} style={{ width: '100%' }} />
        </div>
        <div style={{ gridColumn: '1 / -1' }}>
          <label style={{ fontSize: '0.75rem', display: 'block', marginBottom: 2 }}>메모</label>
          <input value={note} onChange={(e) => setNote(e.target.value)} style={{ width: '100%' }} />
        </div>
      </div>
      <div style={{ display: 'flex', gap: 6, marginTop: 8, justifyContent: 'flex-end' }}>
        <button onClick={onCancel} style={{ padding: '6px 12px' }}>취소</button>
        <button onClick={submit}
          style={{ padding: '6px 12px', background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 4 }}>추가</button>
      </div>
    </div>
  );
}
