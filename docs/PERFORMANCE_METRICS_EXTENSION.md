# 성과 지표 확장 설계

## 추가된 지표

| 지표 | 계산식 | Edge Case 처리 |
|------|--------|----------------|
| **CAGR** | (final/initial)^(1/years)-1 | initial≤0, years≤0, final≤0 → 0 |
| **Sortino Ratio** | mean / downsideStd × √252 | downsideStd=0, 표본<2 → 0 |
| **Calmar Ratio** | CAGR / MDD | MDD=0 → 0 |
| **Expectancy** | winRate×avgWin - (1-winRate)×avgLoss | 항상 계산 (손실 없으면 avgLoss=0) |
| **Average Win** | sum(winning PnL) / wins | wins=0 → 0 |
| **Average Loss** | \|sum(losing PnL)\| / losses | losses=0 → 0 |
| **Payoff Ratio** | avgWin / avgLoss | avgLoss=0 → ∞ 또는 0 |
| **Recovery Factor** | netProfit / MDD_amount | MDD_amount=0 → ∞ 또는 0 |
| **Exposure Time** | holdingDays / totalDays × 100 | totalDays=0 → 0 |
| **Average Holding Period** | holdingDays / totalTrades | totalTrades=0 → 0 |
| **Monthly Return** | 월별 복리 수익률 | bars 없으면 빈 Map |
| **Yearly Return** | 연도별 복리 수익률 | bars 없으면 빈 Map |

## Rolling 확장 포인트

```java
public interface RollingMetricsProvider {
    List<Double> rollingSharpe(List<Double> equityCurve, int window);
    List<Double> rollingDrawdown(List<Double> equityCurve, int window);
    static RollingMetricsProvider defaultProvider() { ... }
}
```

- `RollingMetricsProvider.defaultProvider()`: 기본 구현
- 표본 부족, window<2 등 → 빈 리스트 반환

## 변경 파일

| 파일 | 변경 내용 |
|------|----------|
| `PerformanceMetrics.java` | 확장 필드 추가, 4-arg from(trades, equityCurve, capital, bars) |
| `BacktestEngine.java` | bars 전달 |
| `EventDrivenBacktestEngine.java` | bars 전달 |
| `MetricsCalculator.java` | core 기반으로 InstitutionalMetrics 구성 |
| `RollingMetricsProvider.java` | 신규 인터페이스 |
| `DefaultRollingMetricsProvider.java` | 신규 기본 구현 |
| `BacktestResponseDto.java` | ExtendedMetricsDto 추가 |
| `BacktestApiService.java` | extendedMetrics 반환 |
| `frontend/types.ts` | ExtendedMetricsDto 타입 추가 |

## API 응답 예시

```json
{
  "strategyName": "MaCrossover",
  "totalReturn": 5.2,
  "winRate": 55.0,
  "maxDrawdown": -3.1,
  "sharpeRatio": 0.8,
  "tradeCount": 42,
  "equityCurve": [1000000, ...],
  "extendedMetrics": {
    "cagrPct": 2.1,
    "sortinoRatio": 1.2,
    "calmarRatio": 0.68,
    "expectancy": 125.5,
    "averageWin": 500,
    "averageLoss": 250,
    "payoffRatio": 2.0,
    "recoveryFactor": 1.68,
    "exposurePct": 35.2,
    "avgHoldingPeriodDays": 5.3,
    "monthlyReturns": {"2024-01": 0.5, "2024-02": -0.2, ...},
    "yearlyReturns": {"2023": 3.1, "2024": 2.1}
  }
}
```
