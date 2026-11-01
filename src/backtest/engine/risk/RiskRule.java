package backtest.engine.risk;

/**
 * 리스크 규칙. 독립적으로 평가.
 */
@FunctionalInterface
public interface RiskRule {

    /**
     * 현재 컨텍스트에서의 리스크 판정.
     */
    RiskDecision evaluate(RiskContext ctx);

    default String name() {
        return getClass().getSimpleName();
    }
}
