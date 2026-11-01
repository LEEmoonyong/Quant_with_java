package backtest.rule;

import backtest.engine.Position;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

/**
 * 최고가(롱) 또는 최저가(숏) 대비 N% 하락/상승 시 트레일링 스탑 청산.
 * Note: 전략 컨텍스트에서 고점 추적이 필요하면 별도 상태 유지. 여기서는 각 바마다 visible bars 기간 내 고/저점 사용.
 */
public class TrailingStopExitRule implements ExitRule {

    private final double pct;
    private final int lookbackPeriod;

    public TrailingStopExitRule(double pct) {
        this(pct, 100);
    }

    public TrailingStopExitRule(double pct, int lookbackPeriod) {
        if (pct <= 0 || pct > 100) throw new IllegalArgumentException("pct는 0~100 사이여야 합니다.");
        this.pct = pct / 100.0;
        this.lookbackPeriod = Math.max(1, lookbackPeriod);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;
        Position pos = ctx.position();
        var bars = ctx.bars();
        int i = ctx.currentIndex();
        int from = Math.max(0, i - lookbackPeriod);
        double current = ctx.currentPrice();

        if (pos.isLong()) {
            double high = bars.subList(from, i + 1).stream()
                    .mapToDouble(b -> b.high())
                    .max().orElse(current);
            if (current <= high * (1 - pct)) return Signal.SELL;
        } else {
            double low = bars.subList(from, i + 1).stream()
                    .mapToDouble(b -> b.low())
                    .min().orElse(current);
            if (current >= low * (1 + pct)) return Signal.COVER;
        }
        return Signal.HOLD;
    }
}
