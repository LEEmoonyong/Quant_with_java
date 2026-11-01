package backtest.engine.risk;

/**
 * 서킷 브레이커. 일일 손실 또는 MDD 임계 초과 시 전체 거래 중지.
 */
public record CircuitBreakerRule(double dailyLossTriggerPct, double mddTriggerPct) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        double dailyLossPct = ctx.initialCapital() > 0
                ? (ctx.dailyPnL() / ctx.initialCapital()) * 100 : 0;
        double mdd = ctx.currentDrawdownPct();

        if (dailyLossPct <= -dailyLossTriggerPct || mdd >= mddTriggerPct) {
            return RiskDecision.CIRCUIT_BREAKER;
        }
        return RiskDecision.ALLOW;
    }
}
