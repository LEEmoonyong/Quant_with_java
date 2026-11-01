import { Fragment, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { useToast } from '../components/ui/Toast';
import { useConfirm } from '../components/ui/ConfirmDialog';
import { EmptyState } from '../components/ui/EmptyState';
import { SkeletonCard } from '../components/ui/Skeleton';
import type {
  StrategyInfoDto, UserStrategyDefinition, RuleDefinition, RuleGroupDto,
  ValuationStrategyGroup, ValuationCondition, UniverseDto, PythonRuleExport,
} from '../types';

export function StrategiesPage() {
  const [strategies, setStrategies] = useState<StrategyInfoDto[]>([]);
  const [userDefs, setUserDefs] = useState<Record<string, UserStrategyDefinition>>({});
  const [expanded, setExpanded] = useState<Record<string, boolean>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [pyExport, setPyExport] = useState<PythonRuleExport | null>(null);
  const [pyBusy, setPyBusy] = useState<string | null>(null);
  const toast = useToast();
  const { confirm } = useConfirm();
  const navigate = useNavigate();

  /**
   * 규칙을 파이썬 JSON 으로 내보내 클립보드에 넣는다.
   * 옮길 수 없는 규칙이 있으면 서버가 거부하므로 그 이유를 그대로 보여 준다 —
   * 조용히 빠지면 파이썬 대조는 통과하는데 실제로는 다른 전략이 된다.
   */
  const copyPythonRules = async (id: string) => {
    setPyBusy(id);
    try {
      const result = await api.getPythonRules(id);
      try {
        await navigator.clipboard.writeText(result.json);
        toast.success('규칙 JSON 을 복사했습니다. 파이썬의 "자바 규칙 JSON" 칸에 붙여넣으세요.');
      } catch {
        // 클립보드 권한이 없을 수 있다(비 HTTPS 등). 그래도 아래 패널에서 직접 복사할 수 있다.
        toast.error('클립보드에 넣지 못했습니다. 아래 상자에서 직접 복사하세요.');
      }
      setPyExport(result);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '규칙을 내보내지 못했습니다.');
    } finally {
      setPyBusy(null);
    }
  };

  const refresh = async () => {
    setLoading(true);
    try {
      const list = await api.getUserStrategies();
      setStrategies(list);
      const defs: Record<string, UserStrategyDefinition> = {};
      await Promise.all(
        list.map(async (s) => {
          try { defs[s.id] = await api.getUserStrategy(s.id); } catch { /* ignore */ }
        })
      );
      setUserDefs(defs);
    } catch (e) {
      setError(e instanceof Error ? e.message : '로드 실패');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { refresh(); }, []);

  const handleDelete = async (id: string, name: string) => {
    const ok = await confirm({
      title: '전략 삭제',
      message: `"${name}" 전략을 삭제하시겠습니까?\n이 작업은 되돌릴 수 없습니다.`,
      confirmLabel: '삭제',
      danger: true,
    });
    if (!ok) return;
    try {
      await api.deleteUserStrategy(id);
      toast.success('전략이 삭제되었습니다.');
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '삭제 실패');
    }
  };

  const toggle = (id: string) => setExpanded((prev) => ({ ...prev, [id]: !prev[id] }));

  if (loading) {
    return (
      <div className="flex flex-col gap-3">
        <SkeletonCard lines={3} />
        <SkeletonCard lines={3} />
        <SkeletonCard lines={3} />
      </div>
    );
  }
  if (error) return <div className="card text-error">오류: {error}</div>;

  const user = strategies;

  return (
    <div className="card">
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 16 }}>
        <h2 style={{ margin: 0 }}>등록된 전략</h2>
        {user.length > 0 && (
          <span style={{
            fontSize: '0.75rem', fontWeight: 600, padding: '2px 8px', borderRadius: 999,
            background: 'var(--surface-hover)', color: 'var(--text-muted)',
          }}>
            {user.length}
          </span>
        )}
        {user.length > 0 && (
          <button
            onClick={() => navigate('/builder')}
            className="bg-accent text-white"
            style={{ marginLeft: 'auto', padding: '6px 12px', fontSize: '0.8rem', borderRadius: 6, border: 'none', fontWeight: 500 }}
          >
            + 새 전략
          </button>
        )}
      </div>
      {pyExport && <PythonRulePanel data={pyExport} onClose={() => setPyExport(null)} />}
      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
        {user.map((s) => {
          const def = userDefs[s.id];
          const isOpen = !!expanded[s.id];
          const chips = def ? buildBriefChips(def) : [];
          const initial = (s.name.trim().charAt(0) || 'S').toUpperCase();
          return (
            <div
              key={s.id}
              className="border border-border bg-surface hover:border-accent/40 transition-colors"
              style={{ borderRadius: 12, padding: 14 }}
            >
              <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
                {/* 아바타 */}
                <div
                  className="bg-accent/15 text-accent"
                  style={{
                    width: 40, height: 40, borderRadius: 10, flexShrink: 0,
                    display: 'flex', alignItems: 'center', justifyContent: 'center',
                    fontWeight: 700, fontSize: '1rem',
                  }}
                >
                  {initial}
                </div>

                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: '0.98rem', lineHeight: 1.3 }}>{s.name}</div>
                  {s.description && (
                    <div style={{ fontSize: '0.82rem', color: 'var(--text-muted)', marginTop: 3 }}>{s.description}</div>
                  )}
                  {/* 규칙 요약 칩 */}
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginTop: 10 }}>
                    {!def ? (
                      <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>불러오는 중…</span>
                    ) : chips.length > 0 ? (
                      chips.map((c, i) => <Chip key={i} label={c.label} color={c.color} />)
                    ) : (
                      <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>설정된 규칙이 없습니다</span>
                    )}
                  </div>
                </div>

                <div style={{ display: 'flex', gap: 6, flexShrink: 0 }}>
                  <button
                    onClick={() => toggle(s.id)}
                    disabled={!def}
                    className="border border-border hover:bg-surface-hover transition-colors"
                    style={{ padding: '5px 12px', fontSize: '0.8rem', borderRadius: 6, background: 'transparent', whiteSpace: 'nowrap' }}
                  >
                    {isOpen ? '접기' : '자세히 보기'}
                  </button>
                  <button
                    onClick={() => copyPythonRules(s.id)}
                    disabled={!def || pyBusy === s.id}
                    title="이 전략의 진입/청산 규칙을 파이썬이 읽는 JSON 으로 복사합니다"
                    className="border border-border hover:bg-surface-hover transition-colors"
                    style={{ padding: '5px 12px', fontSize: '0.8rem', borderRadius: 6, background: 'transparent', whiteSpace: 'nowrap' }}
                  >
                    {pyBusy === s.id ? '만드는 중…' : '파이썬용 규칙 복사'}
                  </button>
                  <button
                    onClick={() => handleDelete(s.id, s.name)}
                    title="삭제"
                    className="hover:bg-error/10 transition-colors"
                    style={{ padding: '5px 9px', fontSize: '0.8rem', color: 'var(--error)', background: 'transparent', border: '1px solid transparent', borderRadius: 6 }}
                  >
                    삭제
                  </button>
                </div>
              </div>
              {isOpen && def && <UserStrategyDetail def={def} />}
            </div>
          );
        })}
        {strategies.length === 0 && (
          <EmptyState
            title="등록된 전략이 없습니다"
            description="Strategy Builder에서 첫 전략을 만들어 보세요."
            action={
              <button
                onClick={() => navigate('/builder')}
                className="px-4 py-2 bg-accent text-white rounded-md hover:opacity-90"
              >
                전략 만들기
              </button>
            }
          />
        )}
      </div>
    </div>
  );
}

