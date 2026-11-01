import { useEffect, useRef, useState, useCallback } from 'react';
import { api } from '../../api';
import type {
  PortfolioModel, EquityHolding, BondHolding, AlternativeHolding, CashHolding, RebalanceFrequency,
} from '../../hooks/useModelStore';
import {
  BOND_PRESETS, CURRENCY_PRESETS, ALTERNATIVE_PRESETS,
} from '../../hooks/modelCatalogs';
import type { SymbolInfo } from '../../types';

interface UserStrategyOption {
  id: string;
  name: string;
}

interface Props {
  model: PortfolioModel;
  userStrategies: UserStrategyOption[];
  onChange: (next: PortfolioModel) => void;
}

const REBALANCE_OPTIONS: { value: RebalanceFrequency; label: string }[] = [
  { value: 'NONE', label: '없음' },
  { value: 'MONTHLY', label: '월간' },
  { value: 'QUARTERLY', label: '분기' },
  { value: 'SEMI_ANNUAL', label: '반기' },
  { value: 'ANNUAL', label: '연간' },
];

const CATEGORY_META = {
  equity: { label: '주식', color: '#3b82f6' },
  bond: { label: '채권', color: '#22c55e' },
  alternative: { label: '대체', color: '#fbbf24' },
  cash: { label: '현금', color: '#94a3b8' },
} as const;

