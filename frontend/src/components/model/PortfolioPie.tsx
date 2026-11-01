import { PieChart, Pie, Cell, ResponsiveContainer, Tooltip } from 'recharts';
import type { PortfolioModel } from '../../hooks/useModelStore';

interface Props {
  model: PortfolioModel;
  height?: number;
}

type SliceName = '주식' | '채권' | '대체' | '현금';

interface PieDatum {
  name: SliceName;
  value: number;
  detail: Array<{ label: string; pct: number; extra?: string }>;
}

const COLORS: Record<SliceName, string> = {
  주식: '#3b82f6',
  채권: '#22c55e',
  대체: '#fbbf24',
  현금: '#94a3b8',
};

export function PortfolioPie({ model, height = 280 }: Props) {
  const data: PieDatum[] = ([
    {
      name: '주식' as const,
      value: model.equityPct,
      detail: model.equityHoldings.map((h) => ({
        label: `${h.displayName} ${h.kind === 'STRATEGY' ? '(전략)' : '(종목)'}`,
        pct: h.weightPctWithinCategory,
      })),
    },
    {
      name: '채권' as const,
      value: model.bondPct,
      detail: model.bondHoldings.map((h) => ({
        label: h.displayName,
        pct: h.weightPctWithinCategory,
        extra: `yield ${h.yieldPct.toFixed(2)}%`,
      })),
    },
    {
      name: '대체' as const,
      value: model.alternativePct,
      detail: model.alternativeHoldings.map((h) => ({
        label: h.displayName,
        pct: h.weightPctWithinCategory,
        extra: h.kind === 'REAL_ESTATE'
          ? `연 ${(h.customAnnualReturnPct ?? 0).toFixed(2)}%`
          : undefined,
      })),
    },
    {
      name: '현금' as const,
      value: model.cashPct,
      detail: model.cashHoldings.map((h) => ({
        label: h.displayName,
        pct: h.weightPctWithinCategory,
        extra: `${h.annualRatePct.toFixed(2)}% / yr`,
      })),
    },
  ] satisfies PieDatum[]).filter((d) => d.value > 0);

  if (data.length === 0) {
    return (
      <div style={{ width: '100%', height, display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
        자산군 비중을 먼저 설정하세요
      </div>
    );
  }

  return (
    <div style={{ width: '100%', height }}>
      <ResponsiveContainer>
        <PieChart>
          <Pie
            data={data}
            dataKey="value"
            nameKey="name"
            cx="50%"
            cy="50%"
            outerRadius="78%"
            innerRadius="50%"
            paddingAngle={2}
            isAnimationActive={false}
            label={(entry: { name: string; value: number }) => `${entry.name} ${entry.value.toFixed(0)}%`}
            labelLine={false}
          >
            {data.map((d) => (
              <Cell key={d.name} fill={COLORS[d.name]} stroke="var(--surface)" strokeWidth={2} />
            ))}
          </Pie>
          <Tooltip content={<DetailTooltip />} />
        </PieChart>
      </ResponsiveContainer>
    </div>
  );
}

function DetailTooltip({ active, payload }: { active?: boolean; payload?: Array<{ payload: PieDatum }> }) {
  if (!active || !payload || !payload.length) return null;
  const d = payload[0].payload;
  return (
    <div
      style={{
        background: 'var(--surface)',
        border: '1px solid var(--border)',
        borderRadius: 8,
        padding: '8px 12px',
        fontSize: '0.85rem',
        minWidth: 200,
        boxShadow: '0 4px 16px rgba(0,0,0,0.25)',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 600, marginBottom: 6 }}>
        <span style={{ width: 10, height: 10, borderRadius: '50%', background: COLORS[d.name] }} />
        {d.name} <span style={{ color: 'var(--text-muted)' }}>({d.value.toFixed(1)}%)</span>
      </div>
      {d.detail.length > 0 ? (
        <ul style={{ listStyle: 'none', margin: 0, padding: 0 }}>
          {d.detail.map((s, i) => (
            <li
              key={i}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                fontSize: '0.78rem',
                padding: '2px 0',
                color: 'var(--text-muted)',
                gap: 8,
              }}
            >
              <span>{s.label}</span>
              <span style={{ fontFamily: 'var(--font-mono)', whiteSpace: 'nowrap' }}>
                {s.pct.toFixed(1)}%
                {s.extra && <span style={{ marginLeft: 6, opacity: 0.7 }}>{s.extra}</span>}
              </span>
            </li>
          ))}
        </ul>
      ) : (
        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>구성 항목 없음</div>
      )}
    </div>
  );
}
