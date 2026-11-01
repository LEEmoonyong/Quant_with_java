package backtest.api.dto;

import java.util.List;

/**
 * 4-카테고리 모델 포트폴리오 백테스트 요청.
 * - 자산군: equity / bond / alternative / cash (합 100%)
 * - 각 카테고리 내 holding의 weightPctWithinCategory 합 = 100
 * - 매수 신호 없는 STRATEGY 슬롯 → "주식 매수 대기 현금"으로 분리
 */
public record ModelBacktestRequestDto(
        String modelName,
        double equityPct,
        double bondPct,
        double alternativePct,
        double cashPct,
        List<EquityHoldingDto> equityHoldings,
        List<BondHoldingDto> bondHoldings,
        List<AlternativeHoldingDto> alternativeHoldings,
        List<CashHoldingDto> cashHoldings,
        String rebalanceFrequency, // NONE / MONTHLY / QUARTERLY / SEMI_ANNUAL / ANNUAL
        double initialCapital,
        String timeframe,
        String startDate,
        String endDate,
        String benchmarkSymbol
) {
    /** 주식 카테고리 holding: 전략(STRATEGY) 또는 단순 종목(SYMBOL) */
    public record EquityHoldingDto(
            String kind,          // STRATEGY | SYMBOL
            String id,            // strategyId 또는 ticker
            String displayName,
            double weightPctWithinCategory
    ) {}

    public record BondHoldingDto(
            String symbol,
            String displayName,
            double yieldPct,
            double weightPctWithinCategory
    ) {}

    public record AlternativeHoldingDto(
            String kind,                       // GOLD | SILVER | REAL_ESTATE | COMMODITY_ETF
            String symbol,                     // GLD/SLV/DBC 등 (REAL_ESTATE면 null)
            String displayName,
            double weightPctWithinCategory,
            Double customAnnualReturnPct       // REAL_ESTATE용 (null이면 시장데이터)
    ) {}

    public record CashHoldingDto(
            String currency,                   // KRW | USD | JPY | CNY | EUR | GBP
            String displayName,
            double annualRatePct,
            double weightPctWithinCategory
    ) {}
}