export function ModelBuilder({ model, userStrategies, onChange }: Props) {
  const update = (patch: Partial<PortfolioModel>) => onChange({ ...model, ...patch });

  const assetSum = model.equityPct + model.bondPct + model.alternativePct + model.cashPct;

  const sumWeight = (list: { weightPctWithinCategory: number }[]) =>
    list.reduce((a, s) => a + s.weightPctWithinCategory, 0);

  const normalizeCategory = (cat: 'equity' | 'bond' | 'alternative' | 'cash') => {
    if (cat === 'equity') {
      const list = model.equityHoldings;
      if (list.length === 0) return;
      const per = +(100 / list.length).toFixed(2);
      update({ equityHoldings: list.map((s) => ({ ...s, weightPctWithinCategory: per })) });
    } else if (cat === 'bond') {
      const list = model.bondHoldings;
      if (list.length === 0) return;
      const per = +(100 / list.length).toFixed(2);
      update({ bondHoldings: list.map((s) => ({ ...s, weightPctWithinCategory: per })) });
    } else if (cat === 'alternative') {
      const list = model.alternativeHoldings;
      if (list.length === 0) return;
      const per = +(100 / list.length).toFixed(2);
      update({ alternativeHoldings: list.map((s) => ({ ...s, weightPctWithinCategory: per })) });
    } else {
      const list = model.cashHoldings;
      if (list.length === 0) return;
      const per = +(100 / list.length).toFixed(2);
      update({ cashHoldings: list.map((s) => ({ ...s, weightPctWithinCategory: per })) });
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      {/* Model name */}
      <div>
        <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>모델 이름</label>
        <input
          type="text"
          value={model.name}
          onChange={(e) => update({ name: e.target.value })}
          placeholder="예: korea"
          style={{ width: '100%', padding: '6px 10px', fontSize: '0.9rem' }}
        />
      </div>

      {/* Asset allocation */}
      <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
          <h5 style={{ margin: 0, fontSize: '0.9rem' }}>자산군 비중 (합 100%)</h5>
          <span style={{
            fontSize: '0.8rem',
            color: Math.abs(assetSum - 100) < 0.5 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)',
            fontWeight: 600,
          }}>
            합계: {assetSum.toFixed(1)}%
          </span>
        </div>
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
          {([
            { key: 'equityPct', meta: CATEGORY_META.equity },
            { key: 'bondPct', meta: CATEGORY_META.bond },
            { key: 'alternativePct', meta: CATEGORY_META.alternative },
            { key: 'cashPct', meta: CATEGORY_META.cash },
          ] as const).map(({ key, meta }) => (
            <div key={key}>
              <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4, color: meta.color }}>{meta.label}</label>
              <div style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
                <input
                  type="number" min={0} max={100} step={1}
                  value={model[key]}
                  onChange={(e) => update({ [key]: parseFloat(e.target.value) || 0 } as Partial<PortfolioModel>)}
                  style={{ flex: 1, padding: '6px 10px', textAlign: 'right' }}
                />
                <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>%</span>
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Equity */}
      <EquityCategoryEditor
        model={model} userStrategies={userStrategies}
        onChange={update}
        sumWeight={sumWeight} normalize={() => normalizeCategory('equity')}
      />

      {/* Bond */}
      <BondCategoryEditor
        model={model} onChange={update}
        sumWeight={sumWeight} normalize={() => normalizeCategory('bond')}
      />

      {/* Alternative */}
      <AlternativeCategoryEditor
        model={model} onChange={update}
        sumWeight={sumWeight} normalize={() => normalizeCategory('alternative')}
      />

      {/* Cash */}
      <CashCategoryEditor
        model={model} onChange={update}
        sumWeight={sumWeight} normalize={() => normalizeCategory('cash')}
      />

      {/* Rebalance */}
      <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
        <label style={{ display: 'block', fontSize: '0.9rem', marginBottom: 6, fontWeight: 600 }}>리밸런싱 주기</label>
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {REBALANCE_OPTIONS.map((opt) => (
            <button
              key={opt.value}
              onClick={() => update({ rebalanceFrequency: opt.value })}
              style={{
                padding: '5px 14px', fontSize: '0.85rem',
                background: model.rebalanceFrequency === opt.value ? 'var(--accent)' : 'var(--surface-hover)',
                color: model.rebalanceFrequency === opt.value ? 'white' : 'inherit',
                border: '1px solid var(--border)', borderRadius: 6, cursor: 'pointer',
              }}
            >
              {opt.label}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}

// ─────────────── Equity (전략 + 종목 검색) ───────────────

function EquityCategoryEditor({
  model, userStrategies, onChange, sumWeight, normalize,
}: {
  model: PortfolioModel;
  userStrategies: UserStrategyOption[];
  onChange: (patch: Partial<PortfolioModel>) => void;
  sumWeight: (list: { weightPctWithinCategory: number }[]) => number;
  normalize: () => void;
}) {
  const list = model.equityHoldings;
  const sum = sumWeight(list);

  const [pickerMode, setPickerMode] = useState<'closed' | 'strategy' | 'symbol'>('closed');

  const addStrategy = (opt: UserStrategyOption) => {
    onChange({
      equityHoldings: [...list, {
        kind: 'STRATEGY', id: opt.id, displayName: opt.name, weightPctWithinCategory: 0,
      }],
    });
    setPickerMode('closed');
  };

  const addSymbol = (sym: SymbolInfo) => {
    onChange({
      equityHoldings: [...list, {
        kind: 'SYMBOL', id: sym.ticker,
        displayName: `${sym.ticker} - ${sym.name}`,
        weightPctWithinCategory: 0,
      }],
    });
    setPickerMode('closed');
  };

  const updateSlot = (idx: number, patch: Partial<EquityHolding>) => {
    const next = [...list]; next[idx] = { ...next[idx], ...patch };
    onChange({ equityHoldings: next });
  };
  const removeSlot = (idx: number) => {
    const next = [...list]; next.splice(idx, 1);
    onChange({ equityHoldings: next });
  };

  return (
    <CategoryShell title="주식 카테고리 — 전략·종목 비중 (합 100%)" color={CATEGORY_META.equity.color} sum={sum} onNormalize={normalize}>
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        {list.map((slot, i) => (
          <div key={i} style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <span style={{
              padding: '2px 8px', borderRadius: 4, fontSize: '0.7rem',
              background: slot.kind === 'STRATEGY' ? '#3b82f6' : '#a78bfa',
              color: 'white', fontWeight: 600,
            }}>
              {slot.kind === 'STRATEGY' ? '전략' : '종목'}
            </span>
            <span style={{ flex: 1, fontSize: '0.85rem', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {slot.displayName}
            </span>
            <WeightInput value={slot.weightPctWithinCategory} onChange={(v) => updateSlot(i, { weightPctWithinCategory: v })} />
            <RemoveBtn onClick={() => removeSlot(i)} />
          </div>
        ))}
      </div>

      <div style={{ display: 'flex', gap: 6, marginTop: 8 }}>
        <button
          onClick={() => setPickerMode(pickerMode === 'strategy' ? 'closed' : 'strategy')}
          style={addBtnStyle(pickerMode === 'strategy')}
        >
          + 전략 추가
        </button>
        <button
          onClick={() => setPickerMode(pickerMode === 'symbol' ? 'closed' : 'symbol')}
          style={addBtnStyle(pickerMode === 'symbol')}
        >
          + 종목 검색
        </button>
      </div>

      {pickerMode === 'strategy' && (
        <StrategyPicker strategies={userStrategies} usedIds={new Set(list.filter((s) => s.kind === 'STRATEGY').map((s) => s.id))} onPick={addStrategy} />
      )}
      {pickerMode === 'symbol' && (
        <SymbolPicker onPick={addSymbol} />
      )}
    </CategoryShell>
  );
}

// ─────────────── Bond (프리셋 스크롤 선택) ───────────────

function BondCategoryEditor({
  model, onChange, sumWeight, normalize,
}: {
  model: PortfolioModel;
  onChange: (patch: Partial<PortfolioModel>) => void;
  sumWeight: (list: { weightPctWithinCategory: number }[]) => number;
  normalize: () => void;
}) {
  const list = model.bondHoldings;
  const sum = sumWeight(list);
  const [showPicker, setShowPicker] = useState(false);

  const addPreset = (presetSymbol: string) => {
    const preset = BOND_PRESETS.find((b) => b.symbol === presetSymbol);
    if (!preset) return;
    if (list.some((h) => h.symbol === preset.symbol)) return;
    const next: BondHolding = {
      symbol: preset.symbol,
      displayName: preset.name,
      yieldPct: preset.yieldPct,
      weightPctWithinCategory: 0,
    };
    onChange({ bondHoldings: [...list, next] });
    setShowPicker(false);
  };

  const updateSlot = (idx: number, patch: Partial<BondHolding>) => {
    const next = [...list]; next[idx] = { ...next[idx], ...patch };
    onChange({ bondHoldings: next });
  };
  const removeSlot = (idx: number) => {
    const next = [...list]; next.splice(idx, 1);
    onChange({ bondHoldings: next });
  };

  return (
    <CategoryShell title="채권 카테고리 — 채권 ETF 비중 (합 100%)" color={CATEGORY_META.bond.color} sum={sum} onNormalize={normalize}>
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        {list.map((slot, i) => (
          <div key={i} style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <span style={{ fontFamily: 'var(--font-mono)', fontSize: '0.78rem', padding: '2px 6px', borderRadius: 4, background: 'var(--surface-hover)' }}>
              {slot.symbol}
            </span>
            <span style={{ flex: 1, fontSize: '0.85rem', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {slot.displayName}
            </span>
            <span style={{ fontSize: '0.75rem', color: '#22c55e', minWidth: 56, textAlign: 'right' }}>
              {slot.yieldPct.toFixed(2)}%
            </span>
            <WeightInput value={slot.weightPctWithinCategory} onChange={(v) => updateSlot(i, { weightPctWithinCategory: v })} />
            <RemoveBtn onClick={() => removeSlot(i)} />
          </div>
        ))}
      </div>

      <button onClick={() => setShowPicker(!showPicker)} style={{ ...addBtnStyle(showPicker), marginTop: 8 }}>
        + 채권 선택
      </button>

      {showPicker && (
        <div style={{
          marginTop: 8, maxHeight: 240, overflowY: 'auto',
          background: 'var(--surface-hover)', borderRadius: 6, border: '1px solid var(--border)',
        }}>
          {BOND_PRESETS.map((b) => {
            const used = list.some((h) => h.symbol === b.symbol);
            return (
              <div
                key={b.symbol}
                onClick={() => !used && addPreset(b.symbol)}
                style={{
                  display: 'flex', alignItems: 'center', gap: 8,
                  padding: '8px 10px', cursor: used ? 'not-allowed' : 'pointer',
                  opacity: used ? 0.45 : 1,
                  borderBottom: '1px solid var(--border)',
                  fontSize: '0.85rem',
                }}
              >
                <span style={{ fontFamily: 'var(--font-mono)', fontWeight: 600, minWidth: 50 }}>{b.symbol}</span>
                <span style={{ flex: 1 }}>{b.name}</span>
                {b.duration && (
                  <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)', padding: '1px 6px', background: 'var(--surface)', borderRadius: 3 }}>
                    {b.duration}
                  </span>
                )}
                <span style={{ color: '#22c55e', fontWeight: 600, minWidth: 56, textAlign: 'right' }}>
                  {b.yieldPct.toFixed(2)}%
                </span>
                {used && <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>추가됨</span>}
              </div>
            );
          })}
        </div>
      )}
    </CategoryShell>
  );
}

// ─────────────── Alternative (금/은/부동산) ───────────────

function AlternativeCategoryEditor({
  model, onChange, sumWeight, normalize,
}: {
  model: PortfolioModel;
  onChange: (patch: Partial<PortfolioModel>) => void;
  sumWeight: (list: { weightPctWithinCategory: number }[]) => number;
  normalize: () => void;
}) {
  const list = model.alternativeHoldings;
  const sum = sumWeight(list);
  const [showPicker, setShowPicker] = useState(false);

  const addPreset = (presetIdx: number) => {
    const preset = ALTERNATIVE_PRESETS[presetIdx];
    if (!preset) return;
    if (preset.symbol && list.some((h) => h.symbol === preset.symbol)) return;
    if (!preset.symbol && list.some((h) => h.kind === preset.kind && h.displayName === preset.name)) return;
    const next: AlternativeHolding = {
      kind: preset.kind,
      symbol: preset.symbol,
      displayName: preset.name,
      weightPctWithinCategory: 0,
      customAnnualReturnPct: preset.userDefinedReturn ? (preset.defaultAnnualReturnPct ?? 2.5) : undefined,
    };
    onChange({ alternativeHoldings: [...list, next] });
    setShowPicker(false);
  };

  const updateSlot = (idx: number, patch: Partial<AlternativeHolding>) => {
    const next = [...list]; next[idx] = { ...next[idx], ...patch };
    onChange({ alternativeHoldings: next });
  };
  const removeSlot = (idx: number) => {
    const next = [...list]; next.splice(idx, 1);
    onChange({ alternativeHoldings: next });
  };

  return (
    <CategoryShell title="대체 자산 — 금·은·부동산 등 (합 100%)" color={CATEGORY_META.alternative.color} sum={sum} onNormalize={normalize}>
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        {list.map((slot, i) => (
          <div key={i} style={{ display: 'flex', gap: 6, alignItems: 'center', flexWrap: 'wrap' }}>
            <span style={{
              padding: '2px 8px', borderRadius: 4, fontSize: '0.7rem',
              background: slot.kind === 'REAL_ESTATE' ? '#a78bfa' : '#fbbf24',
              color: 'white', fontWeight: 600,
            }}>
              {slot.kind}
            </span>
            <span style={{ flex: 1, fontSize: '0.85rem', minWidth: 120 }}>{slot.displayName}</span>
            {slot.kind === 'REAL_ESTATE' && (
              <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>연수익률</span>
                <input
                  type="number" step={0.1}
                  value={slot.customAnnualReturnPct ?? 2.5}
                  onChange={(e) => updateSlot(i, { customAnnualReturnPct: parseFloat(e.target.value) || 0 })}
                  style={{ width: 60, padding: '2px 4px', fontSize: '0.78rem', textAlign: 'right' }}
                />
                <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>%</span>
              </div>
            )}
            <WeightInput value={slot.weightPctWithinCategory} onChange={(v) => updateSlot(i, { weightPctWithinCategory: v })} />
            <RemoveBtn onClick={() => removeSlot(i)} />
          </div>
        ))}
      </div>

      <button onClick={() => setShowPicker(!showPicker)} style={{ ...addBtnStyle(showPicker), marginTop: 8 }}>
        + 대체 자산 선택
      </button>

      {showPicker && (
        <div style={{
          marginTop: 8, maxHeight: 220, overflowY: 'auto',
          background: 'var(--surface-hover)', borderRadius: 6, border: '1px solid var(--border)',
        }}>
          {ALTERNATIVE_PRESETS.map((a, idx) => {
            const used = a.symbol
              ? list.some((h) => h.symbol === a.symbol)
              : list.some((h) => h.kind === a.kind && h.displayName === a.name);
            return (
              <div
                key={idx}
                onClick={() => !used && addPreset(idx)}
                style={{
                  display: 'flex', alignItems: 'center', gap: 8,
                  padding: '8px 10px', cursor: used ? 'not-allowed' : 'pointer',
                  opacity: used ? 0.45 : 1,
                  borderBottom: '1px solid var(--border)',
                  fontSize: '0.85rem',
                }}
              >
                {a.symbol && (
                  <span style={{ fontFamily: 'var(--font-mono)', fontWeight: 600, minWidth: 50 }}>{a.symbol}</span>
                )}
                <span style={{ flex: 1 }}>{a.name}</span>
                <span style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>{a.description}</span>
                {used && <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>추가됨</span>}
              </div>
            );
          })}
        </div>
      )}
    </CategoryShell>
  );
}

// ─────────────── Cash (통화별) ───────────────

function CashCategoryEditor({
  model, onChange, sumWeight, normalize,
}: {
  model: PortfolioModel;
  onChange: (patch: Partial<PortfolioModel>) => void;
  sumWeight: (list: { weightPctWithinCategory: number }[]) => number;
  normalize: () => void;
}) {
  const list = model.cashHoldings;
  const sum = sumWeight(list);
  const [showPicker, setShowPicker] = useState(false);

  const addCurrency = (code: string) => {
    const preset = CURRENCY_PRESETS.find((c) => c.code === code);
    if (!preset) return;
    if (list.some((c) => c.currency === preset.code)) return;
    const next: CashHolding = {
      currency: preset.code,
      displayName: preset.name,
      annualRatePct: preset.annualRatePct,
      weightPctWithinCategory: 0,
    };
    onChange({ cashHoldings: [...list, next] });
    setShowPicker(false);
  };

  const updateSlot = (idx: number, patch: Partial<CashHolding>) => {
    const next = [...list]; next[idx] = { ...next[idx], ...patch };
    onChange({ cashHoldings: next });
  };
  const removeSlot = (idx: number) => {
    const next = [...list]; next.splice(idx, 1);
    onChange({ cashHoldings: next });
  };

  return (
    <CategoryShell title="현금 카테고리 — 통화별 비중 (합 100%, 기준통화 KRW)" color={CATEGORY_META.cash.color} sum={sum} onNormalize={normalize}>
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        {list.map((slot, i) => (
          <div key={i} style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <span style={{ fontFamily: 'var(--font-mono)', fontSize: '0.78rem', padding: '2px 6px', borderRadius: 4, background: 'var(--surface-hover)', minWidth: 44, textAlign: 'center' }}>
              {slot.currency}
            </span>
            <span style={{ flex: 1, fontSize: '0.85rem' }}>{slot.displayName}</span>
            <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
              <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>금리</span>
              <input
                type="number" step={0.1}
                value={slot.annualRatePct}
                onChange={(e) => updateSlot(i, { annualRatePct: parseFloat(e.target.value) || 0 })}
                style={{ width: 56, padding: '2px 4px', fontSize: '0.78rem', textAlign: 'right' }}
              />
              <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>%</span>
            </div>
            <WeightInput value={slot.weightPctWithinCategory} onChange={(v) => updateSlot(i, { weightPctWithinCategory: v })} />
            <RemoveBtn onClick={() => removeSlot(i)} />
          </div>
        ))}
      </div>

      <button onClick={() => setShowPicker(!showPicker)} style={{ ...addBtnStyle(showPicker), marginTop: 8 }}>
        + 통화 추가
      </button>

      {showPicker && (
        <div style={{
          marginTop: 8, maxHeight: 220, overflowY: 'auto',
          background: 'var(--surface-hover)', borderRadius: 6, border: '1px solid var(--border)',
        }}>
          {CURRENCY_PRESETS.map((c) => {
            const used = list.some((h) => h.currency === c.code);
            return (
              <div
                key={c.code}
                onClick={() => !used && addCurrency(c.code)}
                style={{
                  display: 'flex', alignItems: 'center', gap: 8,
                  padding: '8px 10px', cursor: used ? 'not-allowed' : 'pointer',
                  opacity: used ? 0.45 : 1,
                  borderBottom: '1px solid var(--border)',
                  fontSize: '0.85rem',
                }}
              >
                <span style={{ fontFamily: 'var(--font-mono)', fontWeight: 600, minWidth: 44 }}>{c.code}</span>
                <span style={{ flex: 1 }}>{c.name}</span>
                <span style={{ color: '#22c55e', fontWeight: 600, minWidth: 60, textAlign: 'right' }}>
                  {c.annualRatePct.toFixed(2)}%
                </span>
                {used && <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>추가됨</span>}
              </div>
            );
          })}
        </div>
      )}

      <div style={{ marginTop: 6, fontSize: '0.7rem', color: 'var(--text-muted)' }}>
        ℹ️ 백테스트 시 KRW 외 통화는 환율 변동(USD→KRW 등) + 일별 금리가 반영됩니다.
      </div>
    </CategoryShell>
  );
}

// ─────────────── 공통 부속 컴포넌트 ───────────────

function CategoryShell({
  title, color, sum, onNormalize, children,
}: {
  title: string;
  color: string;
  sum: number;
  onNormalize: () => void;
  children: React.ReactNode;
}) {
  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <h5 style={{ margin: 0, fontSize: '0.9rem', color }}>{title}</h5>
        <button
          onClick={onNormalize}
          style={{ padding: '3px 10px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
        >
          균등 분배
        </button>
      </div>
      {children}
      <div style={{ marginTop: 8, fontSize: '0.8rem', display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
        <span style={{ color: 'var(--text-muted)' }}>합계:</span>
        <strong style={{ color: Math.abs(sum - 100) < 0.5 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)' }}>
          {sum.toFixed(1)}%
        </strong>
      </div>
    </div>
  );
}

function WeightInput({ value, onChange }: { value: number; onChange: (v: number) => void }) {
  return (
    <>
      <input
        type="number" min={0} max={100} step={1}
        value={value}
        onChange={(e) => onChange(parseFloat(e.target.value) || 0)}
        style={{ width: 70, padding: '4px 6px', fontSize: '0.85rem', textAlign: 'right' }}
      />
      <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>%</span>
    </>
  );
}

function RemoveBtn({ onClick }: { onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      style={{ padding: '3px 8px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
    >
      ×
    </button>
  );
}

function addBtnStyle(active: boolean): React.CSSProperties {
  return {
    padding: '5px 12px', fontSize: '0.78rem',
    background: active ? 'var(--accent)' : 'var(--surface-hover)',
    color: active ? 'white' : 'inherit',
    border: '1px solid var(--border)', borderRadius: 6, cursor: 'pointer',
  };
}

function StrategyPicker({
  strategies, usedIds, onPick,
}: {
  strategies: UserStrategyOption[];
  usedIds: Set<string>;
  onPick: (s: UserStrategyOption) => void;
}) {
  if (strategies.length === 0) {
    return (
      <div style={{ marginTop: 8, padding: 10, background: 'var(--surface-hover)', borderRadius: 6, fontSize: '0.8rem', color: 'var(--text-muted)', textAlign: 'center' }}>
        먼저 전략을 생성하세요 (전략 생성 탭).
      </div>
    );
  }
  return (
    <div style={{
      marginTop: 8, maxHeight: 200, overflowY: 'auto',
      background: 'var(--surface-hover)', borderRadius: 6, border: '1px solid var(--border)',
    }}>
      {strategies.map((s) => {
        const used = usedIds.has(s.id);
        return (
          <div
            key={s.id}
            onClick={() => !used && onPick(s)}
            style={{
              padding: '8px 10px', cursor: used ? 'not-allowed' : 'pointer',
              opacity: used ? 0.45 : 1,
              borderBottom: '1px solid var(--border)',
              fontSize: '0.85rem', display: 'flex', justifyContent: 'space-between',
            }}
          >
            <span>{s.name}</span>
            {used && <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>추가됨</span>}
          </div>
        );
      })}
    </div>
  );
}

function SymbolPicker({ onPick }: { onPick: (s: SymbolInfo) => void }) {
  const [q, setQ] = useState('');
  const [list, setList] = useState<SymbolInfo[]>([]);
  const [loading, setLoading] = useState(false);
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const fetchList = useCallback(async (query: string) => {
    setLoading(true);
    try {
      if (!query.trim()) {
        const r = await api.getSymbols();
        setList(r.slice(0, 30));
      } else {
        const r = await api.searchSymbols(query);
        setList(r.slice(0, 30));
      }
    } catch {
      setList([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => fetchList(q), 200);
    return () => { if (debounceRef.current) clearTimeout(debounceRef.current); };
  }, [q, fetchList]);

  return (
    <div style={{ marginTop: 8, background: 'var(--surface-hover)', borderRadius: 6, border: '1px solid var(--border)' }}>
      <input
        type="text"
        value={q}
        onChange={(e) => setQ(e.target.value)}
        placeholder="티커 또는 종목명 검색 (예: AAPL, 삼성)"
        autoFocus
        style={{ width: '100%', padding: '8px 10px', fontSize: '0.85rem', background: 'transparent', border: 'none', borderBottom: '1px solid var(--border)' }}
      />
      <div style={{ maxHeight: 220, overflowY: 'auto' }}>
        {loading && <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>로딩 중...</div>}
        {!loading && list.length === 0 && <div style={{ padding: 10, fontSize: '0.8rem', color: 'var(--text-muted)' }}>검색 결과 없음</div>}
        {!loading && list.map((s) => (
          <div
            key={s.ticker}
            onClick={() => onPick(s)}
            style={{ padding: '8px 10px', cursor: 'pointer', fontSize: '0.85rem', borderBottom: '1px solid var(--border)' }}
          >
            <strong style={{ fontFamily: 'var(--font-mono)' }}>{s.ticker}</strong> {s.name}
            {s.exchange && <span style={{ marginLeft: 6, fontSize: '0.7rem', color: 'var(--text-muted)' }}>({s.exchange})</span>}
          </div>
        ))}
      </div>
    </div>
  );
}
