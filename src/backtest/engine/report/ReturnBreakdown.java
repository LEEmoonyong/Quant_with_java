package backtest.engine.report;

import java.util.Map;

/**
 * 월별/연별 수익률 분해.
 */
public record ReturnBreakdown(
        Map<String, Double> monthlyReturns,
        Map<Integer, Double> yearlyReturns
) {
    public static ReturnBreakdown empty() {
        return new ReturnBreakdown(Map.of(), Map.of());
    }
}
