package backtest.engine.risk;

/**
 * 종목당 최대 손실 한도.
 */
public record PerSymbolLossLimitRule(double maxLossAmount) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.symbolPnL() >= -maxLossAmount) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
