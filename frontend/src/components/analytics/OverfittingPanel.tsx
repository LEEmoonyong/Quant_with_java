import { useMemo } from 'react';
import type { OptimizationRunDto } from '../../types';

/**
 * 과최적화(Overfitting) 진단.
 * 파라미터 최적화 결과(여러 trial의 in-sample / out-of-sample)를 입력받아:
 *  - Deflated Sharpe Ratio (근사): 다중검정(N회 시도)을 보정한 최고 Sharpe의 신뢰도
 *  - IS→OOS 성능 저하율
 *  - IS-OOS 순위 상관 (Spearman): 낮으면 in-sample 성과가 미래를 예측하지 못함
 *  - 종합 과최적화 위험도
 *
 * 모든 지표는 표준 가정(정규분포 등) 하의 근사치이며 참고용입니다.
 */

const EULER = 0.5772156649;

// 표준정규 CDF (Φ)
function normCdf(x: number): number {
  // Abramowitz & Stegun 7.1.26 기반
  const t = 1 / (1 + 0.2316419 * Math.abs(x));
  const d = 0.3989422804014327 * Math.exp(-x * x / 2);
  const p = d * t * (0.31938153 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
  return x >= 0 ? 1 - p : p;
}

// 표준정규 역함수 (probit) — Acklam 근사
function normInv(p: number): number {
  if (p <= 0) return -Infinity;
  if (p >= 1) return Infinity;
  const a = [-39.6968302866538, 220.946098424521, -275.928510446969, 138.357751867269, -30.6647980661472, 2.50662827745924];
  const b = [-54.4760987982241, 161.585836858041, -155.698979859887, 66.8013118877197, -13.2806815528857];
  const c = [-0.00778489400243029, -0.322396458041136, -2.40075827716184, -2.54973253934373, 4.37466414146497, 2.93816398269878];
  const d = [0.00778469570904146, 0.32246712907004, 2.445134137143, 3.75440866190742];
  const plow = 0.02425, phigh = 1 - plow;
  let q, r;
  if (p < plow) {
    q = Math.sqrt(-2 * Math.log(p));
    return (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1);
  } else if (p <= phigh) {
    q = p - 0.5; r = q * q;
    return (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1);
  } else {
    q = Math.sqrt(-2 * Math.log(1 - p));
    return -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1);
  }
}

function mean(a: number[]) { return a.length ? a.reduce((s, v) => s + v, 0) / a.length : 0; }
function std(a: number[]) {
  if (a.length < 2) return 0;
  const m = mean(a);
  return Math.sqrt(a.reduce((s, v) => s + (v - m) ** 2, 0) / (a.length - 1));
}

function rankArray(a: number[]): number[] {
  const idx = a.map((v, i) => [v, i] as const).sort((x, y) => x[0] - y[0]);
  const ranks = new Array(a.length).fill(0);
  for (let r = 0; r < idx.length; r++) ranks[idx[r][1]] = r + 1;
  return ranks;
}

function spearman(a: number[], b: number[]): number {
  const n = Math.min(a.length, b.length);
  if (n < 2) return 0;
  const ra = rankArray(a.slice(0, n));
  const rb = rankArray(b.slice(0, n));
  const ma = mean(ra), mb = mean(rb);
  let cov = 0, va = 0, vb = 0;
  for (let i = 0; i < n; i++) {
    cov += (ra[i] - ma) * (rb[i] - mb);
    va += (ra[i] - ma) ** 2; vb += (rb[i] - mb) ** 2;
  }
  const denom = Math.sqrt(va * vb);
  return denom === 0 ? 0 : cov / denom;
}

