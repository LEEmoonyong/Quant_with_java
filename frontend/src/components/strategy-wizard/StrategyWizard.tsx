import { useState, useCallback } from 'react';
import { WizardStepUniverse } from './WizardStepUniverse';
import { WizardStepRules } from './WizardStepRules';
import { WizardStepRisk } from './WizardStepRisk';
import { WizardStepReview } from './WizardStepReview';
import { getDefaultRule } from '../../config/indicatorSchema';
import type {
  UserStrategyRequestDto,
  UniverseDto,
  RuleGroupDto,
  RiskManagementDto,
  ValuationStrategyGroup,
} from '../../types';

// 기업가치는 별도 단계가 아니라 Rules 안의 '기업가치' 카테고리로 통합되었다.
// (PER 등은 주가 연동이라 봉마다 값이 변하므로 진입/청산 타이밍 조건으로 쓴다)
const STEPS = ['유니버스', 'Rules', '리스크', '검토'] as const;

const DEFAULT_UNIVERSE: UniverseDto = { mode: 'SYMBOLS', symbols: [], sectors: [] };
const DEFAULT_RISK: RiskManagementDto = { stopLossPercent: 5, takeProfitPercent: 15, trailingStopPercent: 0 };

export interface WizardFormState {
  name: string;
  description: string;
  universe: UniverseDto;
  valuationStrategyGroups: ValuationStrategyGroup[];
  entryRuleGroups: RuleGroupDto[];
  exitRuleGroups: RuleGroupDto[];
  riskManagement: RiskManagementDto;
}

const EMPTY_WIZARD_STATE: WizardFormState = {
  name: '',
  description: '',
  universe: DEFAULT_UNIVERSE,
  valuationStrategyGroups: [],
  entryRuleGroups: [
    { id: 'e1', name: 'Entry 그룹 1', enabled: true, conditions: [getDefaultRule('RSI', 'entry')] },
  ],
  exitRuleGroups: [
    { id: 'x1', name: 'Exit 그룹 1', enabled: true, conditions: [getDefaultRule('STOP_LOSS', 'exit')] },
  ],
  riskManagement: DEFAULT_RISK,
};

interface StrategyWizardProps {
  initial?: Partial<WizardFormState> | null;
  editingId: string | null;
  onSave: (payload: UserStrategyRequestDto) => Promise<void>;
  onCancel: () => void;
}