// ────────────────────────────────────────────────────────────────────────
// 파이썬용 규칙 복사 결과
// ────────────────────────────────────────────────────────────────────────

/**
 * 복사한 JSON 과, 함께 옮겨야 하는 것들을 보여 준다.
 *
 * 보호 청산(손절·익절 등)은 파이썬에서 규칙이 아니라 티커 설정이라 JSON 에 들어가지
 * 않는다. 여기 따로 보여 주지 않으면 사용자가 그것들이 빠진 줄 모른다.
 */
function PythonRulePanel({ data, onClose }: { data: PythonRuleExport; onClose: () => void }) {
  const toast = useToast();

  return (
    <div
      style={{
        marginBottom: 16, padding: 14, borderRadius: 8,
        border: '1px solid var(--border)', background: 'var(--surface-hover)',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }}>
        <strong style={{ fontSize: '0.9rem' }}>파이썬용 규칙 — {data.strategyName}</strong>
        <button
          onClick={onClose}
          style={{ marginLeft: 'auto', padding: '3px 10px', fontSize: '0.75rem', borderRadius: 6, background: 'transparent', border: '1px solid var(--border)' }}
        >
          닫기
        </button>
      </div>

      <p style={{ margin: '0 0 8px', fontSize: '0.78rem', color: 'var(--text-muted)' }}>
        파이썬 대시보드 → 전략 검증 탭 → <b>"자바 규칙 JSON"</b> 칸에 붙여넣으세요.
        규칙이 다르면 파이썬이 거부하고 양쪽을 나란히 보여 줍니다.
      </p>

      <textarea
        readOnly
        value={data.json}
        onFocus={(e) => e.currentTarget.select()}
        spellCheck={false}
        style={{
          width: '100%', minHeight: 140, maxHeight: 260, fontFamily: 'monospace',
          fontSize: '0.72rem', padding: 8, borderRadius: 6,
          border: '1px solid var(--border)', background: 'var(--surface)', resize: 'vertical',
        }}
      />
      <button
        onClick={() => {
          navigator.clipboard.writeText(data.json).then(
            () => toast.success('복사했습니다.'),
            () => toast.error('클립보드에 넣지 못했습니다. 상자에서 직접 복사하세요.')
          );
        }}
        className="border border-border hover:bg-surface-hover transition-colors"
        style={{ marginTop: 6, padding: '5px 12px', fontSize: '0.78rem', borderRadius: 6, background: 'transparent' }}
      >
        다시 복사
      </button>

      {data.protectiveExits.length > 0 && (
        <div style={{ marginTop: 12 }}>
          <strong style={{ fontSize: '0.82rem' }}>티커 설정으로 옮길 것 (규칙 JSON 에는 없음)</strong>
          <p style={{ margin: '4px 0 6px', fontSize: '0.75rem', color: 'var(--text-muted)' }}>
            손절·익절 같은 보호 청산은 파이썬에서 규칙이 아니라 티커 설정입니다.
            JSON 에 넣으면 저쪽이 "모르는 지표"로 거부합니다.
          </p>
          <table style={{ width: '100%', fontSize: '0.76rem', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ color: 'var(--text-muted)', textAlign: 'left' }}>
                <th style={{ padding: '3px 6px' }}>자바 규칙</th>
                <th style={{ padding: '3px 6px' }}>파이썬 설정</th>
                <th style={{ padding: '3px 6px' }}>값</th>
                <th style={{ padding: '3px 6px' }}>비고</th>
              </tr>
            </thead>
            <tbody>
              {data.protectiveExits.map((p, i) => (
                <tr key={i} style={{ borderTop: '1px solid var(--border)' }}>
                  <td style={{ padding: '3px 6px' }}>{p.javaRule}</td>
                  <td style={{ padding: '3px 6px', fontFamily: 'monospace' }}>{p.pythonSetting}</td>
                  <td style={{ padding: '3px 6px' }}>{p.value}</td>
                  <td style={{ padding: '3px 6px', color: 'var(--text-muted)' }}>{p.note ?? ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {data.notes.length > 0 && (
        <ul style={{ margin: '12px 0 0', paddingLeft: 18, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
          {data.notes.map((n, i) => <li key={i}>{n}</li>)}
        </ul>
      )}
    </div>
  );
}

// ────────────────────────────────────────────────────────────────────────
// 요약 칩
// ────────────────────────────────────────────────────────────────────────
interface BriefChip { label: string; color: string; }

function Chip({ label, color }: BriefChip) {
  return (
    <span style={{
      display: 'inline-flex', alignItems: 'center', gap: 5,
      fontSize: '0.72rem', fontWeight: 600, lineHeight: 1,
      padding: '4px 9px', borderRadius: 999,
      background: `${color}1f`, color, border: `1px solid ${color}3d`,
    }}>
      <span style={{ width: 6, height: 6, borderRadius: '50%', background: color }} />
      {label}
    </span>
  );
}

function buildBriefChips(def: UserStrategyDefinition): BriefChip[] {
  const chips: BriefChip[] = [];
  const entryCount = countActiveRules(def.entryRuleGroups, def.entryRules);
  const exitCount = countActiveRules(def.exitRuleGroups, def.exitRules);
  const filterCount = (def.filters ?? []).length;
  const valCount = (def.valuationStrategyGroups ?? [])
    .reduce((sum, g) => sum + (g.conditions?.length ?? 0), 0);
  if (entryCount > 0) chips.push({ label: `진입 ${entryCount}`, color: '#22c55e' });
  if (exitCount > 0) chips.push({ label: `청산 ${exitCount}`, color: '#ef4444' });
  if (filterCount > 0) chips.push({ label: `필터 ${filterCount}`, color: '#3b82f6' });
  if (valCount > 0) chips.push({ label: `기업가치 ${valCount}`, color: '#a855f7' });

  const sl = def.riskManagement?.stopLossPercent ?? def.stopLossPct ?? 0;
  const tp = def.riskManagement?.takeProfitPercent ?? def.takeProfitPct ?? 0;
  const ts = def.riskManagement?.trailingStopPercent ?? def.trailingStopPct ?? 0;
  if (sl > 0) chips.push({ label: `손절 ${sl}%`, color: '#f59e0b' });
  if (tp > 0) chips.push({ label: `익절 ${tp}%`, color: '#f59e0b' });
  if (ts > 0) chips.push({ label: `트레일링 ${ts}%`, color: '#f59e0b' });

  return chips;
}

function countActiveRules(groups: RuleGroupDto[] | undefined, legacy: RuleDefinition[] | undefined): number {
  if (groups && groups.length > 0) {
    return groups
      .filter((g) => g.enabled !== false)
      .reduce((sum, g) => sum + (g.conditions?.length ?? 0), 0);
  }
  return legacy?.length ?? 0;
}

// ────────────────────────────────────────────────────────────────────────
// Detail (자세히 보기)
// ────────────────────────────────────────────────────────────────────────
function UserStrategyDetail({ def }: { def: UserStrategyDefinition }) {
  const sl = def.riskManagement?.stopLossPercent ?? def.stopLossPct ?? 0;
  const tp = def.riskManagement?.takeProfitPercent ?? def.takeProfitPct ?? 0;
  const ts = def.riskManagement?.trailingStopPercent ?? def.trailingStopPct ?? 0;

  return (
    <div style={{
      marginTop: 14, paddingTop: 14, borderTop: '1px dashed var(--border)',
      display: 'flex', flexDirection: 'column', gap: 16, fontSize: '0.85rem',
    }}>
      <RuleSection
        title="진입 조건"
        color="#22c55e"
        groups={def.entryRuleGroups}
        legacy={def.entryRules}
        legacyCombine={def.entryCombine}
      />
      <RuleSection
        title="청산 조건"
        color="#ef4444"
        groups={def.exitRuleGroups}
        legacy={def.exitRules}
        legacyCombine={def.exitCombine}
      />
      {def.filters && def.filters.length > 0 && (
        <Section title="필터" color="#3b82f6" count={def.filters.length} hint={`결합 ${def.filterCombine ?? 'AND'}`}>
          <ConditionChips items={def.filters.map(formatRule)} connector={def.filterCombine ?? 'AND'} color="#3b82f6" />
        </Section>
      )}
      {def.valuationStrategyGroups && def.valuationStrategyGroups.length > 0 && (
        <Section
          title="기업가치 조건"
          color="#a855f7"
          count={def.valuationStrategyGroups.reduce((s, g) => s + (g.conditions?.length ?? 0), 0)}
          hint="그룹 간 OR · 그룹 내 AND"
        >
          <ValuationGroups groups={def.valuationStrategyGroups} color="#a855f7" />
        </Section>
      )}
      {(sl > 0 || tp > 0 || ts > 0) && (
        <Section title="리스크 관리" color="#f59e0b">
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
            {sl > 0 && <RiskBadge label="손절 (Stop Loss)" value={`${sl}%`} color="#ef4444" />}
            {tp > 0 && <RiskBadge label="익절 (Take Profit)" value={`${tp}%`} color="#22c55e" />}
            {ts > 0 && <RiskBadge label="트레일링 스탑" value={`${ts}%`} color="#f59e0b" />}
          </div>
        </Section>
      )}
      {def.universe && (
        <Section title="유니버스" color="#94a3b8">
          <UniverseDetail universe={def.universe} />
        </Section>
      )}
      <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
        <span>ID</span>
        <code style={{ background: 'var(--bg)', border: '1px solid var(--border)', padding: '1px 6px', borderRadius: 4 }}>{def.id}</code>
        {def.updatedAt && <span>· 수정 {new Date(def.updatedAt).toLocaleString('ko-KR')}</span>}
      </div>
    </div>
  );
}

function Section({ title, color = '#94a3b8', count, hint, children }: {
  title: string; color?: string; count?: number; hint?: string; children: React.ReactNode;
}) {
  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 8 }}>
        <span style={{ width: 8, height: 8, borderRadius: '50%', background: color }} />
        <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>{title}</span>
        {count != null && (
          <span style={{
            fontSize: '0.68rem', fontWeight: 700, lineHeight: 1, padding: '3px 7px', borderRadius: 999,
            background: `${color}1f`, color, border: `1px solid ${color}3d`,
          }}>
            {count}
          </span>
        )}
        {hint && (
          <span style={{ marginLeft: 'auto', fontSize: '0.7rem', color: 'var(--text-muted)' }}>{hint}</span>
        )}
      </div>
      <div style={{ borderLeft: `2px solid ${color}30`, paddingLeft: 12, marginLeft: 3 }}>
        {children}
      </div>
    </div>
  );
}

function RuleSection({
  title, color, groups, legacy, legacyCombine,
}: {
  title: string; color: string;
  groups: RuleGroupDto[] | undefined;
  legacy: RuleDefinition[] | undefined;
  legacyCombine: string | undefined;
}) {
  const activeGroups = (groups ?? []).filter((g) => (g.conditions?.length ?? 0) > 0);
  const hasGroups = activeGroups.length > 0;
  const hasLegacy = legacy && legacy.length > 0;

  if (!hasGroups && !hasLegacy) {
    return (
      <Section title={title} color={color}>
        <div style={{ color: 'var(--text-muted)', fontSize: '0.8rem' }}>설정된 조건이 없습니다.</div>
      </Section>
    );
  }

  const count = hasGroups
    ? activeGroups.reduce((s, g) => s + (g.conditions?.length ?? 0), 0)
    : legacy!.length;

  return (
    <Section
      title={title}
      color={color}
      count={count}
      hint={hasGroups ? '그룹 간 OR · 그룹 내 AND' : `결합 ${legacyCombine ?? 'AND'}`}
    >
      {hasGroups ? (
        <GroupedConditions
          groups={activeGroups.map((g, idx) => ({
            name: g.name || `그룹 ${idx + 1}`,
            disabled: g.enabled === false,
            items: (g.conditions ?? []).map(formatRule),
          }))}
          color={color}
        />
      ) : (
        <ConditionChips items={legacy!.map(formatRule)} connector={legacyCombine ?? 'AND'} color={color} />
      )}
    </Section>
  );
}

// 그룹들을 카드로, 그룹 사이에 OR 구분선을 표시
function GroupedConditions({ groups, color }: {
  groups: Array<{ name: string; disabled: boolean; items: string[] }>;
  color: string;
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
      {groups.map((g, idx) => (
        <Fragment key={idx}>
          {idx > 0 && <ConnectorDivider label="OR" />}
          <div style={{
            background: 'var(--bg)', border: '1px solid var(--border)', borderRadius: 8, padding: '8px 10px',
            opacity: g.disabled ? 0.55 : 1,
          }}>
            <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)', marginBottom: 6, fontWeight: 500 }}>
              {g.name}{g.disabled ? ' · 비활성' : ''}
            </div>
            <ConditionChips items={g.items} connector="AND" color={color} />
          </div>
        </Fragment>
      ))}
    </div>
  );
}

// 조건들을 monospace 칩으로, 사이에 AND/OR 연결어 표시
function ConditionChips({ items, connector, color }: { items: string[]; connector?: string; color: string }) {
  if (items.length === 0) {
    return <div style={{ color: 'var(--text-muted)', fontSize: '0.8rem' }}>(없음)</div>;
  }
  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 6 }}>
      {items.map((txt, i) => (
        <Fragment key={i}>
          {i > 0 && connector && <ConnectorLabel label={connector} />}
          <span
            className="font-mono"
            style={{
              fontFamily: 'var(--font-mono)', fontSize: '0.78rem',
              padding: '4px 9px', borderRadius: 6,
              background: 'var(--surface-hover)', border: `1px solid ${color}33`,
              whiteSpace: 'nowrap',
            }}
          >
            {txt}
          </span>
        </Fragment>
      ))}
    </div>
  );
}

function ConnectorLabel({ label }: { label: string }) {
  return (
    <span style={{
      fontSize: '0.62rem', fontWeight: 700, letterSpacing: '0.05em',
      color: 'var(--text-muted)', textTransform: 'uppercase',
    }}>
      {label}
    </span>
  );
}

function ConnectorDivider({ label }: { label: string }) {
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 8, margin: '1px 0' }}>
      <span style={{ height: 1, flex: 1, background: 'var(--border)' }} />
      <span style={{
        fontSize: '0.62rem', fontWeight: 700, letterSpacing: '0.05em', color: 'var(--text-muted)',
        padding: '1px 7px', borderRadius: 999, background: 'var(--surface-hover)', border: '1px solid var(--border)',
      }}>
        {label}
      </span>
      <span style={{ height: 1, flex: 1, background: 'var(--border)' }} />
    </div>
  );
}

