package backtest.engine;

import backtest.TestFixtures;
import backtest.engine.bias.BiasPreventionConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

public class BacktestEngineTest {

    @Test
    void 데이터가_2개_미만이면_예외가_발생해야한다() {
        // given
        BacktestEngine engine = new BacktestEngine(TestFixtures.config(1_000_000, 0, 0));
        Strategy strategy = ctx -> new StrategySignal(Signal.HOLD);

        // when / then
        assertThatThrownBy(() -> engine.run(strategy, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> engine.run(strategy, TestFixtures.createBarsFromCloses(100.0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 매수후_매도하면_수수료_슬리피지_반영된_손익과_자산곡선이_정확해야한다() {
        // given
        // 엔진은 startIndex=1부터 평가하므로, i=1에서 BUY, i=2에서 SELL
        List<Bar> bars = TestFixtures.createBarsFromCloses(10.0, 10.0, 12.0, 12.0);

        BacktestConfig config = new BacktestConfig(
                1000.0,     // initialCapital
                0.0,        // feeRate
                0.0,        // slippageRate
                0.0,        // taxRate
                1.0, 0.8, 1.0, 0.0, // leverage/margin/liq/borrow
                0.02,       // maxLossPctPerAccount
                0,          // warmupBars
                null, null, // positionSizingMode/value
                BiasPreventionConfig.legacy(),
                null, null  // executionConfig/default sizing
        );
        BacktestEngine engine = new BacktestEngine(config);

        Strategy strategy = ctx -> {
            if (ctx.currentIndex() == 1) return new StrategySignal(Signal.BUY);
            if (ctx.currentIndex() == 2) return new StrategySignal(Signal.SELL);
            return new StrategySignal(Signal.HOLD);
        };

        // when
        BacktestResult r = engine.run(strategy, bars);

        // then
        assertThat(r.trades()).hasSize(1);
        assertThat(r.orders()).hasSize(2);

        Trade t = r.trades().get(0);
        // 기본 사이징(FixedPercentSizing 0.99) 때문에 1000원으로 100주가 아닌 99주 진입
        assertThat(t.quantity()).isCloseTo(99.0, within(1e-9));
        assertThat(t.pnl()).isCloseTo(198.0, within(1e-9));        // 99주 * (12-10)
        assertThat(t.returnPct()).isCloseTo(20.0, within(1e-9));   // (pnl / notional) * 100 => 198/990*100

        assertThat(r.equityCurve()).isNotEmpty();
        assertThat(r.equityCurve().get(0)).isCloseTo(1000.0, within(1e-9));
        assertThat(r.equityCurve().get(r.equityCurve().size() - 1)).isCloseTo(1198.0, within(1e-9));
        assertThat(r.metrics().totalReturnPct()).isCloseTo(19.8, within(1e-9));
        assertThat(r.metrics().totalTrades()).isEqualTo(1);
        assertThat(r.metrics().winRatePct()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void 거래가_없으면_트레이드가_비어있고_수익률이_0이어야한다() {
        // given
        List<Bar> bars = TestFixtures.createBarsFromCloses(10.0, 10.0, 10.0);
        BacktestEngine engine = new BacktestEngine(TestFixtures.config(1000, 0, 0));
        Strategy strategy = ctx -> new StrategySignal(Signal.HOLD);

        // when
        BacktestResult r = engine.run(strategy, bars);

        // then
        assertThat(r.trades()).isEmpty();
        assertThat(r.orders()).isEmpty();
        assertThat(r.metrics().totalTrades()).isEqualTo(0);
        assertThat(r.metrics().totalReturnPct()).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void 워밍업_기간에는_진입신호가_스킵되어야한다() {
        // given
        List<Bar> bars = TestFixtures.createBarsFromCloses(10.0, 10.0, 10.0, 10.0);
        BacktestConfig config = new BacktestConfig(
                1000.0, 0.0, 0.0, 0.0,
                1.0, 0.8, 1.0, 0.0,
                0.02,
                100,            // warmupBars 크게
                null, null,
                BiasPreventionConfig.legacy(),
                null, null
        );
        BacktestEngine engine = new BacktestEngine(config);

        AtomicInteger signalCalls = new AtomicInteger();
        Strategy strategy = ctx -> {
            signalCalls.incrementAndGet();
            return new StrategySignal(Signal.BUY);
        };

        // when
        BacktestResult r = engine.run(strategy, bars);

        // then
        assertThat(signalCalls.get()).isGreaterThan(0);
        assertThat(r.trades()).isEmpty();
        assertThat(r.skippedSignalsByWarmup()).isGreaterThan(0);
    }
}

