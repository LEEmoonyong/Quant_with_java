import { useMemo } from 'react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';

interface Props {
  equityCurve: number[];
}

export function EquityChart({ equityCurve }: Props) {
  const data = useMemo(() => {
    if (!equityCurve?.length) return [];
    const initial = Math.max(1e-12, equityCurve[0] ?? 1);
    return equityCurve.map((v, i) => ({
      index: i,
      equity: Math.max(initial * 0.001, Number.isFinite(v) ? v : initial),
    }));
  }, [equityCurve]);

  return (
    <div style={{ width: '100%', height: 280 }}>
      <ResponsiveContainer>
        <LineChart data={data} margin={{ top: 5, right: 5, left: 5, bottom: 5 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#2a3142" />
          <XAxis dataKey="index" stroke="#8b949e" tick={{ fontSize: 12 }} />
          <YAxis stroke="#8b949e" tick={{ fontSize: 12 }} tickFormatter={(v) => v.toLocaleString()} />
          <Tooltip
            contentStyle={{ background: '#181c24', border: '1px solid #2a3142', borderRadius: 8 }}
            formatter={(v: number) => [v.toLocaleString(), '자산']}
            labelFormatter={(i) => `Bar ${i}`}
          />
          <Line
            type="monotone"
            dataKey="equity"
            stroke="#58a6ff"
            strokeWidth={2}
            dot={false}
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}