function RiskBadge({ label, value, color }: { label: string; value: string; color: string }) {
  return (
    <div style={{
      display: 'flex', flexDirection: 'column', gap: 2, minWidth: 120,
      padding: '8px 12px', borderRadius: 8,
      background: `${color}14`, border: `1px solid ${color}3d`,
    }}>
      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{label}</span>
      <span style={{ fontSize: '1.05rem', fontWeight: 700, color, fontFamily: 'var(--font-mono)' }}>{value}</span>
    </div>
  );
}

function formatRule(rule: RuleDefinition): string {
  const params = formatParams(rule.params);
  const cond = rule.condition ? ` ${rule.condition}` : '';
  const val = rule.value !== undefined && rule.value !== null ? ` ${rule.value}` : '';
  return `${rule.indicator}${params}${cond}${val}`.trim();
}

function formatParams(params: Record<string, number | string | boolean> | undefined): string {
  if (!params) return '';
  const entries = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '');
  if (entries.length === 0) return '';
  return '(' + entries.map(([k, v]) => `${k}=${v}`).join(', ') + ')';
}

function ValuationGroups({ groups, color }: { groups: ValuationStrategyGroup[]; color: string }) {
  return (
    <GroupedConditions
      color={color}
      groups={groups.map((g, idx) => ({
        name: g.name || `그룹 ${idx + 1}`,
        disabled: g.enabled === false,
        items: (g.conditions ?? []).map(formatValuation),
      }))}
    />
  );
}

