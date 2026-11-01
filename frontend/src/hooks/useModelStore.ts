import { useState, useEffect, useCallback } from 'react';
import type { CurrencyCode, AlternativeKind } from './modelCatalogs';

/**
 * 모델 내 주식 카테고리 holding.
 * - kind 'STRATEGY': 사용자 생성 전략을 이 슬롯에 할당 (id = strategyId)
 * - kind 'SYMBOL': 종목을 buy & hold (id = ticker)
 */
export interface EquityHolding {
  kind: 'STRATEGY' | 'SYMBOL';
  id: string;
  displayName: string;
  weightPctWithinCategory: number;
}

/** 채권 ETF holding */
export interface BondHolding {
  symbol: string;
  displayName: string;
  yieldPct: number;
  weightPctWithinCategory: number;
}

/** 대체 자산 holding */
export interface AlternativeHolding {
  kind: AlternativeKind;
  symbol?: string;             // 시장데이터 있는 경우 (GLD, SLV 등)
  displayName: string;
  weightPctWithinCategory: number;
  customAnnualReturnPct?: number; // 부동산 등 시장데이터 없는 경우 (기본 2.5%)
}

/** 현금/통화 holding */
export interface CashHolding {
  currency: CurrencyCode;
  displayName: string;
  annualRatePct: number;
  weightPctWithinCategory: number;
}

export type RebalanceFrequency = 'NONE' | 'MONTHLY' | 'QUARTERLY' | 'SEMI_ANNUAL' | 'ANNUAL';

/**
 * 4-카테고리 모델 정의.
 * equityPct + bondPct + alternativePct + cashPct = 100
 * 각 카테고리 내 holding의 weightPctWithinCategory 합 = 100
 */
export interface PortfolioModel {
  id: string;
  name: string;
  equityPct: number;
  bondPct: number;
  alternativePct: number;
  cashPct: number;
  equityHoldings: EquityHolding[];
  bondHoldings: BondHolding[];
  alternativeHoldings: AlternativeHolding[];
  cashHoldings: CashHolding[];
  rebalanceFrequency: RebalanceFrequency;
  createdAt: string;
  updatedAt: string;
}

const STORAGE_KEY = 'backtest-portfolio-models';
const MAX_STORED = 50;

function load(): PortfolioModel[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    // 구버전 (equityStrategies/bondStrategies 사용) 마이그레이션
    return parsed.map(migrateModel);
  } catch {
    return [];
  }
}

function migrateModel(raw: unknown): PortfolioModel {
  const m = raw as Partial<PortfolioModel> & {
    equityStrategies?: Array<{ strategyId: string; displayName: string; weightPctWithinCategory: number }>;
    bondStrategies?: Array<{ strategyId: string; displayName: string; weightPctWithinCategory: number }>;
  };
  const now = new Date().toISOString();
  return {
    id: m.id ?? crypto.randomUUID(),
    name: m.name ?? '모델',
    equityPct: m.equityPct ?? 0,
    bondPct: m.bondPct ?? 0,
    alternativePct: m.alternativePct ?? 0,
    cashPct: m.cashPct ?? 0,
    equityHoldings: m.equityHoldings
      ?? (m.equityStrategies ?? []).map((s) => ({
        kind: 'STRATEGY' as const,
        id: s.strategyId,
        displayName: s.displayName,
        weightPctWithinCategory: s.weightPctWithinCategory,
      })),
    bondHoldings: m.bondHoldings
      ?? (m.bondStrategies ?? []).map((s) => ({
        symbol: s.strategyId,
        displayName: s.displayName,
        yieldPct: 0,
        weightPctWithinCategory: s.weightPctWithinCategory,
      })),
    alternativeHoldings: m.alternativeHoldings ?? [],
    cashHoldings: m.cashHoldings ?? [],
    rebalanceFrequency: m.rebalanceFrequency ?? 'QUARTERLY',
    createdAt: m.createdAt ?? now,
    updatedAt: m.updatedAt ?? now,
  };
}

function save(items: PortfolioModel[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(items.slice(-MAX_STORED)));
}

export function newEmptyModel(name = '새 모델'): PortfolioModel {
  const now = new Date().toISOString();
  return {
    id: crypto.randomUUID(),
    name,
    equityPct: 0,
    bondPct: 0,
    alternativePct: 0,
    cashPct: 0,
    equityHoldings: [],
    bondHoldings: [],
    alternativeHoldings: [],
    // 디폴트로 원화 100% 1개 슬롯 (사용자가 추가/변경 가능)
    cashHoldings: [{
      currency: 'KRW',
      displayName: '원화 (KRW)',
      annualRatePct: 3.50,
      weightPctWithinCategory: 100,
    }],
    rebalanceFrequency: 'QUARTERLY',
    createdAt: now,
    updatedAt: now,
  };
}

export function useModelStore() {
  const [models, setModels] = useState<PortfolioModel[]>([]);

  useEffect(() => {
    setModels(load());
  }, []);

  const upsertModel = useCallback((model: PortfolioModel) => {
    const current = load();
    const idx = current.findIndex((m) => m.id === model.id);
    const updated: PortfolioModel = { ...model, updatedAt: new Date().toISOString() };
    let next: PortfolioModel[];
    if (idx >= 0) {
      next = [...current];
      next[idx] = updated;
    } else {
      next = [...current, updated].slice(-MAX_STORED);
    }
    save(next);
    setModels(next);
    return updated.id;
  }, []);

  const removeModel = useCallback((id: string) => {
    const next = load().filter((m) => m.id !== id);
    save(next);
    setModels(next);
  }, []);

  const clearAll = useCallback(() => {
    save([]);
    setModels([]);
  }, []);

  return { models, upsertModel, removeModel, clearAll };
}