export function StrategyWizard({ initial, editingId, onSave, onCancel }: StrategyWizardProps) {
  const [step, setStep] = useState(0);
  const [form, setForm] = useState<WizardFormState>(() => ({
    ...EMPTY_WIZARD_STATE,
    ...initial,
    universe: {
      ...(EMPTY_WIZARD_STATE.universe ?? DEFAULT_UNIVERSE),
      ...(initial?.universe ?? {}),
      mode:
        !initial?.universe?.mode || !((['SYMBOLS','SECTOR','SECTORS','INDUSTRIES'] as const).includes(initial.universe.mode as UniverseDto['mode']))
          ? 'SYMBOLS'
          : (initial.universe.mode as UniverseDto['mode']),
    },
  }));
  const [stepValid, setStepValid] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const update = useCallback((patch: Partial<WizardFormState>) => {
    setForm((f) => ({ ...f, ...patch }));
    setError(null);
  }, []);

  const canNext = step === 0 ? stepValid : true;
  const canPrev = step > 0;

  const handleNext = () => {
    if (step < STEPS.length - 1) {
      setStep((s) => s + 1);
    }
  };

  const handlePrev = () => {
    if (step > 0) setStep((s) => s - 1);
  };

  // Rule은 선택 사항이다. 그룹을 아예 안 만들어도 되지만, 만든 그룹은 비어 있으면 안 된다.
  const rulesValid =
    form.entryRuleGroups.every((g) => g.conditions.length > 0) &&
    form.exitRuleGroups.every((g) => g.conditions.length > 0);

  // Rule을 하나도 안 넣은 경우 = 선별된 종목 매수 후 보유
  const noRules = form.entryRuleGroups.length === 0 && form.exitRuleGroups.length === 0;

  const handleSave = async () => {
    if (!form.name.trim()) {
      setError('전략 이름을 입력하세요.');
      return;
    }
    if (!rulesValid) {
      setError('추가한 Entry/Exit 그룹에는 조건이 1개 이상 필요합니다. (그룹을 지우면 조건 없이 저장할 수 있습니다)');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const payload: UserStrategyRequestDto = {
        name: form.name.trim(),
        description: form.description.trim() || undefined,
        universe: form.universe,
        valuationStrategyGroups: form.valuationStrategyGroups,
        entryRuleGroups: form.entryRuleGroups,
        exitRuleGroups: form.exitRuleGroups,
        entryRules: [],
        exitRules: [],
        filters: [],
        stopLossPct: form.riskManagement.stopLossPercent,
        takeProfitPct: form.riskManagement.takeProfitPercent,
        trailingStopPct: form.riskManagement.trailingStopPercent,
      };
      await onSave(payload);
    } catch (e) {
      setError(e instanceof Error ? e.message : '저장 실패');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <div style={{ display: 'flex', gap: 8, marginBottom: '1.5rem', flexWrap: 'wrap' }}>
        {STEPS.map((label, i) => (
          <span
            key={label}
            style={{
              padding: '6px 12px',
              borderRadius: 8,
              background: step === i ? 'var(--accent)' : 'var(--surface-hover)',
              color: step === i ? 'white' : 'var(--text-muted)',
              fontSize: '0.85rem',
            }}
          >
            {i + 1}. {label}
          </span>
        ))}
      </div>

      {step === 0 && (
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <WizardStepUniverse
            value={form.universe}
            onChange={(u) => update({ universe: u })}
            onValidate={setStepValid}
          />
        </div>
      )}

      {step === 1 && (
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <WizardStepRules
            entryRuleGroups={form.entryRuleGroups}
            exitRuleGroups={form.exitRuleGroups}
            onEntryGroupsChange={(g) => update({ entryRuleGroups: g })}
            onExitGroupsChange={(g) => update({ exitRuleGroups: g })}
          />
          {!rulesValid && (
            <p style={{ marginTop: 8, fontSize: '0.85rem', color: 'var(--error)' }}>
              추가한 그룹에는 조건이 1개 이상 필요합니다. 조건을 넣거나 그룹을 삭제해주세요.
            </p>
          )}
          {rulesValid && noRules && (
            <p style={{ marginTop: 8, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
              Rules는 선택 사항입니다. 지금처럼 비워두면 <strong>기업가치·유니버스 조건으로 선별된 종목을 매수 후 보유</strong>합니다.
              (손절·익절·트레일링스탑은 다음 단계의 리스크 설정이 그대로 적용됩니다)
            </p>
          )}
        </div>
      )}

      {step === 2 && (
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <WizardStepRisk
            value={form.riskManagement}
            onChange={(r) => update({ riskManagement: r })}
          />
        </div>
      )}

      {step === 3 && (
        <>
          <div style={{ marginBottom: '1rem' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>전략 이름</label>
            <input
              type="text"
              value={form.name}
              onChange={(e) => update({ name: e.target.value })}
              placeholder="예: RSI Reversion"
              style={{ width: '100%', maxWidth: 300, padding: '6px 10px' }}
            />
          </div>
          <div style={{ marginBottom: '1rem' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>설명 (선택)</label>
            <input
              type="text"
              value={form.description}
              onChange={(e) => update({ description: e.target.value })}
              placeholder="전략 설명"
              style={{ width: '100%', maxWidth: 400, padding: '6px 10px' }}
            />
          </div>
          <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, marginBottom: '1rem' }}>
            <WizardStepReview
              name={form.name}
              description={form.description}
              universe={form.universe}
              valuationStrategyGroups={form.valuationStrategyGroups}
              entryRuleGroups={form.entryRuleGroups}
              exitRuleGroups={form.exitRuleGroups}
              stopLossPercent={form.riskManagement.stopLossPercent}
              takeProfitPercent={form.riskManagement.takeProfitPercent}
              trailingStopPercent={form.riskManagement.trailingStopPercent}
            />
          </div>
        </>
      )}

      {error && <div style={{ color: 'var(--error)', marginTop: 8 }}>{error}</div>}

      <div style={{ display: 'flex', gap: 8, marginTop: '1.5rem', flexWrap: 'wrap' }}>
        {step < STEPS.length - 1 ? (
          <>
            <button type="button" onClick={handlePrev} disabled={!canPrev} style={{ padding: '8px 16px', background: 'var(--surface-hover)' }}>
              이전
            </button>
            <button
              type="button"
              onClick={handleNext}
              disabled={
                (step === 0 && !canNext) ||
                (step === 1 && !rulesValid)
              }
              style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}
            >
              다음
            </button>
          </>
        ) : (
          <>
            <button type="button" onClick={handlePrev} style={{ padding: '8px 16px', background: 'var(--surface-hover)' }}>
              이전
            </button>
            <button
              type="button"
              onClick={handleSave}
              disabled={saving || !form.name.trim() || !rulesValid}
              style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}
            >
              {saving ? '저장 중...' : editingId ? '수정' : '저장'}
            </button>
          </>
        )}
        <button type="button" onClick={onCancel} style={{ padding: '8px 16px', background: 'var(--surface-hover)' }}>
          취소
        </button>
      </div>
    </div>
  );
}
