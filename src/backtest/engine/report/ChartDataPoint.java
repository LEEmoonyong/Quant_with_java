package backtest.engine.report;

import java.time.LocalDateTime;

/**
 * 전략 vs 벤치마크 누적수익률 차트용 데이터 포인트.
 */
public record ChartDataPoint(
        LocalDateTime timestamp,
        double strategyCumulativeReturnPct,
        double benchmarkCumulativeReturnPct,
        double strategyDrawdownPct,
        double benchmarkDrawdownPct
) {}
