package backtest.engine.sizing;

/**
 * 손절 거리(stop distance) 기반 risk-per-trade 사이징.
 * quantity = riskAmount / stopDistance, riskAmount = min(equity * riskPct, equity * maxLossPct)
 */
public record RiskBasedSizing(double riskPctPerTrade) implements PositionSizingStrategy {

    /** 기본 1% per trade */
    public static final double DEFAULT_RISK_PCT = 0.01;

    public RiskBasedSizing {
        if (riskPctPerTrade <= 0 || riskPctPerTrade > 1) {
            throw new IllegalArgumentException("riskPctPerTrade는 0 초과 1 이하여야 합니다. 입력값: " + riskPctPerTrade);
        }
    }

    public static RiskBasedSizing of(double riskPctPerTrade) {
        return new RiskBasedSizing(riskPctPerTrade);
    }

    public static RiskBasedSizing defaultSizing() {
        return new RiskBasedSizing(DEFAULT_RISK_PCT);
    }

    @Override
    public double calculateQuantity(PositionSizingContext ctx) {
        if (ctx.fillPrice() <= 0 || ctx.equity() <= 0) return 0;
        if (ctx.stopLossPct() == null || ctx.stopLossPct() <= 0) return 0;

        double riskAmount = ctx.equity() * riskPctPerTrade;
        double maxRisk = ctx.equity() * Math.max(0.001, Math.min(0.5, ctx.maxLossPctPerAccount()));
        riskAmount = Math.min(riskAmount, maxRisk);

        double stopDistance = ctx.fillPrice() * ctx.stopLossPct();
        if (stopDistance <= 0) return 0;

        double qty = riskAmount / stopDistance;
        double maxByCapital = ctx.isShort()
                ? (ctx.equity() > 0 ? Math.floor(ctx.equity() / ctx.fillPrice()) : 0)
                : (ctx.cash() > 0 ? Math.floor(ctx.cash() / ctx.fillPrice()) : 0);
        return Math.floor(Math.min(qty, maxByCapital));
    }
}
