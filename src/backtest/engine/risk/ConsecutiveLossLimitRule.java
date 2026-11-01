package backtest.engine.risk;

/**
 * 연속 손실 횟수 제한.
 */
public record ConsecutiveLossLimitRule(int maxConsecutiveLosses) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.consecutiveLosses() < maxConsecutiveLosses) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
