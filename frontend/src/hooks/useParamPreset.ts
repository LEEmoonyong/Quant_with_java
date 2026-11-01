import { useState, useEffect, useCallback } from 'react';
import type { BacktestConfigDto } from '../types';

export interface ParamPreset {
  id: string;
  name: string;
  strategyType: string;
  params: Record<string, unknown>;  // 단일 전략: number, COMPOSED: entryRule/exitRule/filters
  config?: BacktestConfigDto;
  createdAt: string;
}

const STORAGE_KEY = 'backtest-param-presets';

function loadPresets(): ParamPreset[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function savePresets(presets: ParamPreset[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(presets));
}

export function useParamPreset() {
  const [presets, setPresets] = useState<ParamPreset[]>([]);

  useEffect(() => {
    setPresets(loadPresets());
  }, []);

  const addPreset = useCallback((preset: Omit<ParamPreset, 'id' | 'createdAt'>) => {
    const newPreset: ParamPreset = {
      ...preset,
      id: crypto.randomUUID(),
      createdAt: new Date().toISOString(),
    };
    const next = [...loadPresets(), newPreset];
    savePresets(next);
    setPresets(next);
    return newPreset.id;
  }, []);

  const removePreset = useCallback((id: string) => {
    const next = loadPresets().filter((p) => p.id !== id);
    savePresets(next);
    setPresets(next);
  }, []);

  const loadPreset = useCallback((id: string): ParamPreset | null => {
    return loadPresets().find((p) => p.id === id) ?? null;
  }, []);

  return { presets, addPreset, removePreset, loadPreset };
}
