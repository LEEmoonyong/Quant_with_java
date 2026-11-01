package backtest.strategy;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;

import java.util.List;

/**
 * RSI Oversold Rebound 전략.
 *
 * 매수 조건: RSI가 과매도 구간(oversold) 이하로 떨어진 후 반등 시
 * 매도 조건: RSI가 과매수 구간(overbought) 이상이거나 목표 수익률 도달
 * 손절/익절: 진입가 대비 고정 % (설정 가능)
 * 포지션 관리: 신호 발생 시 설정 비율만큼 전량 매수/매도
 */
public class RsiOversoldStrategy extends AbstractStrategy {

    private final int rsiPeriod;
    private final double oversoldThreshold;  // 예: 30
    private final double overboughtThreshold; // 예: 70
    private final boolean requireRebound;    // true = RSI가 oversold 아래 갔다가 위로 올라올 때만 매수

    public RsiOversoldStrategy(double stopLossPct, double takeProfitPct) {
        this(30, 70, stopLossPct, takeProfitPct, true);
    }

    public RsiOversoldStrategy(double oversold, double overbought, double stopLossPct, double takeProfitPct) {
        this(14, oversold, overbought, stopLossPct, takeProfitPct, true);
    }

    public RsiOversoldStrategy(double oversold, double overbought, double stopLossPct, double takeProfitPct,
                               boolean requireRebound) {
        this(14, oversold, overbought, stopLossPct, takeProfitPct, requireRebound);
    }

    public RsiOversoldStrategy(int rsiPeriod, double oversold, double overbought,
                               double stopLossPct, double takeProfitPct, boolean requireRebound) {
        super(stopLossPct, takeProfitPct);
        this.rsiPeriod = rsiPeriod;
        this.oversoldThreshold = oversold;
        this.overboughtThreshold = overbought;
        this.requireRebound = requireRebound;
    }

    @Override
    protected StrategySignal evaluateEntry(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        if (i < rsiPeriod + 2) return hold();

        double rsi = rsiAt(ctx, bars, i);
        double prevRsi = rsiAt(ctx, bars, i - 1);

        boolean inOversold = rsi <= oversoldThreshold;
        boolean wasInOversold = prevRsi <= oversoldThreshold;

        boolean buyCondition = requireRebound
                ? (wasInOversold && rsi > oversoldThreshold && rsi < overboughtThreshold)
                : inOversold;

        if (buyCondition) return buy();
        return hold();
    }

    @Override
    protected StrategySignal evaluateExit(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        if (i < rsiPeriod + 2) return hold();

        double rsi = rsiAt(ctx, bars, i);

        if (rsi >= overboughtThreshold) return sell();
        return hold();
    }

    private double rsiAt(StrategyContext ctx, List<Bar> bars, int index) {
        var svc = ctx.indicatorService();
        if (svc != null && index >= 0 && index < bars.size()) {
            return svc.rsiAt(bars, rsiPeriod, index);
        }
        return Indicators.rsi(bars, 0, index + 1, rsiPeriod);
    }
}
