import { useMemo } from 'react';
import {
  ScatterChart, Scatter, XAxis, YAxis, ZAxis, CartesianGrid, Tooltip,
  ResponsiveContainer, ReferenceLine, Cell,
} from 'recharts';
import type { TradeLogDto } from '../../types';

/**
 * MAE/MFE (최대 역행/순행) 분석.
 * - MAE vs 손익: 손절 폭이 적정한지 (손실 거래의 MAE가 크면 손절이 늦음)
 * - MFE vs 손익: 익절 폭이 적정한지 (이긴 거래가 큰 MFE를 반납하면 익절이 늦음)
 */
export function MaeMfeAnalysis({ tradeLogs }: { tradeLogs: TradeLogDto[] }) {
  const data = useMemo(() => {
    return tradeLogs
      .filter((t) => t.mfePercent != null && t.maePercent != null)
      .map((t) => ({
        ret: +t.returnPercent.toFixed(2),
        // MAE는 보통 음수(불리). 양수로 들어오면 절댓값으로 표시.
        mae: +Math.abs(t.maePercent ?? 0).toFixed(2),
        mfe: +Math.abs(t.mfePercent ?? 0).toFixed(2),
        win: t.returnPercent >= 0,
        exitReason: t.exitReason,
      }));
  }, [tradeLogs]);

  const stats = useMemo(() => {
    if (data.length === 0) return null;
    const winners = data.filter((d) => d.win);
    const losers = data.filter((d) => !d.win);
    const avg = (arr: number[]) => (arr.length ? arr.reduce((a, b) => a + b, 0) / arr.length : 0);
    // 평균적으로 익절 거래가 반납한 비율 = (MFE - 수익) / MFE
    const giveBack = winners
      .filter((d) => d.mfe > 0)
      .map((d) => ((d.mfe - d.ret) / d.mfe) * 100);
    return {
      avgWinnerMfe: avg(winners.map((d) => d.mfe)),
      avgWinnerMae: avg(winners.map((d) => d.mae)),
      avgLoserMae: avg(losers.map((d) => d.mae)),
      avgLoserMfe: avg(losers.map((d) => d.mfe)),
      avgGiveBack: avg(giveBack),
      edgeRatio: avg(data.map((d) => d.mfe)) / (avg(data.map((d) => d.mae)) || 1),
    };
  }, [data]);

  if (data.length === 0) {
    return (
      <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>
        MAE/MFE 데이터가 있는 거래가 없습니다.
      </div>
    );
  }

  const GREEN = 'var(--success, #22c55e)';
  const RED = 'var(--error, #ef4444)';

  const tooltipStyle = {
    background: 'var(--surface)', border: '1px solid var(--border)',
    borderRadius: 8, fontSize: '0.8rem',
  };

  return (
    <div>
      <h4 style={{ margin: '0 0 4px 0' }}>MAE / MFE 분석</h4>
      <p style={{ margin: '0 0 12px 0', fontSize: '0.78rem', color: 'var(--text-muted)' }}>
        MAE(최대 역행) = 보유 중 겪은 최대 평가손실, MFE(최대 순행) = 최대 평가이익. 손절/익절 폭의 적정성을 진단합니다.
      </p>

      {stats && (
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 14 }}>
          <StatBadge label="이긴 거래 평균 MFE" value={`${stats.avgWinnerMfe.toFixed(2)}%`} color={GREEN} />
          <StatBadge label="이긴 거래 이익 반납" value={`${stats.avgGiveBack.toFixed(0)}%`} hint="MFE 대비 반납 비율 (낮을수록 익절 타이밍 좋음)" />
          <StatBadge label="진 거래 평균 MAE" value={`${stats.avgLoserMae.toFixed(2)}%`} color={RED} />
          <StatBadge label="Edge Ratio" value={stats.edgeRatio.toFixed(2)} hint="평균 MFE / 평균 MAE. 1보다 크면 순행이 역행보다 큼" color={stats.edgeRatio >= 1 ? GREEN : RED} />
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: 12 }}>
        {/* MAE vs 손익 */}
        <ScatterPanel
          title="MAE vs 손익"
          subtitle="손실 거래가 오른쪽(큰 MAE)으로 갈수록 손절이 늦은 것"
          data={data}
          xKey="mae"
          xLabel="MAE %"
          tooltipStyle={tooltipStyle}
        />
        {/* MFE vs 손익 */}
        <ScatterPanel
          title="MFE vs 손익"
          subtitle="이익 거래가 위(큰 수익)에 못 미치고 큰 MFE면 익절이 늦은 것"
          data={data}
          xKey="mfe"
          xLabel="MFE %"
          tooltipStyle={tooltipStyle}
        />
      </div>
    </div>
  );
}

function ScatterPanel({ title, subtitle, data, xKey, xLabel, tooltipStyle }: {
  title: string;
  subtitle: string;
  data: Array<{ ret: number; mae: number; mfe: number; win: boolean; exitReason: string }>;
  xKey: 'mae' | 'mfe';
  xLabel: string;
  tooltipStyle: React.CSSProperties;
}) {
  const GREEN = 'var(--success, #22c55e)';
  const RED = 'var(--error, #ef4444)';
  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: '10px 8px 4px' }}>
      <div style={{ fontSize: '0.82rem', fontWeight: 600, marginBottom: 2, paddingLeft: 6 }}>{title}</div>
      <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginBottom: 6, paddingLeft: 6 }}>{subtitle}</div>
      <div style={{ width: '100%', height: 260 }}>
        <ResponsiveContainer>
          <ScatterChart margin={{ top: 8, right: 12, left: 4, bottom: 16 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
            <XAxis
              type="number" dataKey={xKey} name={xLabel}
              stroke="var(--text-muted)" tick={{ fontSize: 10 }}
              label={{ value: xLabel, position: 'insideBottom', offset: -8, fontSize: 10, fill: 'var(--text-muted)' }}
              tickFormatter={(v) => v + '%'}
            />
            <YAxis
              type="number" dataKey="ret" name="손익 %"
              stroke="var(--text-muted)" tick={{ fontSize: 10 }}
              tickFormatter={(v) => v + '%'}
            />
            <ZAxis range={[40, 40]} />
            <ReferenceLine y={0} stroke="var(--text-muted)" strokeDasharray="3 3" />
            <Tooltip
              cursor={{ strokeDasharray: '3 3' }}
              contentStyle={tooltipStyle}
              formatter={(val: number, name: string) => [`${val}%`, name]}
            />
            <Scatter data={data} isAnimationActive={false}>
              {data.map((d, i) => (
                <Cell key={i} fill={d.win ? GREEN : RED} fillOpacity={0.6} />
              ))}
            </Scatter>
          </ScatterChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}

function StatBadge({ label, value, color, hint }: { label: string; value: string; color?: string; hint?: string }) {
  return (
    <div
      title={hint}
      style={{
        display: 'flex', flexDirection: 'column', gap: 2, minWidth: 130,
        padding: '8px 12px', borderRadius: 8,
        background: 'var(--surface)', border: '1px solid var(--border)',
      }}
    >
      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{label}</span>
      <span style={{ fontSize: '1.05rem', fontWeight: 700, color: color ?? 'inherit', fontFamily: 'var(--font-mono)' }}>{value}</span>
    </div>
  );
}
