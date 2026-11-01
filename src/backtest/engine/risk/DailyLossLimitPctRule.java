package backtest.engine.risk;

/**
 * 초기자본 대비 일일 최대 손실 비율 제한.
 */
public record DailyLossLimitPctRule(double maxDailyLossPct) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.initialCapital() <= 0) return RiskDecision.ALLOW;
        double dailyLossPct = (ctx.dailyPnL() / ctx.initialCapital()) * 100;
        if (dailyLossPct >= -maxDailyLossPct) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
