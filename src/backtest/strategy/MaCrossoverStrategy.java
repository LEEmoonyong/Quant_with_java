package backtest.strategy;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;

import java.util.List;

/**
 * Moving Average Crossover 전략.
 *
 * 매수 조건: 단기 이동평균이 장기 이동평균을 상향 돌파 (골든크로스)
 * 매도 조건: 단기 이동평균이 장기 이동평균을 하향 돌파 (데드크로스)
 * 손절/익절: 진입가 대비 고정 % (설정 가능)
 * 포지션 관리: 신호 발생 시 설정 비율만큼 전량 매수/매도
 */
public class MaCrossoverStrategy extends AbstractStrategy {

    private final int shortPeriod;
    private final int longPeriod;
    private final MaType maType;

    public enum MaType {
        SMA, EMA
    }

    public MaCrossoverStrategy(int shortPeriod, int longPeriod, double stopLossPct, double takeProfitPct) {
        super(stopLossPct, takeProfitPct);
        if (shortPeriod >= longPeriod) {
            throw new IllegalArgumentException("단기 기간은 장기 기간보다 작아야 합니다.");
        }
        this.shortPeriod = shortPeriod;
        this.longPeriod = longPeriod;
        this.maType = MaType.SMA;
    }

    public MaCrossoverStrategy(int shortPeriod, int longPeriod, double stopLossPct, double takeProfitPct, MaType maType) {
        super(stopLossPct, takeProfitPct);
        if (shortPeriod >= longPeriod) {
            throw new IllegalArgumentException("단기 기간은 장기 기간보다 작아야 합니다.");
        }
        this.shortPeriod = shortPeriod;
        this.longPeriod = longPeriod;
        this.maType = maType != null ? maType : MaType.SMA;
    }

    @Override
    protected StrategySignal evaluateEntry(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        if (i < longPeriod + 1) return hold();

        double shortMa = ma(ctx, bars, i - shortPeriod, i, shortPeriod);
        double longMa = ma(ctx, bars, i - longPeriod, i, longPeriod);
        double prevShortMa = ma(ctx, bars, i - shortPeriod - 1, i - 1, shortPeriod);
        double prevLongMa = ma(ctx, bars, i - longPeriod - 1, i - 1, longPeriod);

        boolean goldenCross = prevShortMa <= prevLongMa && shortMa > longMa;
        if (goldenCross) return buy();
        return hold();
    }

    @Override
    protected StrategySignal evaluateExit(StrategyContext ctx) {
        List<Bar> bars = bars(ctx);
        int i = index(ctx);
        if (i < longPeriod + 1) return hold();

        double shortMa = ma(ctx, bars, i - shortPeriod, i, shortPeriod);
        double longMa = ma(ctx, bars, i - longPeriod, i, longPeriod);
        double prevShortMa = ma(ctx, bars, i - shortPeriod - 1, i - 1, shortPeriod);
        double prevLongMa = ma(ctx, bars, i - longPeriod - 1, i - 1, longPeriod);

        boolean deadCross = prevShortMa >= prevLongMa && shortMa < longMa;
        return deadCross ? sell() : hold();
    }

    private double ma(StrategyContext ctx, List<Bar> bars, int from, int to, int period) {
        IndicatorService svc = ctx.indicatorService();
        if (maType == MaType.SMA && svc != null && to > 0 && to <= bars.size()) {
            return svc.smaAt(bars, period, to);
        }
        if (maType == MaType.EMA && svc != null && to > 0 && to <= bars.size()) {
            return svc.emaAt(bars, period, to - 1);
        }
        return maType == MaType.EMA
                ? Indicators.ema(bars, from, to, period)
                : Indicators.sma(bars, from, to);
    }
}