function formatValuation(c: ValuationCondition): string {
  const m = c.metric;
  switch (c.operator) {
    case 'between':
      return `${m} ∈ [${c.minValue ?? ''}, ${c.maxValue ?? ''}]`;
    case 'topN':
      return `${m} TOP ${c.rankN ?? ''}${c.sortDirection ? ` (${c.sortDirection})` : ''}`;
    case 'bottomN':
      return `${m} BOTTOM ${c.rankN ?? ''}${c.sortDirection ? ` (${c.sortDirection})` : ''}`;
    default:
      return `${m} ${c.operator ?? ''} ${c.value ?? ''}`.trim();
  }
}

function UniverseDetail({ universe }: { universe: UniverseDto }) {
  const rows: { label: string; value: string }[] = [];
  rows.push({ label: '모드', value: universe.mode });
  if (universe.symbols?.length) {
    rows.push({ label: '심볼', value: universe.symbols.join(', ') });
  }
  if (universe.sectors?.length) {
    rows.push({ label: '섹터', value: universe.sectors.join(', ') });
  }
  if (universe.industries?.length) {
    rows.push({ label: '산업', value: universe.industries.join(', ') });
  }
  if (universe.selectedSector) rows.push({ label: '선택 섹터', value: universe.selectedSector });
  if (universe.selectedIndustry) rows.push({ label: '선택 산업', value: universe.selectedIndustry });
  if (universe.marketCapGroup) rows.push({ label: '시가총액 그룹', value: universe.marketCapGroup });
  if (universe.useVirtualEtf) rows.push({ label: 'Virtual ETF', value: '사용' });
  if (universe.sectorIndustrySelections?.length) {
    rows.push({
      label: '섹터/산업 선택',
      value: universe.sectorIndustrySelections.map((s) =>
        `${s.sector}[${(s.industries ?? []).join(',') || 'ANY'}]${s.capGroup ? ` (${s.capGroup})` : ''}`
      ).join(' / '),
    });
  }
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
      {rows.map((r) => (
        <div key={r.label} style={{ display: 'flex', gap: 10, alignItems: 'baseline' }}>
          <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)', minWidth: 90, flexShrink: 0 }}>{r.label}</span>
          <span style={{ fontFamily: 'var(--font-mono)', fontSize: '0.78rem', wordBreak: 'break-word' }}>{r.value}</span>
        </div>
      ))}
    </div>
  );
}
