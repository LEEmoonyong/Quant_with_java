import { useState, useEffect, useCallback } from 'react';
import type { BacktestResponseDto } from '../types';

export interface SavedExperiment {
  id: string;
  name: string;
  strategyType: string;
  params: Record<string, number | boolean>;
  result: BacktestResponseDto;
  createdAt: string;
}

const STORAGE_KEY = 'backtest-saved-experiments';
const MAX_STORED = 50;

function loadExperiments(): SavedExperiment[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function saveExperiments(experiments: SavedExperiment[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(experiments.slice(-MAX_STORED)));
}

export function useExperimentStore() {
  const [experiments, setExperiments] = useState<SavedExperiment[]>([]);

  useEffect(() => {
    setExperiments(loadExperiments());
  }, []);

  const addExperiment = useCallback(
    (exp: Omit<SavedExperiment, 'id' | 'createdAt'>) => {
      const newExp: SavedExperiment = {
        ...exp,
        id: crypto.randomUUID(),
        createdAt: new Date().toISOString(),
      };
      const next = [...loadExperiments(), newExp].slice(-MAX_STORED);
      saveExperiments(next);
      setExperiments(next);
      return newExp.id;
    },
    []
  );

  const addFromResult = useCallback(
    (result: BacktestResponseDto, strategyType: string, params: Record<string, number | boolean>, name?: string) => {
      return addExperiment({
        name: name ?? `${result.strategyName} ${new Date().toLocaleString('ko-KR')}`,
        strategyType,
        params,
        result,
      });
    },
    [addExperiment]
  );

  const removeExperiment = useCallback((id: string) => {
    const next = loadExperiments().filter((e) => e.id !== id);
    saveExperiments(next);
    setExperiments(next);
  }, []);

  const clearAll = useCallback(() => {
    saveExperiments([]);
    setExperiments([]);
  }, []);

  return { experiments, addFromResult, addExperiment, removeExperiment, clearAll };
}
