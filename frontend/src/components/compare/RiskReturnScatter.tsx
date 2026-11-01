import { useMemo } from 'react';
import { ScatterChart, Scatter, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, ZAxis, LabelList, ReferenceLine, Cell } from 'recharts';
import type { BacktestResponseDto } from '../../types';

interface Props {
  results: BacktestResponseDto[];
}

const PALETTE = ['#58a6ff', '#f0883e', '#a371f7', '#3fb950', '#f85149', '#d29922', '#56d4dd', '#bc8cff'];

export function RiskReturnScatter({ results }: Props) {
  const data = useMemo(() => {
    return results
      .map((r, idx) => ({
        x: Math.abs(r.maxDrawdown ?? 0),
        y: r.totalReturn ?? 0,
        z: Math.max(1, r.tradeCount ?? 1),
        name: r.strategyName,
        fill: PALETTE[idx % PALETTE.length],
      }))
      .filter((d) => Number.isFinite(d.x) && Number.isFinite(d.y));
  }, [results]);

  if (data.length === 0) return null;

  return (
    <div style={{ width: '100%', height: 320 }}>
      <ResponsiveContainer>
        <ScatterChart margin={{ top: 20, right: 30, bottom: 30, left: 10 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#2a3142" />
          <XAxis
            type="number"
            dataKey="x"
            name="MDD"
            stroke="#8b949e"
            tick={{ fontSize: 11 }}
            label={{ value: '위험 (MDD %)', position: 'insideBottom', offset: -10, fill: '#8b949e', fontSize: 12 }}
          />
          <YAxis
            type="number"
            dataKey="y"
            name="수익률"
            stroke="#8b949e"
            tick={{ fontSize: 11 }}
            label={{ value: '수익률 (%)', angle: -90, position: 'insideLeft', fill: '#8b949e', fontSize: 12 }}
          />
          <ZAxis type="number" dataKey="z" range={[60, 360]} name="거래수" />
          <ReferenceLine y={0} stroke="#444c5e" strokeDasharray="4 4" />
          <Tooltip
            cursor={{ strokeDasharray: '3 3' }}
            contentStyle={{ background: '#181c24', border: '1px solid #2a3142', borderRadius: 8, fontSize: 12 }}
            formatter={(value: number, name: string) => {
              if (name === 'MDD') return [`${value.toFixed(2)}%`, '위험 (MDD)'];
              if (name === '수익률') return [`${value.toFixed(2)}%`, '수익률'];
              if (name === '거래수') return [Math.round(value), '거래수'];
              return [value, name];
            }}
            labelFormatter={() => ''}
          />
          <Scatter data={data} fillOpacity={0.85}>
            <LabelList dataKey="name" position="top" style={{ fontSize: 11, fill: '#c9d1d9' }} />
            {data.map((d, i) => (
              <Cell key={i} fill={d.fill} />
            ))}
          </Scatter>
        </ScatterChart>
      </ResponsiveContainer>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: 4, textAlign: 'center' }}>
        오른쪽 위로 갈수록 우수 (점 크기 = 거래수). 0% 기준선 참고.
      </div>
    </div>
  );
}
