package backtest.strategy;

import backtest.engine.*;

import java.util.List;

/**
 * Breakout (돌파) 전략.
 *
 * 매수 조건: 가격이 N기간 최고가를 상향 돌파
 * 매도 조건: 가격이 N기간 최저가를 하향 돌파 또는 익절/손절
 * 손절/익절: 진입가 대비 고정 % (설정 가능)
 * 포지션 관리: 신호 발생 시 설정 비율만큼 전량 매수/매도
 */
public class BreakoutStrategy extends AbstractStrategy {

    private final int lookbackPeriod;
    private final double breakoutConfirmPct;  // 돌파 확인을 위한 최소 상승폭 (예: 0.001 = 0.1%)
    private final boolean useCloseOnly;       // true = 종가 기준만, false = 고가/저가로 돌파 체크

    public BreakoutStrategy(int lookbackPeriod, double stopLossPct, double takeProfitPct) {
        this(lookbackPeriod, stopLossPct, takeProfitPct, 0, true);
    }

    public BreakoutStrategy(int lookbackPeriod, double stopLossPct, double takeProfitPct,
                            double breakoutConfirmPct, boolean useCloseOnly) {
        super(stopLossPct, takeProfitPct);
        if (lookbackPeriod < 2) {
            throw new IllegalArgumentException("lookbackPeriod는 2 이상이어야 합니다.");
        }
        this.lookbackPeriod = lookbackPeriod;
        this.breakoutConfirmPct = Math.max(0, breakoutConfirmPct);
        this.useCloseOnly = useCloseOnly;
    }

    @Override
    protected StrategySignal evaluateEntry(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        int minBars = useCloseOnly ? lookbackPeriod + 2 : lookbackPeriod + 1;
        if (i < minBars) return hold();

        double resistance = Indicators.highest(bars, Math.max(0, i - lookbackPeriod), i);
        double currentPrice = price(ctx);

        boolean breakout;
        if (useCloseOnly) {
            double prevResistance = Indicators.highest(bars, Math.max(0, i - lookbackPeriod - 1), i - 1);
            breakout = currentPrice > resistance && resistance >= prevResistance
                    && (breakoutConfirmPct <= 0 || currentPrice >= resistance * (1 + breakoutConfirmPct));
        } else {
            breakout = bars.get(i).high() > resistance
                    && (breakoutConfirmPct <= 0 || currentPrice >= resistance * (1 + breakoutConfirmPct));
        }

        if (breakout) return buy();
        return hold();
    }

    @Override
    protected StrategySignal evaluateExit(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        if (i < lookbackPeriod + 1) return hold();

        double support = Indicators.lowest(bars, i - lookbackPeriod, i);
        double currentPrice = price(ctx);

        boolean breakdown = useCloseOnly
                ? currentPrice < support
                : bars.get(i).low() < support;

        if (breakdown) return sell();
        return hold();
    }
}
