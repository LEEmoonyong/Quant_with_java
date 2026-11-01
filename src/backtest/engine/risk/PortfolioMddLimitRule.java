package backtest.engine.risk;

/**
 * 포트폴리오 전체 MDD 제한.
 * 초과 시 BLOCK_ENTRY. 심하면 FORCE_EXIT.
 */
public record PortfolioMddLimitRule(double maxMddPct, boolean forceExitOnBreach) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        double mdd = ctx.currentDrawdownPct();
        if (mdd < maxMddPct) return RiskDecision.ALLOW;
        return forceExitOnBreach ? RiskDecision.FORCE_EXIT : RiskDecision.BLOCK_ENTRY;
    }
}
