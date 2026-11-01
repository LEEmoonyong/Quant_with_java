import { useMemo } from 'react';
import { AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';

interface Props {
  equityCurve: number[];
  title?: string;
}

function computeDrawdownSeries(equityCurve: number[]): { index: number; drawdown: number }[] {
  if (!equityCurve?.length) return [];
  const initial = Math.max(equityCurve[0], 1e-12);
  let peak = initial;
  const out: { index: number; drawdown: number }[] = [];
  for (let i = 0; i < equityCurve.length; i++) {
    const e = Math.max(initial * 0.001, Number.isFinite(equityCurve[i]) ? equityCurve[i] : initial);
    if (e > peak) peak = e;
    const dd = peak > 1e-12 ? ((peak - e) / peak) * 100 : 0;
    out.push({ index: i, drawdown: -Math.min(100, dd) });
  }
  return out;
}

export function DrawdownChart({ equityCurve, title = '드로우다운 곡선' }: Props) {
  const data = useMemo(() => computeDrawdownSeries(equityCurve), [equityCurve]);

  if (data.length === 0) return null;

  return (
    <div>
      {title && <h4 style={{ margin: '0 0 0.5rem', fontSize: '0.95rem' }}>{title}</h4>}
      <div style={{ width: '100%', height: 220 }}>
        <ResponsiveContainer>
          <AreaChart data={data} margin={{ top: 5, right: 5, left: 5, bottom: 5 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
            <XAxis dataKey="index" stroke="var(--text-muted)" tick={{ fontSize: 11 }} />
            <YAxis
              stroke="var(--text-muted)"
              tick={{ fontSize: 11 }}
              tickFormatter={(v) => `${v}%`}
              domain={['auto', 0]}
            />
            <Tooltip
              contentStyle={{
                background: 'var(--surface)',
                border: '1px solid var(--border)',
                borderRadius: 8,
              }}
              formatter={(v: number) => [`${v.toFixed(2)}%`, '드로우다운']}
              labelFormatter={(i) => `Bar ${i}`}
            />
            <Area
              type="monotone"
              dataKey="drawdown"
              stroke="var(--error)"
              fill="var(--error)"
              fillOpacity={0.3}
              strokeWidth={1.5}
              isAnimationActive={false}
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}
