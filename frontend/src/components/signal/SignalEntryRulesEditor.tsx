import { useMemo } from 'react';
import { ENTRY_INDICATORS, getDefaultRule } from '../../config/indicatorSchema';
import { getEntryCategories, filterIndicatorsByCategory } from '../../config/ruleCategorySchema';
import type { RuleGroupDto, RuleDefinition } from '../../types';
import type { IndicatorOption } from '../../config/indicatorSchema';

/**
 * 시그널용 진입 규칙(매수 조건) 편집기.
 * 전략 빌더의 Rules와 동일한 인디케이터 스키마를 쓰되, Entry(매수 신호)만 다룬다.
 * 그룹 내 조건 AND, 그룹 간 OR.
 */
function genId(): string {
  return `sg-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`;
}

const entryCategories = getEntryCategories(ENTRY_INDICATORS);

function ConditionRow({ rule, onChange, onRemove }: {
  rule: RuleDefinition;
  onChange: (r: RuleDefinition) => void;
  onRemove: () => void;
}) {
  const currentOpt = ENTRY_INDICATORS.find((x: IndicatorOption) => x.id === rule.indicator);
  const currentCategoryId = currentOpt?.category ?? '';
  const filteredList = useMemo(
    () => filterIndicatorsByCategory(ENTRY_INDICATORS, currentCategoryId || null),
    [currentCategoryId]
  );
  const list = filteredList.length > 0 ? filteredList : ENTRY_INDICATORS;
  const opt = list.find((x) => x.id === rule.indicator) || list[0];

  const handleCategoryChange = (categoryId: string) => {
    const nextList = filterIndicatorsByCategory(ENTRY_INDICATORS, categoryId || null);
    const nextIndicators = nextList.length > 0 ? nextList : ENTRY_INDICATORS;
    const firstId = nextIndicators[0]?.id ?? 'RSI';
    onChange(getDefaultRule(firstId, 'entry'));
  };

  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, alignItems: 'center', padding: '0.5rem', background: 'var(--surface)', borderRadius: 8, marginBottom: 6 }}>
      <select value={currentCategoryId} onChange={(e) => handleCategoryChange(e.target.value)} style={{ minWidth: 130 }} title="카테고리">
        <option value="">전체</option>
        {entryCategories.map((c) => <option key={c.id} value={c.id}>{c.label}</option>)}
      </select>
      <select value={rule.indicator} onChange={(e) => onChange(getDefaultRule(e.target.value, 'entry'))} style={{ minWidth: 180 }}>
        {list.map((i) => <option key={i.id} value={i.id}>{i.label}</option>)}
      </select>
      {opt.params.map((p) => (
        <div key={p.key} style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
          <label style={{ fontSize: '0.75rem' }}>{p.label}</label>
          {p.type === 'checkbox' ? (
            <input type="checkbox" checked={Boolean(rule.params?.[p.key])}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: e.target.checked } })} />
          ) : p.type === 'select' ? (
            <select value={String(rule.params?.[p.key] ?? p.default)}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: e.target.value } })}>
              {p.options?.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
          ) : (
            <input type="number" value={Number(rule.params?.[p.key] ?? p.default)}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: parseFloat(e.target.value) || 0 } })}
              step={p.step ?? 1} style={{ width: 60 }} />
          )}
        </div>
      ))}
      {opt.conditions.length > 0 && (
        <select value={rule.condition ?? ''} onChange={(e) => onChange({ ...rule, condition: e.target.value })} style={{ minWidth: 100 }}>
          {opt.conditions.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
        </select>
      )}
      {rule.indicator === 'RSI' && (
        <input type="number" value={rule.value ?? 0}
          onChange={(e) => onChange({ ...rule, value: parseFloat(e.target.value) || 0 })} style={{ width: 60 }} />
      )}
      <button type="button" onClick={onRemove} style={{ marginLeft: 'auto', fontSize: '0.8rem' }}>삭제</button>
    </div>
  );
}

function GroupCard({ group, onChange, onRemove }: {
  group: RuleGroupDto;
  onChange: (g: RuleGroupDto) => void;
  onRemove: () => void;
}) {
  const addCondition = () => onChange({ ...group, conditions: [...group.conditions, getDefaultRule('RSI', 'entry')] });
  return (
    <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, marginBottom: '1rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <input type="text" value={group.name} onChange={(e) => onChange({ ...group, name: e.target.value })}
          placeholder="그룹 이름" style={{ flex: 1, maxWidth: 200, padding: '4px 8px' }} />
        <label style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '0.85rem' }}>
          <input type="checkbox" checked={group.enabled} onChange={(e) => onChange({ ...group, enabled: e.target.checked })} />
          사용
        </label>
        <button type="button" onClick={onRemove} style={{ fontSize: '0.8rem' }}>그룹 삭제</button>
      </div>
      <p style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 8 }}>
        그룹 내 조건은 AND, 그룹 간은 OR로 결합됩니다.
      </p>
      {group.conditions.map((r, i) => (
        <ConditionRow key={i} rule={r}
          onChange={(rule) => { const next = [...group.conditions]; next[i] = rule; onChange({ ...group, conditions: next }); }}
          onRemove={() => onChange({ ...group, conditions: group.conditions.filter((_, j) => j !== i) })} />
      ))}
      <button type="button" onClick={addCondition} style={{ marginTop: 4, fontSize: '0.85rem' }}>+ 조건 추가</button>
    </div>
  );
}

export function SignalEntryRulesEditor({ groups, onChange }: {
  groups: RuleGroupDto[];
  onChange: (g: RuleGroupDto[]) => void;
}) {
  const addGroup = () => onChange([
    ...groups,
    { id: genId(), name: `매수 그룹 ${groups.length + 1}`, enabled: true, conditions: [getDefaultRule('RSI', 'entry')] },
  ]);

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <span style={{ fontSize: '0.9rem' }}>매수 신호 그룹 (하나라도 만족하면 신호 발생)</span>
        <button type="button" onClick={addGroup} style={{ padding: '4px 12px' }}>+ 그룹 추가</button>
      </div>
      {groups.map((g, i) => (
        <GroupCard key={g.id} group={g}
          onChange={(updated) => { const next = [...groups]; next[i] = updated; onChange(next); }}
          onRemove={() => onChange(groups.filter((_, j) => j !== i))} />
      ))}
      {groups.length === 0 && <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>매수 신호 그룹을 추가하세요.</p>}
    </div>
  );
}
