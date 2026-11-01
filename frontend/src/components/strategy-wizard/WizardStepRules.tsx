import { useState, useMemo } from 'react';
import { ENTRY_INDICATORS, EXIT_INDICATORS, getDefaultRule } from '../../config/indicatorSchema';
import {
  getEntryCategories,
  getExitCategories,
  filterIndicatorsByCategory,
} from '../../config/ruleCategorySchema';
import type { RuleGroupDto, RuleDefinition } from '../../types';
import type { IndicatorOption } from '../../config/indicatorSchema';

function genId(): string {
  return `g-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`;
}

interface WizardStepRulesProps {
  entryRuleGroups: RuleGroupDto[];
  exitRuleGroups: RuleGroupDto[];
  onEntryGroupsChange: (g: RuleGroupDto[]) => void;
  onExitGroupsChange: (g: RuleGroupDto[]) => void;
}

function RuleConditionRow({
  rule,
  schemaKey,
  categories,
  allIndicators,
  onChange,
  onRemove,
}: {
  rule: RuleDefinition;
  schemaKey: 'entry' | 'exit';
  categories: { id: string; label: string }[];
  allIndicators: IndicatorOption[];
  onChange: (r: RuleDefinition) => void;
  onRemove: () => void;
}) {
  const currentOpt = allIndicators.find((x) => x.id === rule.indicator);
  const currentCategoryId = currentOpt?.category ?? '';
  const filteredList = useMemo(
    () => filterIndicatorsByCategory(allIndicators, currentCategoryId || null),
    [allIndicators, currentCategoryId]
  );
  const list = filteredList.length > 0 ? filteredList : allIndicators;
  const opt = list.find((x) => x.id === rule.indicator) || list[0];

  const handleCategoryChange = (categoryId: string) => {
    const nextList = filterIndicatorsByCategory(allIndicators, categoryId || null);
    const nextIndicators = nextList.length > 0 ? nextList : allIndicators;
    const firstId = nextIndicators[0]?.id ?? (schemaKey === 'entry' ? 'RSI' : 'STOP_LOSS');
    onChange(getDefaultRule(firstId, schemaKey));
  };

  return (
    <div
      style={{
        display: 'flex',
        flexWrap: 'wrap',
        gap: 8,
        alignItems: 'center',
        padding: '0.5rem',
        background: 'var(--surface)',
        borderRadius: 8,
        marginBottom: 6,
      }}
    >
      <select
        value={currentCategoryId}
        onChange={(e) => handleCategoryChange(e.target.value)}
        style={{ minWidth: 130 }}
        title="카테고리"
      >
        <option value="">전체</option>
        {categories.map((c) => (
          <option key={c.id} value={c.id}>
            {c.label}
          </option>
        ))}
      </select>
      <select
        value={rule.indicator}
        onChange={(e) => onChange(getDefaultRule(e.target.value, schemaKey))}
        style={{ minWidth: 180 }}
      >
        {list.map((i) => (
          <option key={i.id} value={i.id}>
            {i.label}
          </option>
        ))}
      </select>
      {opt.params.map((p) => (
        <div key={p.key} style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
          <label style={{ fontSize: '0.75rem' }}>{p.label}</label>
          {p.type === 'checkbox' ? (
            <input
              type="checkbox"
              checked={Boolean(rule.params?.[p.key])}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: e.target.checked } })}
            />
          ) : p.type === 'select' ? (
            <select
              value={String(rule.params?.[p.key] ?? p.default)}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: e.target.value } })}
            >
              {p.options?.map((o) => (
                <option key={o.value} value={o.value}>{o.label}</option>
              ))}
            </select>
          ) : (
            <input
              type="number"
              value={Number(rule.params?.[p.key] ?? p.default)}
              onChange={(e) => onChange({ ...rule, params: { ...rule.params, [p.key]: parseFloat(e.target.value) || 0 } })}
              step={p.step ?? 1}
              style={{ width: 60 }}
            />
          )}
        </div>
      ))}
      {opt.conditions.length > 0 && (
        <select
          value={rule.condition ?? ''}
          onChange={(e) => onChange({ ...rule, condition: e.target.value })}
          style={{ minWidth: 100 }}
        >
          {opt.conditions.map((c) => (
            <option key={c.value} value={c.value}>
              {c.label}
            </option>
          ))}
        </select>
      )}
      {/* 임계값 입력: 스키마에 needsValue가 있거나, 값을 쓰는 기존 지표들 */}
      {(opt.needsValue
        || rule.indicator === 'RSI' || rule.indicator === 'STOP_LOSS'
        || rule.indicator === 'TAKE_PROFIT' || rule.indicator === 'TRAILING_STOP') && (
        <input
          type="number"
          step="any"
          value={rule.value ?? 0}
          onChange={(e) => onChange({ ...rule, value: parseFloat(e.target.value) || 0 })}
          style={{ width: 80 }}
          title={opt.valueLabel ?? '임계값'}
        />
      )}
      {opt.needsValue && opt.valueLabel && (
        <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>{opt.valueLabel}</span>
      )}
      <button type="button" onClick={onRemove} style={{ marginLeft: 'auto', fontSize: '0.8rem' }}>
        삭제
      </button>
    </div>
  );
}

const entryCategories = getEntryCategories(ENTRY_INDICATORS);
const exitCategories = getExitCategories(EXIT_INDICATORS);

