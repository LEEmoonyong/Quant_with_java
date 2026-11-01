package backtest.engine.sizing;

/**
 * 설정 기반 포지션 사이징.
 * FULL_CAPITAL: 가능한 최대 수량 (cash / fillPrice, 정수)
 * FIXED_CASH: 고정 금액 (positionSizeValue / fillPrice, 정수)
 * PERCENT_OF_CAPITAL: 자본의 N% (equity * positionSizeValue/100 / fillPrice, 정수)
 * FIXED_SHARES: 고정 수량 (positionSizeValue 주)
 */
public record ConfigDrivenSizing(String mode, double positionSizeValue) implements PositionSizingStrategy {

    public static final String FULL_CAPITAL = "FULL_CAPITAL";
    public static final String FIXED_CASH = "FIXED_CASH";
    public static final String PERCENT_OF_CAPITAL = "PERCENT_OF_CAPITAL";
    public static final String FIXED_SHARES = "FIXED_SHARES";

    @Override
    public double calculateQuantity(PositionSizingContext ctx) {
        if (ctx.fillPrice() <= 0) return 0;
        if (ctx.cash() <= 0 && !ctx.isShort()) return 0;
        String m = mode != null && !mode.isBlank() ? mode : FULL_CAPITAL;
        double qty = 0;
        switch (m.toUpperCase()) {
            case FIXED_SHARES:
                qty = positionSizeValue > 0 ? positionSizeValue : 0;
                break;
            case FIXED_CASH:
                if (positionSizeValue > 0 && ctx.cash() >= 0)
                    qty = Math.floor(positionSizeValue / ctx.fillPrice());
                break;
            case PERCENT_OF_CAPITAL:
                if (positionSizeValue > 0 && positionSizeValue <= 100 && ctx.equity() > 0)
                    qty = Math.floor((ctx.equity() * (positionSizeValue / 100.0)) / ctx.fillPrice());
                break;
            case FULL_CAPITAL:
            default:
                if (ctx.cash() > 0)
                    qty = Math.floor(ctx.cash() / ctx.fillPrice());
                break;
        }
        if (qty <= 0 && ctx.cash() > 0 && ctx.fillPrice() > 0)
            qty = Math.floor(ctx.cash() / ctx.fillPrice());
        return Math.max(0, qty);
    }
}
