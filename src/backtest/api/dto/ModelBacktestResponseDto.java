package backtest.api.dto;

import java.util.List;

/**
 * 4-카테고리 모델 포트폴리오 백테스트 결과.
 * - equityCurve / benchmarkCurve는 KRW 기준
 * - allocationOverTime: 각 시점의 카테고리별 평가액
 * - finalAllocation: 종료 시점 최종 비중 (대기현금 포함)
 */
public record ModelBacktestResponseDto(
        String modelName,
        List<String> timestamps,
        List<Double> equityCurve,
        List<Double> benchmarkCurve,
        List<AllocationSnapshot> allocationOverTime,
        FinalAllocationDto finalAllocation,
        MetricsDto metrics,
        List<RebalanceEvent> rebalanceEvents,
        List<HoldingSeriesDto> holdingsOverTime,
        List<RebalancePeriodDto> rebalancePeriods,
        List<String> warnings
) {
    public record AllocationSnapshot(
            String timestamp,
            double equityValue,
            double bondValue,
            double alternativeValue,
            double pendingCashValue,
            double cashValue
    ) {}

    public record FinalAllocationDto(
            double equityValue,
            double bondValue,
            double alternativeValue,
            double pendingCashValue,
            double cashValue,
            double totalValue,
            double equityPct,
            double bondPct,
            double alternativePct,
            double pendingCashPct,
            double cashPct
    ) {}

    public record MetricsDto(
            double totalReturnPct,
            double cagrPct,
            double maxDrawdownPct,
            double volatilityPct,
            double sharpeRatio,
            double benchmarkTotalReturnPct,
            double alphaPct
    ) {}

    public record RebalanceEvent(
            String timestamp,
            double totalValueBefore,
            String description
    ) {}

    /**
     * 각 holding(전략·종목·채권·대체·통화)의 일자별 평가액 시리즈.
     * values.size() == timestamps.size().
     */
    public record HoldingSeriesDto(
            String category,        // EQUITY_STRATEGY / EQUITY_SYMBOL / BOND / ALTERNATIVE / CASH / PENDING_CASH
            String holdingId,       // strategyId / ticker / currency code / alt key
            String displayName,
            List<Double> values,            // 일자별 KRW 평가액 (자본 이동 포함)
            List<Double> marketReturnIndex  // 일자별 시장 변동 누적 인덱스 (1.0 시작, 리밸런싱 영향 없음)
    ) {}

    /**
     * 리밸런싱 주기별 구간 분석 (전체 기간을 리밸런싱 시점으로 나눈 구간들).
     */
    public record RebalancePeriodDto(
            int periodIndex,
            String startDate,
            String endDate,
            double startTotal,
            double endTotal,
            double totalReturnPct,
            CategoryReturnsDto categoryReturns
    ) {}

    public record CategoryReturnsDto(
            double equityStartValue,
            double equityEndValue,
            double equityReturnPct,
            double bondStartValue,
            double bondEndValue,
            double bondReturnPct,
            double alternativeStartValue,
            double alternativeEndValue,
            double alternativeReturnPct,
            double cashStartValue,
            double cashEndValue,
            double cashReturnPct,
            double pendingCashStartValue,
            double pendingCashEndValue
    ) {}
}
