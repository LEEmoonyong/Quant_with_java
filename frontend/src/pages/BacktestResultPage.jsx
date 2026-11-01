import { useLocation } from 'react-router-dom';
import { EquityCurveChart } from '../components/charts/EquityCurveChart';
import { ReturnComparisonChart } from '../components/charts/ReturnComparisonChart';
import { MddChart } from '../components/charts/MddChart';

export function BacktestResultPage() {
  const { state } = useLocation();
  const singleResult = state?.singleResult;
  const compareResults = state?.compareResults;

  const results = compareResults ?? (singleResult ? [{
    strategyName: singleResult.strategyName,
    totalReturn: singleResult.totalReturn,
    winRate: singleResult.winRate,
    maxDrawdown: singleResult.maxDrawdown,
    sharpeRatio: singleResult.sharpeRatio,
    tradeCount: singleResult.tradeCount
  }] : []);

  const equityCurve = singleResult?.equityCurve ?? [];

  return (
    <div style={{ padding: '2rem' }}>
      <h1>백테스트 결과 대시보드</h1>

      {results.length === 0 && (
        <p style={{ color: '#64748b' }}>전략 설정 또는 전략 비교 페이지에서 백테스트를 실행하세요.</p>
      )}

      {results.length > 0 && (
        <>
          <section style={{ marginBottom: '2rem' }}>
            <h2>성과 요약</h2>
            <table style={{ borderCollapse: 'collapse', width: '100%', maxWidth: 700 }}>
              <thead>
                <tr style={{ borderBottom: '2px solid #e2e8f0' }}>
                  <th style={{ textAlign: 'left', padding: 8 }}>전략</th>
                  <th style={{ textAlign: 'right', padding: 8 }}>수익률(%)</th>
                  <th style={{ textAlign: 'right', padding: 8 }}>승률(%)</th>
                  <th style={{ textAlign: 'right', padding: 8 }}>MDD(%)</th>
                  <th style={{ textAlign: 'right', padding: 8 }}>샤프</th>
                  <th style={{ textAlign: 'right', padding: 8 }}>거래수</th>
                </tr>
              </thead>
              <tbody>
                {results.map((r, i) => (
                  <tr key={i} style={{ borderBottom: '1px solid #e2e8f0' }}>
                    <td style={{ padding: 8 }}>{r.strategyName}</td>
                    <td style={{ textAlign: 'right', padding: 8, color: r.totalReturn >= 0 ? '#22c55e' : '#ef4444' }}>
                      {r.totalReturn.toFixed(2)}%
                    </td>
                    <td style={{ textAlign: 'right', padding: 8 }}>{r.winRate.toFixed(1)}%</td>
                    <td style={{ textAlign: 'right', padding: 8 }}>{r.maxDrawdown.toFixed(2)}%</td>
                    <td style={{ textAlign: 'right', padding: 8 }}>{r.sharpeRatio.toFixed(2)}</td>
                    <td style={{ textAlign: 'right', padding: 8 }}>{r.tradeCount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>

          {results.length > 1 && (
            <section style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem', marginBottom: '2rem' }}>
              <div style={{ height: 300 }}>
                <ReturnComparisonChart results={results} />
              </div>
              <div style={{ height: 300 }}>
                <MddChart results={results} />
              </div>
            </section>
          )}

          {equityCurve.length > 0 && (
            <section style={{ height: 400 }}>
              <EquityCurveChart equityCurve={equityCurve} title="자산곡선" />
            </section>
          )}
        </>
      )}
    </div>
  );
}
