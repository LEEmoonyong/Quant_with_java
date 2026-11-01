package backtest.engine.risk;

/**
 * 변동성 급등 시 신규 진입 차단.
 * currentVolatility > baselineVolatility * multiplier 이면 BLOCK_ENTRY.
 * baselineVolatility는 RiskEngine에서 N일 평균으로 산출.
 */
public record VolatilitySpikeRelativeRule(double multiplier) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.baselineVolatility() <= 0) return RiskDecision.ALLOW;
        double threshold = ctx.baselineVolatility() * multiplier;
        if (ctx.currentVolatility() <= threshold) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
