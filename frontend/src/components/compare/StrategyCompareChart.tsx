import { useMemo } from 'react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer } from 'recharts';
import type { BacktestResponseDto } from '../../types';

interface Props {
  results: BacktestResponseDto[];
  /** "normalized"(시작=100), "raw"(원본 자산곡선), "drawdown" */
  mode: 'normalized' | 'raw' | 'drawdown';
}

const PALETTE = ['#58a6ff', '#f0883e', '#a371f7', '#3fb950', '#f85149', '#d29922', '#56d4dd', '#bc8cff'];

export function StrategyCompareChart({ results, mode }: Props) {
  const data = useMemo(() => {
    if (!results.length) return [];
    const maxLen = Math.max(...results.map((r) => r.equityCurve?.length ?? 0));
    if (maxLen === 0) return [];
    const rows: Array<Record<string, number | string>> = [];
    for (let i = 0; i < maxLen; i++) {
      const row: Record<string, number | string> = { index: i };
      results.forEach((r, idx) => {
        const curve = r.equityCurve ?? [];
        if (i >= curve.length) return;
        const v = curve[i];
        if (!Number.isFinite(v)) return;
        const key = seriesKey(r, idx);
        if (mode === 'normalized') {
          const init = Math.max(1e-9, curve[0] ?? 1);
          row[key] = (v / init) * 100;
        } else if (mode === 'drawdown') {
          let peak = curve[0] ?? v;
          for (let j = 1; j <= i; j++) {
            if (Number.isFinite(curve[j]) && curve[j] > peak) peak = curve[j];
          }
          row[key] = peak > 0 ? -((peak - v) / peak) * 100 : 0;
        } else {
          row[key] = v;
        }
      });
      rows.push(row);
    }
    return rows;
  }, [results, mode]);

  const formatY = (v: number) => {
    if (mode === 'drawdown') return `${v.toFixed(1)}%`;
    if (mode === 'normalized') return v.toFixed(0);
    return v.toLocaleString();
  };

  return (
    <div style={{ width: '100%', height: 360 }}>
      <ResponsiveContainer>
        <LineChart data={data} margin={{ top: 10, right: 12, left: 8, bottom: 8 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#2a3142" />
          <XAxis dataKey="index" stroke="#8b949e" tick={{ fontSize: 11 }} />
          <YAxis stroke="#8b949e" tick={{ fontSize: 11 }} tickFormatter={formatY} domain={mode === 'drawdown' ? ['auto', 0] : ['auto', 'auto']} />
          <Tooltip
            contentStyle={{ background: '#181c24', border: '1px solid #2a3142', borderRadius: 8, fontSize: 12 }}
            formatter={(v: number) => [formatY(v), '']}
            labelFormatter={(i) => `Bar ${i}`}
          />
          <Legend wrapperStyle={{ fontSize: 12 }} />
          {results.map((r, idx) => (
            <Line
              key={seriesKey(r, idx)}
              type="monotone"
              dataKey={seriesKey(r, idx)}
              stroke={PALETTE[idx % PALETTE.length]}
              strokeWidth={2}
              dot={false}
              isAnimationActive={false}
              name={r.strategyName}
            />
          ))}
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}

function seriesKey(r: BacktestResponseDto, idx: number): string {
  return `s${idx}_${(r.strategyName || 'unknown').replace(/[^A-Za-z0-9_]/g, '_')}`;
}