function RuleGroupCard({
  group,
  schemaKey,
  onChange,
  onRemove,
}: {
  group: RuleGroupDto;
  schemaKey: 'entry' | 'exit';
  onChange: (g: RuleGroupDto) => void;
  onRemove: () => void;
}) {
  const addCondition = () => {
    const def = schemaKey === 'entry' ? getDefaultRule('RSI', 'entry') : getDefaultRule('STOP_LOSS', 'exit');
    onChange({ ...group, conditions: [...group.conditions, def] });
  };

  return (
    <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, marginBottom: '1rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <input
          type="text"
          value={group.name}
          onChange={(e) => onChange({ ...group, name: e.target.value })}
          placeholder="그룹 이름"
          style={{ flex: 1, maxWidth: 200, padding: '4px 8px' }}
        />
        <label style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '0.85rem' }}>
          <input
            type="checkbox"
            checked={group.enabled}
            onChange={(e) => onChange({ ...group, enabled: e.target.checked })}
          />
          사용
        </label>
        <button type="button" onClick={onRemove} style={{ fontSize: '0.8rem' }}>
          그룹 삭제
        </button>
      </div>
      <p style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 8 }}>
        그룹 내 조건은 AND, 그룹 간은 OR로 결합됩니다.
      </p>
      {group.conditions.map((r, i) => (
        <RuleConditionRow
          key={i}
          rule={r}
          schemaKey={schemaKey}
          categories={schemaKey === 'entry' ? entryCategories : exitCategories}
          allIndicators={schemaKey === 'entry' ? ENTRY_INDICATORS : EXIT_INDICATORS}
          onChange={(rule) => {
            const next = [...group.conditions];
            next[i] = rule;
            onChange({ ...group, conditions: next });
          }}
          onRemove={() => onChange({ ...group, conditions: group.conditions.filter((_, j) => j !== i) })}
        />
      ))}
      <button type="button" onClick={addCondition} style={{ marginTop: 4, fontSize: '0.85rem' }}>
        + 조건 추가
      </button>
    </div>
  );
}

export function WizardStepRules({
  entryRuleGroups,
  exitRuleGroups,
  onEntryGroupsChange,
  onExitGroupsChange,
}: WizardStepRulesProps) {
  const [activeTab, setActiveTab] = useState<'entry' | 'exit'>('entry');

  const addEntryGroup = () => {
    onEntryGroupsChange([
      ...entryRuleGroups,
      { id: genId(), name: `Entry 그룹 ${entryRuleGroups.length + 1}`, enabled: true, conditions: [getDefaultRule('RSI', 'entry')] },
    ]);
  };

  const addExitGroup = () => {
    onExitGroupsChange([
      ...exitRuleGroups,
      { id: genId(), name: `Exit 그룹 ${exitRuleGroups.length + 1}`, enabled: true, conditions: [getDefaultRule('STOP_LOSS', 'exit')] },
    ]);
  };

  return (
    <div>
      <h3 style={{ marginTop: 0, marginBottom: '0.75rem', fontSize: '1rem' }}>Rules 설정</h3>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        진입(Entry) 규칙과 청산(Exit) 규칙을 그룹으로 구성합니다. 그룹 내 조건은 AND, 그룹 간은 OR로 결합됩니다.
      </p>
      <div style={{ display: 'flex', gap: 8, marginBottom: '1rem' }}>
        <button
          type="button"
          onClick={() => setActiveTab('entry')}
          style={{
            padding: '8px 16px',
            background: activeTab === 'entry' ? 'var(--accent)' : 'var(--surface-hover)',
            color: activeTab === 'entry' ? 'white' : 'inherit',
            border: 'none',
            borderRadius: 8,
            cursor: 'pointer',
          }}
        >
          Entry Rules
        </button>
        <button
          type="button"
          onClick={() => setActiveTab('exit')}
          style={{
            padding: '8px 16px',
            background: activeTab === 'exit' ? 'var(--accent)' : 'var(--surface-hover)',
            color: activeTab === 'exit' ? 'white' : 'inherit',
            border: 'none',
            borderRadius: 8,
            cursor: 'pointer',
          }}
        >
          Exit Rules
        </button>
      </div>

      {activeTab === 'entry' && (
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <span style={{ fontSize: '0.9rem' }}>Entry 그룹 (하나라도 만족하면 진입)</span>
            <button type="button" onClick={addEntryGroup} style={{ padding: '4px 12px' }}>
              + 그룹 추가
            </button>
          </div>
          {entryRuleGroups.map((g, i) => (
            <RuleGroupCard
              key={g.id}
              group={g}
              schemaKey="entry"
              onChange={(updated) => {
                const next = [...entryRuleGroups];
                next[i] = updated;
                onEntryGroupsChange(next);
              }}
              onRemove={() => onEntryGroupsChange(entryRuleGroups.filter((_, j) => j !== i))}
            />
          ))}
          {entryRuleGroups.length === 0 && (
            <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>Entry 그룹을 추가하세요.</p>
          )}
        </div>
      )}

      {activeTab === 'exit' && (
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <span style={{ fontSize: '0.9rem' }}>Exit 그룹 (하나라도 만족하면 청산)</span>
            <button type="button" onClick={addExitGroup} style={{ padding: '4px 12px' }}>
              + 그룹 추가
            </button>
          </div>
          {exitRuleGroups.map((g, i) => (
            <RuleGroupCard
              key={g.id}
              group={g}
              schemaKey="exit"
              onChange={(updated) => {
                const next = [...exitRuleGroups];
                next[i] = updated;
                onExitGroupsChange(next);
              }}
              onRemove={() => onExitGroupsChange(exitRuleGroups.filter((_, j) => j !== i))}
            />
          ))}
          {exitRuleGroups.length === 0 && (
            <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>Exit 그룹을 추가하세요.</p>
          )}
        </div>
      )}
    </div>
  );
}
