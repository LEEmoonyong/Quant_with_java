import { useState, useEffect, useCallback } from 'react';
import type { BacktestResponseDto } from '../types';

export interface SavedComparison {
  id: string;
  title: string;
  results: BacktestResponseDto[];
  strategyNames: string[];
  metadata: {
    symbol?: string;
    timeframe: string;
    startDate: string;
    endDate: string;
    initialCapital: number;
  };
  createdAt: string;
}

const STORAGE_KEY = 'backtest-saved-comparisons';
const MAX_STORED = 30;

function load(): SavedComparison[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function save(items: SavedComparison[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(items.slice(-MAX_STORED)));
}

export function useComparisonStore() {
  const [comparisons, setComparisons] = useState<SavedComparison[]>([]);

  useEffect(() => {
    setComparisons(load());
  }, []);

  const addComparison = useCallback(
    (comp: Omit<SavedComparison, 'id' | 'createdAt'>) => {
      const item: SavedComparison = {
        ...comp,
        id: crypto.randomUUID(),
        createdAt: new Date().toISOString(),
      };
      const next = [...load(), item].slice(-MAX_STORED);
      save(next);
      setComparisons(next);
      return item.id;
    },
    [],
  );

  const removeComparison = useCallback((id: string) => {
    const next = load().filter((c) => c.id !== id);
    save(next);
    setComparisons(next);
  }, []);

  const clearAll = useCallback(() => {
    save([]);
    setComparisons([]);
  }, []);

  return { comparisons, addComparison, removeComparison, clearAll };
}
