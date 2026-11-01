import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { useToast } from '../ui/Toast';
import { useConfirm } from '../ui/ConfirmDialog';
import { ENTRY_INDICATORS, getDefaultRule } from '../../config/indicatorSchema';
import { RULE_CATEGORIES, filterIndicatorsByCategory } from '../../config/ruleCategorySchema';
import type { StrategyInfoDto, RuleDefinition, RuleGroupDto, UserStrategyRequestDto } from '../../types';

interface FormState {
  name: string;
  conditions: RuleDefinition[];
  takeProfitPct: number;
  stopLossPct: number;
  trailingStopPct: number;
}

const EMPTY_FORM: FormState = {
  name: '',
  conditions: [getDefaultRule('RSI', 'entry')],
  takeProfitPct: 15,
  stopLossPct: 5,
  trailingStopPct: 0,
};

export function BotStrategyTab() {
  const [strategies, setStrategies] = useState<StrategyInfoDto[]>([]);
  const [form, setForm] = useState<FormState>(EMPTY_FORM);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [category, setCategory] = useState('');
  const toast = useToast();
  const { confirm } = useConfirm();

  const refresh = useCallback(() => {
    api.getUserStrategies().then(setStrategies).catch(() => setStrategies([]));
  }, []);

  useEffect(() => { refresh(); }, [refresh]);

  const updateCondition = (i: number, next: RuleDefinition) => {
    setForm((f) => ({ ...f, conditions: f.conditions.map((c, j) => (j === i ? next : c)) }));
  };

  const addCondition = () => {
    setForm((f) => ({ ...f, conditions: [...f.conditions, getDefaultRule('RSI', 'entry')] }));
  };

  const removeCondition = (i: number) => {
    setForm((f) => ({ ...f, conditions: f.conditions.filter((_, j) => j !== i) }));
  };

  const startEdit = async (id: string) => {
    try {
      const def = await api.getUserStrategy(id);
      const conds = def.entryRuleGroups?.[0]?.conditions ?? def.entryRules ?? [];
      setForm({
        name: def.name,
        conditions: conds.length > 0 ? conds : [getDefaultRule('RSI', 'entry')],
        takeProfitPct: def.takeProfitPct ?? 15,
        stopLossPct: def.stopLossPct ?? 5,
        trailingStopPct: def.trailingStopPct ?? 0,
      });
      setEditingId(id);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '전략 로드 실패');
    }
  };

  const remove = async (id: string, name: string) => {
    const ok = await confirm({
      title: '전략 삭제',
      message: `"${name}" 전략을 삭제하시겠습니까?`,
      confirmLabel: '삭제',
      danger: true,
    });
    if (!ok) return;
    try {
      await api.deleteUserStrategy(id);
      toast.success('삭제되었습니다.');
      if (editingId === id) { setEditingId(null); setForm(EMPTY_FORM); }
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '삭제 실패');
    }
  };

  const confirmStrategy = async () => {
    if (!form.name.trim()) {
      toast.error('전략 이름을 입력하세요.');
      return;
    }
    if (form.conditions.length === 0) {
      toast.error('진입 조건을 1개 이상 추가하세요.');
      return;
    }
    setSaving(true);
    try {
      const entryGroup: RuleGroupDto = {
        id: 'e1',
        name: '진입 조건',
        enabled: true,
        conditions: form.conditions,
      };
      const payload: UserStrategyRequestDto = {
        name: form.name.trim(),
        description: '자동매매 봇 진입 전략',
        universe: { mode: 'SYMBOLS', symbols: [], sectors: [] },
        valuationStrategyGroups: [],
        entryRuleGroups: [entryGroup],
        exitRuleGroups: [],
        entryRules: [],
        exitRules: [],
        filters: [],
        stopLossPct: form.stopLossPct,
        takeProfitPct: form.takeProfitPct,
        trailingStopPct: form.trailingStopPct,
      };
      if (editingId) {
        await api.updateUserStrategy(editingId, payload);
        toast.success('전략이 수정되었습니다.');
      } else {
        await api.saveUserStrategy(payload);
        toast.success('전략이 확정되었습니다.');
      }
      setForm(EMPTY_FORM);
      setEditingId(null);
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '저장 실패');
    } finally {
      setSaving(false);
    }
  };

  const availableIndicators = filterIndicatorsByCategory(ENTRY_INDICATORS, category || null);

  return (
    <div className="flex flex-col gap-3">
      <div className="card">
        <h3 style={{ marginTop: 0 }}>
          {editingId ? '전략 수정' : '자동매매 진입 전략 만들기'}
        </h3>
        <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: 12 }}>
          기술적 지표로 진입 조건을 만들고, 익절·손절 라인을 설정한 뒤 [전략 확정]을 누르세요.
          확정한 전략은 잔고 탭에서 종목별 자동매매에 연결할 수 있습니다.
        </p>

        <div style={{ marginBottom: 12 }}>
          <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 4 }}>
            전략 이름
          </label>
          <input type="text" value={form.name}
                 onChange={(e) => setForm({ ...form, name: e.target.value })}
                 placeholder="예: RSI 과매도 반등 봇"
                 style={{ width: '100%', maxWidth: 340, padding: '6px 10px' }} />
        </div>

        {/* 진입 조건 */}
        <div style={{ marginBottom: 12 }}>
          <div className="flex items-center gap-2" style={{ marginBottom: 6 }}>
            <strong style={{ fontSize: '0.95rem' }}>진입 조건</strong>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>(모두 만족 시 진입 · AND)</span>
            <select value={category} onChange={(e) => setCategory(e.target.value)}
                    style={{ marginLeft: 'auto', fontSize: '0.85rem' }}>
              <option value="">전체 카테고리</option>
              {RULE_CATEGORIES.map((c) => (
                <option key={c.id} value={c.id}>{c.label}</option>
              ))}
            </select>
          </div>

          <div className="flex flex-col gap-2">
            {form.conditions.map((cond, i) => {
              const opt = ENTRY_INDICATORS.find((x) => x.id === cond.indicator) ?? ENTRY_INDICATORS[0];
              return (
                <div key={i} className="flex flex-wrap items-center gap-2"
                     style={{ border: '1px solid var(--border)', borderRadius: 8, padding: '8px 12px' }}>
                  <select value={cond.indicator}
                          onChange={(e) => updateCondition(i, getDefaultRule(e.target.value, 'entry'))}
                          style={{ minWidth: 200 }}>
                    {availableIndicators.map((ind) => (
                      <option key={ind.id} value={ind.id}>{ind.label}</option>
                    ))}
                  </select>

                  {opt.conditions.length > 0 && (
                    <select value={cond.condition ?? ''}
                            onChange={(e) => updateCondition(i, { ...cond, condition: e.target.value })}>
                      {opt.conditions.map((c) => (
                        <option key={c.value} value={c.value}>{c.label}</option>
                      ))}
                    </select>
                  )}

                  {(opt.needsValue || cond.value != null) && (
                    <input type="number" step="any" value={cond.value ?? 0}
                           onChange={(e) => updateCondition(i, { ...cond, value: parseFloat(e.target.value) || 0 })}
                           style={{ width: 80 }} />
                  )}

                  {opt.params.map((p) => (
                    <label key={p.key} className="flex items-center gap-1" style={{ fontSize: '0.8rem' }}>
                      <span style={{ color: 'var(--text-muted)' }}>{p.label}</span>
                      <input type="number" step="any"
                             value={Number(cond.params?.[p.key] ?? p.default)}
                             onChange={(e) => updateCondition(i, {
                               ...cond,
                               params: { ...cond.params, [p.key]: parseFloat(e.target.value) || 0 },
                             })}
                             style={{ width: 64 }} />
                    </label>
                  ))}

                  {form.conditions.length > 1 && (
                    <button type="button" onClick={() => removeCondition(i)}
                            style={{ marginLeft: 'auto', fontSize: '0.8rem', padding: '4px 10px' }}>
                      삭제
                    </button>
                  )}
                </div>
              );
            })}
          </div>
          <button type="button" onClick={addCondition} style={{ marginTop: 8, padding: '6px 14px', fontSize: '0.85rem' }}>
            + 조건 추가
          </button>
        </div>

        {/* 익절 / 손절 */}
        <div style={{ marginBottom: 12 }}>
          <strong style={{ fontSize: '0.95rem', display: 'block', marginBottom: 6 }}>익절 · 손절 라인</strong>
          <div className="flex flex-wrap gap-4">
            <label className="flex flex-col gap-1">
              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>익절 (%)</span>
              <input type="number" step="0.5" min={0} value={form.takeProfitPct}
                     onChange={(e) => setForm({ ...form, takeProfitPct: parseFloat(e.target.value) || 0 })}
                     style={{ width: 90 }} />
            </label>
            <label className="flex flex-col gap-1">
              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>손절 (%)</span>
              <input type="number" step="0.5" min={0} value={form.stopLossPct}
                     onChange={(e) => setForm({ ...form, stopLossPct: parseFloat(e.target.value) || 0 })}
                     style={{ width: 90 }} />
            </label>
            <label className="flex flex-col gap-1">
              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>트레일링 스탑 (%)</span>
              <input type="number" step="0.5" min={0} value={form.trailingStopPct}
                     onChange={(e) => setForm({ ...form, trailingStopPct: parseFloat(e.target.value) || 0 })}
                     style={{ width: 110 }} />
            </label>
          </div>
        </div>

        <div className="flex gap-2">
          <button type="button" onClick={confirmStrategy} disabled={saving}
                  style={{ padding: '10px 24px', background: 'var(--accent)', color: 'white', fontWeight: 600 }}>
            {saving ? '저장 중...' : editingId ? '수정 확정' : '전략 확정'}
          </button>
          {editingId && (
            <button type="button" onClick={() => { setEditingId(null); setForm(EMPTY_FORM); }}
                    style={{ padding: '10px 20px' }}>
              취소
            </button>
          )}
        </div>
      </div>

      {/* 저장된 전략 목록 */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>저장된 전략 ({strategies.length})</h3>
        {strategies.length === 0 ? (
          <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>
            아직 확정한 전략이 없습니다.
          </p>
        ) : (
          <div className="flex flex-col gap-2">
            {strategies.map((s) => (
              <div key={s.id} className="flex flex-wrap items-center gap-3"
                   style={{ border: '1px solid var(--border)', borderRadius: 10, padding: '10px 14px' }}>
                <div>
                  <strong>{s.name}</strong>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{s.description}</div>
                </div>
                <div style={{ marginLeft: 'auto', display: 'flex', gap: 8 }}>
                  <button type="button" onClick={() => startEdit(s.id)} style={{ padding: '6px 14px' }}>
                    수정
                  </button>
                  <button type="button" onClick={() => remove(s.id, s.name)} style={{ padding: '6px 14px' }}>
                    삭제
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
