package backtest.engine.rule;

import java.util.Map;

/**
 * 조건 연산자.
 * 지표 값과 임계값(또는 이전 값)을 비교하는 방식.
 */
public enum ConditionOperator {
    /** 현재 값 > 임계값 */
    GT,
    /** 현재 값 < 임계값 */
    LT,
    /** 현재 값 >= 임계값 */
    GTE,
    /** 현재 값 <= 임계값 */
    LTE,
    /** 이전 < 임계값 && 현재 >= 임계값 (상향 돌파) */
    CROSSES_ABOVE,
    /** 이전 > 임계값 && 현재 <= 임계값 (하향 돌파) */
    CROSSES_BELOW,
    /** fast 이전 <= slow 이전 && fast 현재 > slow 현재 (골든크로스) */
    CROSSOVER,
    /** fast 이전 >= slow 이전 && fast 현재 < slow 현재 (데드크로스) */
    CROSSUNDER,
    /** 터치 후 반등 (저점 터치 후 상승) - 지표별로 구현 다름 */
    TOUCH_REBOUND,
    /** 돌파 (고점/저점 돌파) */
    BREAKOUT,
    /** 플립 (상승↔하락 전환) - Supertrend, SAR 등 */
    FLIP;

    /** condition 문자열을 enum으로 변환. 하위 호환용 */
    public static ConditionOperator fromString(String s) {
        if (s == null || s.isBlank()) return GT;
        return switch (s.toUpperCase().replace(" ", "")) {
            case ">", "GT" -> GT;
            case "<", "LT" -> LT;
            case ">=", "GTE" -> GTE;
            case "<=", "LTE" -> LTE;
            case "CROSSESABOVE", "CROSS_ABOVE" -> CROSSES_ABOVE;
            case "CROSSESBELOW", "CROSS_BELOW" -> CROSSES_BELOW;
            case "CROSSOVER", "CROSS_OVER" -> CROSSOVER;
            case "CROSSUNDER", "CROSS_UNDER" -> CROSSUNDER;
            case "TOUCHREBOUND", "TOUCH_REBOUND" -> TOUCH_REBOUND;
            case "BREAKOUT" -> BREAKOUT;
            case "FLIP" -> FLIP;
            default -> GT;
        };
    }
}
