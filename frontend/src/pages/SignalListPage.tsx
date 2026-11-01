import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { useToast } from '../components/ui/Toast';
import { useConfirm } from '../components/ui/ConfirmDialog';
import { EmptyState } from '../components/ui/EmptyState';
import { SkeletonCard } from '../components/ui/Skeleton';
import type { SignalDefinition, RuleGroupDto, RuleDefinition, ValuationStrategyGroup, ValuationCondition } from '../types';

export function SignalListPage() {
  const [signals, setSignals] = useState<SignalDefinition[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [expanded, setExpanded] = useState<Record<string, boolean>>({});
  const toast = useToast();
  const { confirm } = useConfirm();
  const navigate = useNavigate();

  const refresh = () => {
    setLoading(true);
    api.getSignals()
      .then(setSignals)
      .catch((e) => setError(e instanceof Error ? e.message : '로드 실패'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { refresh(); }, []);

  const handleDelete = async (id: string, name: string) => {
    const ok = await confirm({
      title: '시그널 삭제',
      message: `"${name}" 시그널을 삭제하시겠습니까?`,
      confirmLabel: '삭제',
      danger: true,
    });
    if (!ok) return;
    try {
      await api.deleteSignal(id);
      toast.success('시그널이 삭제되었습니다.');
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '삭제 실패');
    }
  };

  if (loading) {
    return (
      <div className="flex flex-col gap-3">
        <SkeletonCard lines={2} />
        <SkeletonCard lines={2} />
      </div>
    );
  }
  if (error) return <div className="card text-error">오류: {error}</div>;

  return (
    <div className="card">
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 16 }}>
        <h2 style={{ margin: 0 }}>시그널 목록</h2>
        {signals.length > 0 && (
          <span style={{ fontSize: '0.75rem', fontWeight: 600, padding: '2px 8px', borderRadius: 999, background: 'var(--surface-hover)', color: 'var(--text-muted)' }}>
            {signals.length}
          </span>
        )}
        <button onClick={() => navigate('/signal-builder')} className="bg-accent text-white"
          style={{ marginLeft: 'auto', padding: '6px 12px', fontSize: '0.8rem', borderRadius: 6, border: 'none', fontWeight: 500 }}>
          + 새 시그널
        </button>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
        {signals.map((s) => {
          const valCount = (s.valuationStrategyGroups ?? []).reduce((sum, g) => sum + (g.conditions?.length ?? 0), 0);
          const ruleGroups = (s.entryRuleGroups ?? []).filter((g) => g.enabled).length;
          const ruleCount = (s.entryRuleGroups ?? []).reduce((sum, g) => sum + (g.conditions?.length ?? 0), 0);
          const isOpen = !!expanded[s.id];
          const initial = (s.name.trim().charAt(0) || 'S').toUpperCase();
          return (
            <div key={s.id} className="border border-border bg-surface hover:border-accent/40 transition-colors" style={{ borderRadius: 12, padding: 14 }}>
              <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
                <div className="bg-accent/15 text-accent" style={{ width: 40, height: 40, borderRadius: 10, flexShrink: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', fontWeight: 700 }}>
                  {initial}
                </div>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: '0.98rem' }}>{s.name}</div>
                  {s.description && <div style={{ fontSize: '0.82rem', color: 'var(--text-muted)', marginTop: 3 }}>{s.description}</div>}
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginTop: 10 }}>
                    {valCount > 0 && <Chip label={`기업가치 ${valCount}`} color="#a855f7" />}
                    <Chip label={`매수 그룹 ${ruleGroups}`} color="#22c55e" />
                    <Chip label={`조건 ${ruleCount}`} color="#3b82f6" />
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 6, flexShrink: 0 }}>
                  <button onClick={() => setExpanded((p) => ({ ...p, [s.id]: !p[s.id] }))}
                    className="border border-border hover:bg-surface-hover transition-colors"
                    style={{ padding: '5px 12px', fontSize: '0.8rem', borderRadius: 6, background: 'transparent', whiteSpace: 'nowrap' }}>
                    {isOpen ? '접기' : '자세히 보기'}
                  </button>
                  <button onClick={() => handleDelete(s.id, s.name)}
                    className="hover:bg-error/10 transition-colors"
                    style={{ padding: '5px 9px', fontSize: '0.8rem', color: 'var(--error)', background: 'transparent', border: '1px solid transparent', borderRadius: 6 }}>
                    삭제
                  </button>
                </div>
              </div>
              {isOpen && <SignalDetail signal={s} />}
            </div>
          );
        })}
        {signals.length === 0 && (
          <EmptyState
            title="생성된 시그널이 없습니다"
            description="시그널 생성에서 첫 시그널을 만들어 보세요."
            action={<button onClick={() => navigate('/signal-builder')} className="px-4 py-2 bg-accent text-white rounded-md hover:opacity-90">시그널 만들기</button>}
          />
        )}
      </div>
    </div>
  );
}

