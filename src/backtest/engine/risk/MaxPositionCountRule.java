package backtest.engine.risk;

/**
 * 포지션 수 상한. 초과 시 신규 진입 차단.
 */
public record MaxPositionCountRule(int maxPositionCount) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.positionCount() < maxPositionCount) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
