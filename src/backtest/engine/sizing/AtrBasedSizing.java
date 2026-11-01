package backtest.engine.sizing;

import backtest.engine.Bar;
import backtest.engine.Indicators;

import java.util.List;

/**
 * ATR 기반 포지션 사이징. 변동성에 비례해 포지션 크기 조절.
 * quantity = riskAmount / (ATR * multiplier)
 */
public record AtrBasedSizing(double riskPctPerTrade, double atrMultiplier, int atrPeriod) implements PositionSizingStrategy {

    public static final double DEFAULT_RISK_PCT = 0.01;
    public static final double DEFAULT_ATR_MULTIPLIER = 2.0;
    public static final int DEFAULT_ATR_PERIOD = 14;

    public AtrBasedSizing {
        if (riskPctPerTrade <= 0 || riskPctPerTrade > 1) {
            throw new IllegalArgumentException("riskPctPerTrade는 0 초과 1 이하여야 합니다. 입력값: " + riskPctPerTrade);
        }
        if (atrMultiplier <= 0) {
            throw new IllegalArgumentException("atrMultiplier는 0보다 커야 합니다. 입력값: " + atrMultiplier);
        }
        if (atrPeriod < 2) {
            throw new IllegalArgumentException("atrPeriod는 2 이상이어야 합니다. 입력값: " + atrPeriod);
        }
    }

    public AtrBasedSizing(double riskPctPerTrade) {
        this(riskPctPerTrade, DEFAULT_ATR_MULTIPLIER, DEFAULT_ATR_PERIOD);
    }

    public AtrBasedSizing(double riskPctPerTrade, double atrMultiplier) {
        this(riskPctPerTrade, atrMultiplier, DEFAULT_ATR_PERIOD);
    }

    public static AtrBasedSizing of(double riskPctPerTrade) {
        return new AtrBasedSizing(riskPctPerTrade);
    }

    public static AtrBasedSizing of(double riskPctPerTrade, double atrMultiplier, int atrPeriod) {
        return new AtrBasedSizing(riskPctPerTrade, atrMultiplier, atrPeriod);
    }

    @Override
    public double calculateQuantity(PositionSizingContext ctx) {
        if (ctx.fillPrice() <= 0 || ctx.equity() <= 0) return 0;
        List<Bar> bars = ctx.bars();
        if (bars == null || bars.size() < atrPeriod + 1) return 0;

        int from = Math.max(0, ctx.barIndex() - atrPeriod);
        int to = Math.min(bars.size(), ctx.barIndex() + 1);
        double atr = Indicators.atr(bars, from, to, atrPeriod);
        if (atr <= 0) return 0;

        double riskAmount = ctx.equity() * riskPctPerTrade;
        double maxRisk = ctx.equity() * Math.max(0.001, Math.min(0.5, ctx.maxLossPctPerAccount()));
        riskAmount = Math.min(riskAmount, maxRisk);

        double riskPerShare = atr * atrMultiplier;
        if (riskPerShare <= 0) return 0;

        double qty = riskAmount / riskPerShare;
        double maxByCapital = ctx.isShort()
                ? (ctx.equity() > 0 ? Math.floor(ctx.equity() / ctx.fillPrice()) : 0)
                : (ctx.cash() > 0 ? Math.floor(ctx.cash() / ctx.fillPrice()) : 0);
        return Math.floor(Math.min(qty, maxByCapital));
    }
}
