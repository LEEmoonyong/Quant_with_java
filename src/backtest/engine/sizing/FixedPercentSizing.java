package backtest.engine.sizing;

/**
 * 고정 자본 비율 기반 포지션 사이징. 기존 percent-of-equity 방식.
 * quantity = (cash * percent) / fillPrice
 */
public record FixedPercentSizing(double percent) implements PositionSizingStrategy {

    /** 기본 99% (기존 동작 유지) */
    public static final double DEFAULT_PERCENT = 0.99;

    public FixedPercentSizing {
        if (percent <= 0 || percent > 1) {
            throw new IllegalArgumentException("percent는 0 초과 1 이하여야 합니다. 입력값: " + percent);
        }
    }

    public static FixedPercentSizing of(double percent) {
        return new FixedPercentSizing(percent);
    }

    /** 기존 동작과 동일한 기본값 */
    public static FixedPercentSizing defaultSizing() {
        return new FixedPercentSizing(DEFAULT_PERCENT);
    }

    @Override
    public double calculateQuantity(PositionSizingContext ctx) {
        if (ctx.fillPrice() <= 0 || ctx.cash() <= 0) return 0;
        double available = ctx.cash() * percent;
        return Math.floor(available / ctx.fillPrice());
    }
}
