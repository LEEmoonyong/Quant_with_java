package backtest.engine.rule;

/**
 * 기업가치 규칙 공통 비교 로직.
 */
final class ValuationRules {

    private ValuationRules() {}

    /**
     * 기업가치 지표는 시계열 돌파(CROSSES_ABOVE 등)보다 수준 비교가 자연스러우므로
     * 대소 비교 연산자만 지원한다. 그 외 연산자는 미충족으로 처리한다.
     */
    static boolean matches(double value, ConditionOperator op, double threshold) {
        return switch (op) {
            case GT -> value > threshold;
            case LT -> value < threshold;
            case GTE -> value >= threshold;
            case LTE -> value <= threshold;
            default -> false;
        };
    }
}