function SignalDetail({ signal }: { signal: SignalDefinition }) {
  return (
    <div style={{ marginTop: 14, paddingTop: 14, borderTop: '1px dashed var(--border)', display: 'flex', flexDirection: 'column', gap: 14, fontSize: '0.85rem' }}>
      <Section title="매수 규칙" color="#22c55e">
        <GroupList groups={signal.entryRuleGroups ?? []} format={formatRule} />
      </Section>
      {(signal.valuationStrategyGroups ?? []).length > 0 && (
        <Section title="기업가치 조건" color="#a855f7">
          <ValuationGroupList groups={signal.valuationStrategyGroups} />
        </Section>
      )}
    </div>
  );
}

function Section({ title, color, children }: { title: string; color: string; children: React.ReactNode }) {
  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }}>
        <span style={{ width: 8, height: 8, borderRadius: '50%', background: color }} />
        <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>{title}</span>
      </div>
      <div style={{ borderLeft: `2px solid ${color}30`, paddingLeft: 12, marginLeft: 3 }}>{children}</div>
    </div>
  );
}

function GroupList({ groups, format }: { groups: RuleGroupDto[]; format: (r: RuleDefinition) => string }) {
  if (groups.length === 0) return <div style={{ color: 'var(--text-muted)' }}>(없음)</div>;
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
      {groups.map((g, idx) => (
        <div key={g.id ?? idx} style={{ background: 'var(--bg)', border: '1px solid var(--border)', borderRadius: 8, padding: '8px 10px', opacity: g.enabled ? 1 : 0.5 }}>
          <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)', marginBottom: 6 }}>
            {g.name}{g.enabled ? '' : ' · 비활성'}
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            {g.conditions.map((r, i) => (
              <span key={i} className="font-mono" style={{ fontFamily: 'var(--font-mono)', fontSize: '0.78rem', padding: '4px 9px', borderRadius: 6, background: 'var(--surface-hover)', border: '1px solid var(--border)' }}>
                {format(r)}
              </span>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}

function ValuationGroupList({ groups }: { groups: ValuationStrategyGroup[] }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
      {groups.map((g, idx) => (
        <div key={g.id ?? idx} style={{ background: 'var(--bg)', border: '1px solid var(--border)', borderRadius: 8, padding: '8px 10px' }}>
          <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)', marginBottom: 6 }}>{g.name || `그룹 ${idx + 1}`}</div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            {(g.conditions ?? []).map((c, i) => (
              <span key={i} className="font-mono" style={{ fontFamily: 'var(--font-mono)', fontSize: '0.78rem', padding: '4px 9px', borderRadius: 6, background: 'var(--surface-hover)', border: '1px solid var(--border)' }}>
                {formatValuation(c)}
              </span>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}

function formatRule(rule: RuleDefinition): string {
  const params = rule.params && Object.keys(rule.params).length > 0
    ? '(' + Object.entries(rule.params).filter(([, v]) => v !== undefined && v !== null && v !== '').map(([k, v]) => `${k}=${v}`).join(', ') + ')'
    : '';
  const cond = rule.condition ? ` ${rule.condition}` : '';
  const val = rule.value !== undefined && rule.value !== null ? ` ${rule.value}` : '';
  return `${rule.indicator}${params}${cond}${val}`.trim();
}

function formatValuation(c: ValuationCondition): string {
  const m = c.metric;
  switch (c.operator) {
    case 'between': return `${m} ∈ [${c.minValue ?? ''}, ${c.maxValue ?? ''}]`;
    case 'topN': return `${m} TOP ${c.rankN ?? ''}`;
    case 'bottomN': return `${m} BOTTOM ${c.rankN ?? ''}`;
    default: return `${m} ${c.operator ?? ''} ${c.value ?? ''}`.trim();
  }
}

function Chip({ label, color }: { label: string; color: string }) {
  return (
    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5, fontSize: '0.72rem', fontWeight: 600, lineHeight: 1, padding: '4px 9px', borderRadius: 999, background: `${color}1f`, color, border: `1px solid ${color}3d` }}>
      <span style={{ width: 6, height: 6, borderRadius: '50%', background: color }} />
      {label}
    </span>
  );
}
