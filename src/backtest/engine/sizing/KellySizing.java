package backtest.engine.sizing;

/**
 * Kelly criterion 기반 포지션 사이징 (확장 포인트).
 * 추후 승률·손익비 기반 최적 포지션 비율 계산 구현 예정.
 * 현재는 FixedPercentSizing로 위임.
 */
public record KellySizing(double fallbackPercent, double kellyFraction) implements PositionSizingStrategy {

    public static final double DEFAULT_FALLBACK = 0.99;
    public static final double DEFAULT_KELLY_FRACTION = 0.5;

    public KellySizing {
        if (fallbackPercent <= 0 || fallbackPercent > 1) {
            throw new IllegalArgumentException("fallbackPercent는 0 초과 1 이하여야 합니다. 입력값: " + fallbackPercent);
        }
        if (kellyFraction <= 0 || kellyFraction > 1) {
            throw new IllegalArgumentException("kellyFraction은 0 초과 1 이하여야 합니다. 입력값: " + kellyFraction);
        }
    }

    public static KellySizing of(double fallbackPercent, double kellyFraction) {
        return new KellySizing(fallbackPercent, kellyFraction);
    }

    @Override
    public double calculateQuantity(PositionSizingContext ctx) {
        return FixedPercentSizing.of(fallbackPercent).calculateQuantity(ctx);
    }
}
