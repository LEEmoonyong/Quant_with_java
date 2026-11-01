package backtest.engine.risk;

/**
 * 변동성 급증 시 신규 진입 차단.
 * currentVolatility > threshold 시 BLOCK_ENTRY.
 */
public record VolatilitySpikeRule(double volatilityThreshold) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.currentVolatility() <= volatilityThreshold) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
