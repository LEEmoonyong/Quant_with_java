import { useState, useEffect, useCallback } from 'react';
import type { CurrencyCode, AlternativeKind } from './modelCatalogs';

/**
 * 실제 보유 자산을 기록하는 개인 포트폴리오 스토어.
 * 각 lot은 1회 매수 단위. 같은 종목을 여러 번 매수하면 여러 lot으로 저장.
 */

export type LotCategory = 'EQUITY' | 'BOND' | 'ALTERNATIVE' | 'CASH';

/** 주식·채권·대체(시장가) 공통 lot */
export interface AssetLot {
  id: string;
  category: 'EQUITY' | 'BOND' | 'ALTERNATIVE';
  symbol: string;             // 시장데이터 조회 가능한 티커 (없으면 빈문자열)
  displayName: string;
  buyDate: string;            // YYYY-MM-DD
  buyPrice: number;           // 1주당 매수가 (통화 기준)
  quantity: number;           // 보유 수량
  currency: CurrencyCode;     // 거래 통화
  /** 대체자산용: 부동산 등 시장데이터 없는 경우 */
  altKind?: AlternativeKind;
  /** 시장데이터 없는 자산용: 현재 평가액 (수동 갱신) */
  manualCurrentValue?: number;
  note?: string;
}

/** 현금 자산 (lot 개념 없이 통화별 잔액) */
export interface CashLot {
  id: string;
  currency: CurrencyCode;
  displayName: string;
  amount: number;             // 통화 기준 잔액
  annualRatePct: number;      // 예금 이자율 (참고용)
  note?: string;
}

export interface UserPortfolio {
  id: string;
  name: string;
  baseCurrency: CurrencyCode; // 평가 기준 통화 (기본 KRW)
  lots: AssetLot[];           // 주식 + 채권 + 대체 (대체는 시장가 종목만)
  cashLots: CashLot[];
  createdAt: string;
  updatedAt: string;
}

const STORAGE_KEY = 'backtest-user-portfolios';
const ACTIVE_KEY = 'backtest-user-portfolios-active';
const MAX_STORED = 20;

function loadAll(): UserPortfolio[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed as UserPortfolio[];
  } catch {
    return [];
  }
}

function saveAll(items: UserPortfolio[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(items.slice(-MAX_STORED)));
}

function loadActiveId(): string | null {
  return localStorage.getItem(ACTIVE_KEY);
}

function saveActiveId(id: string | null) {
  if (id) localStorage.setItem(ACTIVE_KEY, id);
  else localStorage.removeItem(ACTIVE_KEY);
}

export function newEmptyPortfolio(name = '내 포트폴리오'): UserPortfolio {
  const now = new Date().toISOString();
  return {
    id: crypto.randomUUID(),
    name,
    baseCurrency: 'KRW',
    lots: [],
    cashLots: [],
    createdAt: now,
    updatedAt: now,
  };
}

export function usePortfolioStore() {
  const [portfolios, setPortfolios] = useState<UserPortfolio[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    let items = loadAll();
    // 저장된 포트폴리오가 하나도 없을 때만 1번 자동 생성
    if (items.length === 0) {
      const fresh = newEmptyPortfolio('내 포트폴리오');
      items = [fresh];
      saveAll(items);
    }
    setPortfolios(items);
    const stored = loadActiveId();
    if (stored && items.some((p) => p.id === stored)) {
      setActiveId(stored);
    } else {
      const id = items[items.length - 1].id;
      setActiveId(id);
      saveActiveId(id);
    }
    setLoaded(true);
  }, []);

  const upsert = useCallback((p: UserPortfolio) => {
    const current = loadAll();
    const idx = current.findIndex((x) => x.id === p.id);
    const updated: UserPortfolio = { ...p, updatedAt: new Date().toISOString() };
    let next: UserPortfolio[];
    if (idx >= 0) {
      next = [...current];
      next[idx] = updated;
    } else {
      next = [...current, updated].slice(-MAX_STORED);
    }
    saveAll(next);
    setPortfolios(next);
    return updated.id;
  }, []);

  const remove = useCallback((id: string) => {
    const next = loadAll().filter((p) => p.id !== id);
    saveAll(next);
    setPortfolios(next);
    if (activeId === id) {
      const newActive = next.length > 0 ? next[next.length - 1].id : null;
      setActiveId(newActive);
      saveActiveId(newActive);
    }
  }, [activeId]);

  const selectActive = useCallback((id: string) => {
    setActiveId(id);
    saveActiveId(id);
  }, []);

  const activePortfolio = portfolios.find((p) => p.id === activeId) ?? null;

  return { portfolios, activePortfolio, activeId, loaded, upsert, remove, selectActive };
}
