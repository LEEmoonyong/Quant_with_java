package backtest.engine;

import backtest.engine.sizing.FixedPercentSizing;
import backtest.engine.sizing.PositionSizingStrategy;

import java.util.List;

/**
 * 전략의 공통 로직을 제공하는 추상 기본 클래스.
 * 지표 계산, 손절/익절 기본값 등 재사용 가능한 기능을 포함한다.
 */
public abstract class AbstractStrategy implements Strategy {

    protected final double stopLossPct;
    protected final double takeProfitPct;
    protected final double positionSizePct;

    protected AbstractStrategy(double stopLossPct, double takeProfitPct, double positionSizePct) {
        this.stopLossPct = stopLossPct;
        this.takeProfitPct = takeProfitPct;
        this.positionSizePct = Math.min(1, Math.max(0, positionSizePct));
    }

    protected AbstractStrategy(double stopLossPct, double takeProfitPct) {
        this(stopLossPct, takeProfitPct, 0.99);
    }

    @Override
    public StrategySignal getSignal(StrategyContext ctx) {
        if (ctx.hasPosition()) {
            return evaluateExit(ctx);
        } else {
            return evaluateEntry(ctx);
        }
    }

    /**
     * 진입 신호 평가 (매수 조건).
     */
    protected abstract StrategySignal evaluateEntry(StrategyContext ctx);

    /**
     * 청산 신호 평가 (매도 조건 + 손절/익절은 엔진에서 처리).
     */
    protected abstract StrategySignal evaluateExit(StrategyContext ctx);

    /**
     * 손절/익절이 포함된 매수 신호 생성.
     */
    protected StrategySignal buy(double slPct, double tpPct) {
        return new StrategySignal(Signal.BUY, slPct, tpPct, positionSizePct);
    }

    protected StrategySignal buy() {
        return buy(stopLossPct, takeProfitPct);
    }

    protected StrategySignal sell() {
        return new StrategySignal(Signal.SELL);
    }

    protected StrategySignal hold() {
        return new StrategySignal(Signal.HOLD);
    }

    protected List<Bar> bars(StrategyContext ctx) {
        return ctx.bars();
    }

    protected int index(StrategyContext ctx) {
        return ctx.currentIndex();
    }

    protected double price(StrategyContext ctx) {
        return ctx.currentPrice();
    }

    protected Position position(StrategyContext ctx) {
        return ctx.position();
    }

    @Override
    public PositionSizingStrategy positionSizingStrategy() {
        return FixedPercentSizing.of(positionSizePct);
    }
}
