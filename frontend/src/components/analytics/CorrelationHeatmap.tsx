import { useMemo } from 'react';

interface CurveResult {
  strategyName: string;
  equityCurve: number[];
}

/**
 * 전략 간 수익률 상관관계 히트맵.
 * 자산곡선에서 일간(또는 봉간) 수익률을 구해 Pearson 상관계수 매트릭스를 그린다.
 * 상관이 낮을수록 분산 효과가 큼 → 포트폴리오 구성에 유용.
 */
function toReturns(curve: number[]): number[] {
  const out: number[] = [];
  for (let i = 1; i < curve.length; i++) {
    const prev = curve[i - 1];
    if (prev > 0) out.push(curve[i] / prev - 1);
  }
  return out;
}

function pearson(a: number[], b: number[]): number {
  const n = Math.min(a.length, b.length);
  if (n < 2) return 0;
  // 길이가 다르면 뒤쪽(최근)을 기준으로 정렬
  const aa = a.slice(a.length - n);
  const bb = b.slice(b.length - n);
  const ma = aa.reduce((s, v) => s + v, 0) / n;
  const mb = bb.reduce((s, v) => s + v, 0) / n;
  let cov = 0, va = 0, vb = 0;
  for (let i = 0; i < n; i++) {
    const da = aa[i] - ma;
    const db = bb[i] - mb;
    cov += da * db; va += da * da; vb += db * db;
  }
  const denom = Math.sqrt(va * vb);
  return denom === 0 ? 0 : cov / denom;
}

// 상관계수(-1~1)를 색으로: 음수=파랑, 0=중립, 양수=빨강
function corrColor(c: number): string {
  const t = Math.max(-1, Math.min(1, c));
  if (t >= 0) {
    // 0 → 투명, 1 → 진한 빨강
    return `rgba(239, 68, 68, ${(t * 0.8).toFixed(2)})`;
  }
  return `rgba(59, 130, 246, ${(Math.abs(t) * 0.8).toFixed(2)})`;
}

export function CorrelationHeatmap({ results }: { results: CurveResult[] }) {
  const { labels, matrix, avgOffDiag } = useMemo(() => {
    const valid = results.filter((r) => r.equityCurve && r.equityCurve.length > 2);
    const labels = valid.map((r) => r.strategyName);
    const returns = valid.map((r) => toReturns(r.equityCurve));
    const n = valid.length;
    const matrix: number[][] = [];
    let sum = 0, cnt = 0;
    for (let i = 0; i < n; i++) {
      matrix[i] = [];
      for (let j = 0; j < n; j++) {
        const c = i === j ? 1 : pearson(returns[i], returns[j]);
        matrix[i][j] = c;
        if (i < j) { sum += c; cnt++; }
      }
    }
    return { labels, matrix, avgOffDiag: cnt ? sum / cnt : 0 };
  }, [results]);

  if (labels.length < 2) {
    return <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>상관관계 분석에는 2개 이상의 전략이 필요합니다.</div>;
  }

  // 라벨 축약
  const shortLabel = (s: string, max = 10) => (s.length > max ? s.slice(0, max - 1) + '…' : s);
  const cell = 56;
  const headW = 110;

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'baseline', gap: 10, flexWrap: 'wrap', marginBottom: 8 }}>
        <p style={{ margin: 0, fontSize: '0.78rem', color: 'var(--text-muted)' }}>
          수익률 Pearson 상관계수. 낮을수록(0에 가까울수록) 분산 효과가 큽니다.
        </p>
        <span style={{ fontSize: '0.78rem', marginLeft: 'auto' }}>
          평균 상관:{' '}
          <strong style={{ color: avgOffDiag < 0.5 ? 'var(--success, #22c55e)' : avgOffDiag < 0.8 ? '#f59e0b' : 'var(--error, #ef4444)' }}>
            {avgOffDiag.toFixed(2)}
          </strong>
        </span>
      </div>

      <div style={{ overflowX: 'auto' }}>
        <table style={{ borderCollapse: 'collapse', fontSize: '0.75rem' }}>
          <thead>
            <tr>
              <th style={{ width: headW, minWidth: headW }} />
              {labels.map((l, j) => (
                <th key={j} title={l} style={{ width: cell, minWidth: cell, padding: '4px 2px', textAlign: 'center', color: 'var(--text-muted)', fontWeight: 500 }}>
                  {shortLabel(l, 8)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {labels.map((rowLabel, i) => (
              <tr key={i}>
                <th
                  title={rowLabel}
                  style={{ width: headW, minWidth: headW, maxWidth: headW, textAlign: 'right', padding: '2px 8px', color: 'var(--text-muted)', fontWeight: 500, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}
                >
                  {shortLabel(rowLabel, 14)}
                </th>
                {matrix[i].map((c, j) => (
                  <td
                    key={j}
                    title={`${rowLabel} vs ${labels[j]}: ${c.toFixed(3)}`}
                    style={{
                      width: cell, height: cell, minWidth: cell, textAlign: 'center',
                      background: i === j ? 'var(--surface-hover)' : corrColor(c),
                      border: '1px solid var(--border)',
                      fontFamily: 'var(--font-mono)',
                      fontWeight: i === j ? 700 : 500,
                      color: Math.abs(c) > 0.6 ? '#fff' : 'inherit',
                    }}
                  >
                    {c.toFixed(2)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginTop: 10, fontSize: '0.72rem', color: 'var(--text-muted)' }}>
        <span>-1</span>
        <span style={{ width: 60, height: 10, borderRadius: 3, background: 'rgba(59,130,246,0.8)' }} />
        <span style={{ width: 30, height: 10, borderRadius: 3, background: 'var(--surface-hover)' }} />
        <span style={{ width: 60, height: 10, borderRadius: 3, background: 'rgba(239,68,68,0.8)' }} />
        <span>+1</span>
        <span style={{ marginLeft: 8 }}>파랑=역상관 · 빨강=양의 상관</span>
      </div>
    </div>
  );
}
