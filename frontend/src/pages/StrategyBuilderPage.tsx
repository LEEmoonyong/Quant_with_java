import { useState, useEffect } from 'react';
import { api } from '../api';
import { StrategyWizard, type WizardFormState } from '../components/strategy-wizard/StrategyWizard';
import { migrateValuationFiltersToStrategyGroups } from '../config/valuationSchema';
import type { UserStrategyDefinition, UserStrategyRequestDto, UniverseDto, UniverseMode } from '../types';

const DEFAULT_UNIVERSE: UniverseDto = { mode: 'SYMBOLS', symbols: [], sectors: [] };

function migrateUniverseMode(u?: UniverseDto | null): UniverseDto {
  const value = u ?? DEFAULT_UNIVERSE;
  const safeMode: UniverseMode =
    (!value.mode || !((['SYMBOLS','SECTOR','SECTORS','INDUSTRIES'] as const).includes(value.mode as UniverseMode))) ? 'SYMBOLS' : (value.mode as UniverseMode);
  return { ...value, mode: safeMode };
}

function definitionToWizardState(def: UserStrategyDefinition): Partial<WizardFormState> {
  const entryRuleGroups = def.entryRuleGroups?.length
    ? def.entryRuleGroups
    : def.entryRules?.length
      ? [{ id: 'e1', name: 'Entry 그룹 1', enabled: true, conditions: def.entryRules }]
      : [{ id: 'e1', name: 'Entry 그룹 1', enabled: true, conditions: [] }];
  const exitRuleGroups = def.exitRuleGroups?.length
    ? def.exitRuleGroups
    : def.exitRules?.length
      ? [{ id: 'x1', name: 'Exit 그룹 1', enabled: true, conditions: def.exitRules }]
      : [{ id: 'x1', name: 'Exit 그룹 1', enabled: true, conditions: [] }];

  const valuationStrategyGroups =
    def.valuationStrategyGroups != null && def.valuationStrategyGroups.length > 0
      ? def.valuationStrategyGroups
      : migrateValuationFiltersToStrategyGroups(def.valuationFilters, def.valuationCombine);

  return {
    name: def.name,
    description: def.description ?? '',
    universe: migrateUniverseMode(def.universe),
    valuationStrategyGroups,
    entryRuleGroups,
    exitRuleGroups,
    riskManagement: def.riskManagement ?? {
      stopLossPercent: def.stopLossPct ?? 5,
      takeProfitPercent: def.takeProfitPct ?? 15,
      trailingStopPercent: def.trailingStopPct ?? 0,
    },
  };
}

export function StrategyBuilderPage() {
  const [userStrategies, setUserStrategies] = useState<{ id: string; name: string }[]>([]);
  const [wizardOpen, setWizardOpen] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [initialState, setInitialState] = useState<Partial<WizardFormState> | null>(null);
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    api.getUserStrategies().then((list) => {
      setUserStrategies(list.map((s) => ({ id: s.id, name: s.name })));
    }).catch(() => {});
  }, [saved]);

  const loadForEdit = async (id: string) => {
    try {
      const def = await api.getUserStrategy(id);
      setInitialState(definitionToWizardState(def));
      setEditingId(id);
      setWizardOpen(true);
    } catch {
      setInitialState(null);
      setEditingId(null);
    }
  };

  const handleSave = async (payload: UserStrategyRequestDto) => {
    if (editingId) {
      await api.updateUserStrategy(editingId, payload);
    } else {
      await api.saveUserStrategy(payload);
    }
    setSaved(true);
    setWizardOpen(false);
    setEditingId(null);
    setInitialState(null);
  };

  const handleCancel = () => {
    setWizardOpen(false);
    setEditingId(null);
    setInitialState(null);
  };

  return (
    <div className="card">
      <h2>전략 생성 (Strategy Builder)</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-secondary)', marginBottom: '1rem' }}>
        단계별 Wizard로 유니버스 → Rules → 리스크를 설정하고 저장할 수 있습니다.
        기업가치(PER 등)는 Rules의 &apos;기업가치&apos; 카테고리에서 진입/청산 타이밍 조건으로 설정합니다.
      </p>

      {!wizardOpen && (
        <div style={{ marginBottom: '1rem', display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
          <button
            type="button"
            onClick={() => {
              setInitialState(null);
              setEditingId(null);
              setWizardOpen(true);
            }}
            style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}
          >
            새 전략
          </button>
          {userStrategies.length > 0 && (
            <>
              <label style={{ fontSize: '0.85rem' }}>기존 전략 불러오기</label>
              <select
                value={editingId ?? ''}
                onChange={(e) => {
                  const id = e.target.value;
                  if (id) loadForEdit(id);
                  e.target.value = '';
                }}
                style={{ minWidth: 200 }}
              >
                <option value="">선택...</option>
                {userStrategies.map((s) => (
                  <option key={s.id} value={s.id}>{s.name}</option>
                ))}
              </select>
            </>
          )}
        </div>
      )}

      {wizardOpen && (
        <StrategyWizard
          initial={initialState}
          editingId={editingId}
          onSave={handleSave}
          onCancel={handleCancel}
        />
      )}

      {saved && !wizardOpen && (
        <div style={{ color: 'var(--success)', fontSize: '0.9rem', marginTop: 8 }}>저장되었습니다.</div>
      )}
    </div>
  );
}
