package backtest.engine.risk;

/**
 * 일일 최대 손실 제한.
 */
public record DailyLossLimitRule(double maxDailyLossAmount) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.dailyPnL() >= -maxDailyLossAmount) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