export function OverfittingPanel({ results }: { results: OptimizationRunDto[] }) {
  const analysis = useMemo(() => {
    const N = results.length;
    if (N < 2) return null;

    const isSharpes = results.map((r) => r.inSample.sharpeRatio);
    const srStd = std(isSharpes);
    const srMax = Math.max(...isSharpes);

    // 귀무가설 하 기대 최고 Sharpe (Bailey & López de Prado)
    const z1 = normInv(1 - 1 / N);
    const z2 = normInv(1 - 1 / (N * Math.E));
    const expectedMaxSR = srStd * ((1 - EULER) * z1 + EULER * z2);
    const haircut = srMax - expectedMaxSR;

    // Deflated Sharpe 근사: 최고 SR이 귀무 기대치를 초과할 확률
    const dsr = srStd > 0 ? normCdf((srMax - expectedMaxSR) / srStd) : (srMax > 0 ? 1 : 0);

    // IS-best trial 의 OOS 성과
    const hasOos = results.some((r) => r.outOfSample != null);
    let degradation: number | null = null;
    let spearmanCorr: number | null = null;
    let oosOfBest: number | null = null;
    let isBest: number | null = null;
    if (hasOos) {
      const isScores = results.map((r) => r.inSampleScore);
      const oosScores = results.map((r) => r.outOfSampleScore ?? 0);
      spearmanCorr = spearman(isScores, oosScores);
      // IS 점수 최고 trial
      let bestIdx = 0;
      for (let i = 1; i < N; i++) if (isScores[i] > isScores[bestIdx]) bestIdx = i;
      isBest = isScores[bestIdx];
      oosOfBest = oosScores[bestIdx];
      if (isBest !== 0) degradation = (1 - oosOfBest / isBest) * 100;
    }

    // 종합 위험도 점수 (0~100, 높을수록 위험)
    let risk = 0;
    if (dsr < 0.95) risk += (0.95 - dsr) * 100;            // DSR 낮으면 위험
    if (spearmanCorr != null && spearmanCorr < 0.5) risk += (0.5 - spearmanCorr) * 60;
    if (degradation != null && degradation > 30) risk += Math.min(40, degradation - 30);
    risk = Math.min(100, risk);
    const level = risk < 25 ? '낮음' : risk < 55 ? '중간' : '높음';

    return { N, srMax, srStd, expectedMaxSR, haircut, dsr, hasOos, degradation, spearmanCorr, oosOfBest, isBest, risk, level };
  }, [results]);

  if (!analysis) {
    return (
      <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>
        과최적화 진단에는 2개 이상의 시도(trial)가 필요합니다.
      </div>
    );
  }

  const GREEN = 'var(--success, #22c55e)';
  const AMBER = '#f59e0b';
  const RED = 'var(--error, #ef4444)';
  const levelColor = analysis.level === '낮음' ? GREEN : analysis.level === '중간' ? AMBER : RED;

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap', marginBottom: 4 }}>
        <h4 style={{ margin: 0 }}>과최적화 진단</h4>
        <span style={{
          fontSize: '0.78rem', fontWeight: 700, padding: '3px 12px', borderRadius: 999,
          background: `${levelColor}1f`, color: levelColor, border: `1px solid ${levelColor}55`,
        }}>
          위험도 {analysis.level} ({analysis.risk.toFixed(0)}/100)
        </span>
        <span style={{ marginLeft: 'auto', fontSize: '0.72rem', color: 'var(--text-muted)' }}>{analysis.N}개 시도 기준 · 근사치</span>
      </div>
      <p style={{ margin: '0 0 12px 0', fontSize: '0.78rem', color: 'var(--text-muted)' }}>
        많은 조합을 탐색할수록 "우연히 좋아 보이는" 파라미터가 나옵니다. 그 성과가 진짜인지 검증합니다.
      </p>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 8 }}>
        <Stat
          label="Deflated Sharpe (근사)"
          value={(analysis.dsr * 100).toFixed(1) + '%'}
          color={analysis.dsr >= 0.95 ? GREEN : analysis.dsr >= 0.8 ? AMBER : RED}
          hint="다중검정 보정 후 최고 Sharpe가 우연이 아닐 확률. 95% 이상이면 신뢰도 높음"
        />
        <Stat
          label="최고 Sharpe"
          value={analysis.srMax.toFixed(2)}
          hint="모든 시도 중 최고 in-sample Sharpe"
        />
        <Stat
          label="귀무 기대 최고 Sharpe"
          value={analysis.expectedMaxSR.toFixed(2)}
          hint="아무 엣지가 없어도 이만큼의 시도를 하면 우연히 기대되는 최고 Sharpe"
        />
        <Stat
          label="Sharpe Haircut"
          value={analysis.haircut.toFixed(2)}
          color={analysis.haircut > 0 ? GREEN : RED}
          hint="최고 Sharpe − 귀무 기대치. 0 이하이면 사실상 우연"
        />
        {analysis.hasOos && analysis.spearmanCorr != null && (
          <Stat
            label="IS-OOS 순위 상관"
            value={analysis.spearmanCorr.toFixed(2)}
            color={analysis.spearmanCorr >= 0.5 ? GREEN : analysis.spearmanCorr >= 0.2 ? AMBER : RED}
            hint="in-sample 순위가 out-of-sample 순위를 예측하는 정도(Spearman). 낮으면 최적화가 무의미"
          />
        )}
        {analysis.hasOos && analysis.degradation != null && (
          <Stat
            label="IS→OOS 성능 저하"
            value={(analysis.degradation >= 0 ? '-' : '+') + Math.abs(analysis.degradation).toFixed(0) + '%'}
            color={analysis.degradation <= 20 ? GREEN : analysis.degradation <= 50 ? AMBER : RED}
            hint="최적 파라미터의 out-of-sample 점수가 in-sample 대비 떨어진 정도"
          />
        )}
      </div>

      {!analysis.hasOos && (
        <div style={{ marginTop: 10, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
          ℹ️ Train/Test 분할(trainRatio) 결과가 없어 IS→OOS 검증은 생략되었습니다. trainRatio를 설정하면 더 정확한 진단이 가능합니다.
        </div>
      )}
    </div>
  );
}

function Stat({ label, value, color, hint }: { label: string; value: string; color?: string; hint?: string }) {
  return (
    <div title={hint} style={{ display: 'flex', flexDirection: 'column', gap: 2, padding: '8px 12px', borderRadius: 8, background: 'var(--surface)', border: '1px solid var(--border)' }}>
      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{label}</span>
      <span style={{ fontSize: '1.05rem', fontWeight: 700, color: color ?? 'inherit', fontFamily: 'var(--font-mono)' }}>{value}</span>
    </div>
  );
}
