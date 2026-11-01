import { useEffect, useState } from 'react';
import { api } from '../api';
import { useToast } from '../components/ui/Toast';
import { WizardStepValuation } from '../components/strategy-wizard/WizardStepValuation';
import { SignalEntryRulesEditor } from '../components/signal/SignalEntryRulesEditor';
import { getDefaultRule } from '../config/indicatorSchema';
import type { RuleGroupDto, ValuationStrategyGroup, SignalRequestDto, SignalDefinition } from '../types';

const STEPS = ['기업가치', '매수 규칙', '검토'] as const;

interface FormState {
  name: string;
  description: string;
  valuationStrategyGroups: ValuationStrategyGroup[];
  entryRuleGroups: RuleGroupDto[];
}

const EMPTY: FormState = {
  name: '',
  description: '',
  valuationStrategyGroups: [],
  entryRuleGroups: [
    { id: 'sg1', name: '매수 그룹 1', enabled: true, conditions: [getDefaultRule('RSI', 'entry')] },
  ],
};

export function SignalBuilderPage() {
  const toast = useToast();
  const [signals, setSignals] = useState<SignalDefinition[]>([]);
  const [open, setOpen] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [step, setStep] = useState(0);
  const [form, setForm] = useState<FormState>(EMPTY);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    api.getSignals().then(setSignals).catch(() => setSignals([]));
  }, [refresh]);

  const update = (patch: Partial<FormState>) => { setForm((f) => ({ ...f, ...patch })); setError(null); };

  const startNew = () => { setForm(EMPTY); setEditingId(null); setStep(0); setOpen(true); };

  const loadForEdit = async (id: string) => {
    try {
      const def = await api.getSignal(id);
      setForm({
        name: def.name,
        description: def.description ?? '',
        valuationStrategyGroups: def.valuationStrategyGroups ?? [],
        entryRuleGroups: def.entryRuleGroups?.length
          ? def.entryRuleGroups
          : EMPTY.entryRuleGroups,
      });
      setEditingId(id);
      setStep(0);
      setOpen(true);
    } catch {
      toast.error('시그널을 불러오지 못했습니다.');
    }
  };

  const rulesValid =
    form.entryRuleGroups.some((g) => g.enabled && g.conditions.length > 0);

  const save = async () => {
    if (!form.name.trim()) { setError('시그널 이름을 입력하세요.'); return; }
    if (!rulesValid) { setError('활성화된 매수 그룹에 조건이 1개 이상 필요합니다.'); return; }
    setSaving(true);
    setError(null);
    try {
      const payload: SignalRequestDto = {
        name: form.name.trim(),
        description: form.description.trim() || undefined,
        valuationStrategyGroups: form.valuationStrategyGroups,
        entryRuleGroups: form.entryRuleGroups,
      };
      if (editingId) await api.updateSignal(editingId, payload);
      else await api.saveSignal(payload);
      toast.success(editingId ? '시그널이 수정되었습니다.' : '시그널이 생성되었습니다.');
      setOpen(false);
      setEditingId(null);
      setForm(EMPTY);
      setRefresh((r) => r + 1);
    } catch (e) {
      setError(e instanceof Error ? e.message : '저장 실패');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="card">
      <h2>시그널 생성</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        기업가치 조건과 매수 규칙만으로 시그널을 정의합니다. (유니버스·리스크 관리 없음) 생성한 시그널은 스캐너에서 종목 탐색에 사용됩니다.
      </p>

      {!open && (
        <div style={{ marginBottom: '1rem', display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
          <button type="button" onClick={startNew} style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}>
            새 시그널
          </button>
          {signals.length > 0 && (
            <>
              <label style={{ fontSize: '0.85rem' }}>기존 시그널 불러오기</label>
              <select
                value=""
                onChange={(e) => { if (e.target.value) loadForEdit(e.target.value); e.target.value = ''; }}
                style={{ minWidth: 200 }}
              >
                <option value="">선택...</option>
                {signals.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </>
          )}
        </div>
      )}

      {open && (
        <div>
          <div style={{ display: 'flex', gap: 8, marginBottom: '1.5rem', flexWrap: 'wrap' }}>
            {STEPS.map((label, i) => (
              <span key={label} style={{
                padding: '6px 12px', borderRadius: 8,
                background: step === i ? 'var(--accent)' : 'var(--surface-hover)',
                color: step === i ? 'white' : 'var(--text-muted)', fontSize: '0.85rem',
              }}>
                {i + 1}. {label}
              </span>
            ))}
          </div>

          {step === 0 && (
            <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <WizardStepValuation
                valuationStrategyGroups={form.valuationStrategyGroups}
                onValuationStrategyGroupsChange={(g) => update({ valuationStrategyGroups: g })}
              />
            </div>
          )}

          {step === 1 && (
            <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <SignalEntryRulesEditor
                groups={form.entryRuleGroups}
                onChange={(g) => update({ entryRuleGroups: g })}
              />
              {!rulesValid && (
                <p style={{ marginTop: 8, fontSize: '0.85rem', color: 'var(--error)' }}>
                  활성화된 매수 그룹에 조건을 1개 이상 추가하세요.
                </p>
              )}
            </div>
          )}

          {step === 2 && (
            <>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>시그널 이름</label>
                <input type="text" value={form.name} onChange={(e) => update({ name: e.target.value })}
                  placeholder="예: RSI 과매도 반등" style={{ width: '100%', maxWidth: 300, padding: '6px 10px' }} />
              </div>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>설명 (선택)</label>
                <input type="text" value={form.description} onChange={(e) => update({ description: e.target.value })}
                  placeholder="시그널 설명" style={{ width: '100%', maxWidth: 400, padding: '6px 10px' }} />
              </div>
              <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, fontSize: '0.88rem' }}>
                <div style={{ marginBottom: 6 }}>
                  <strong>기업가치 조건:</strong>{' '}
                  {form.valuationStrategyGroups.reduce((s, g) => s + (g.conditions?.length ?? 0), 0)}개
                </div>
                <div>
                  <strong>매수 규칙:</strong>{' '}
                  {form.entryRuleGroups.filter((g) => g.enabled).length}개 그룹 ·{' '}
                  {form.entryRuleGroups.reduce((s, g) => s + g.conditions.length, 0)}개 조건
                </div>
              </div>
            </>
          )}

          {error && <div style={{ color: 'var(--error)', marginTop: 8 }}>{error}</div>}

          <div style={{ display: 'flex', gap: 8, marginTop: '1.5rem', flexWrap: 'wrap' }}>
            {step > 0 && (
              <button type="button" onClick={() => setStep((s) => s - 1)} style={{ padding: '8px 16px', background: 'var(--surface-hover)' }}>
                이전
              </button>
            )}
            {step < STEPS.length - 1 ? (
              <button type="button" onClick={() => setStep((s) => s + 1)}
                disabled={step === 1 && !rulesValid}
                style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}>
                다음
              </button>
            ) : (
              <button type="button" onClick={save} disabled={saving || !form.name.trim() || !rulesValid}
                style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}>
                {saving ? '저장 중...' : editingId ? '수정' : '저장'}
              </button>
            )}
            <button type="button" onClick={() => { setOpen(false); setEditingId(null); setForm(EMPTY); }}
              style={{ padding: '8px 16px', background: 'var(--surface-hover)' }}>
              취소
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
