package backtest.engine.report;

import backtest.engine.PerformanceMetrics;

/**
 * 기관형 확장 성과 지표.
 * PerformanceMetrics 기반 + CAGR, Calmar, Sortino, Expectancy 등.
 */
public record InstitutionalMetrics(
        PerformanceMetrics core,
        double cagrPct,
        double calmarRatio,
        double sortinoRatio,
        double expectancy,
        double averageWin,
        double averageLoss,
        double payoffRatio,
        double recoveryFactor,
        double exposurePct,
        double avgHoldingPeriodDays,
        double turnover
) {
    /** core에서 바로 접근 */
    public double totalReturnPct() { return core.totalReturnPct(); }
    public double maxDrawdownPct() { return core.maxDrawdownPct(); }
    public double winRatePct() { return core.winRatePct(); }
    public int totalTrades() { return core.totalTrades(); }
    public double profitFactor() { return core.profitFactor(); }
    public double sharpeRatio() { return core.sharpeRatio(); }
}
