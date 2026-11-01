package backtest.engine;

import backtest.TestFixtures;
import backtest.engine.event.EventBus;
import backtest.engine.event.OnOrderFilledEvent;
import backtest.engine.event.OnOrderRejectedEvent;
import backtest.engine.event.OnOrderSubmittedEvent;
import backtest.engine.execution.ExecutionConfig;
import backtest.engine.execution.FixedRateSlippage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class OrderExecutorTest {

    @Test
    void 슬리피지_적용시_매수가격이_올라야한다() {
        // given
        EventBus bus = new EventBus();
        OrderExecutor ex = new OrderExecutor(0.0, 0.0, bus,
                ExecutionConfig.builder().slippageModel(new FixedRateSlippage(0.002)).build(0.0));
        Bar bar = new Bar(TestFixtures.baseTime(), 100, 105, 99, 102, 1_000_000);
        // posSizePct를 1.0으로 두면 qty를 fillPrice로 잡은 뒤 슬리피지로 cost>cash가 될 수 있어 0.99로 둔다
        StrategySignal sig = new StrategySignal(Signal.BUY, null, null, 0.99, false);

        // when
        Order order = ex.executeEntry(sig, bar, 102.0, 1_000_000, 1.0);

        // then
        assertThat(order).isNotNull();
        assertThat(order.executedPrice()).isCloseTo(102.0 * 1.002, within(1e-9));
    }

    @Test
    void 진입주문시_수량과_수수료가_정확히_계산되어야한다() {
        // given
        List<OnOrderSubmittedEvent> submitted = new ArrayList<>();
        List<OnOrderFilledEvent> filled = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(OnOrderSubmittedEvent.class, submitted::add);
        bus.subscribe(OnOrderFilledEvent.class, filled::add);

        double feeRate = 0.001;
        OrderExecutor ex = new OrderExecutor(feeRate, 0.0, bus,
                ExecutionConfig.builder().slippageModel(new FixedRateSlippage(0.0)).build(0.0));
        ex.setBarIndexForLog(5);

        Bar bar = new Bar(TestFixtures.baseTime(), 10, 10, 10, 10, 1_000_000);
        StrategySignal sig = new StrategySignal(Signal.BUY, null, null, 0.99, false);

        // when
        Order order = ex.executeEntry(sig, bar, 10.0, 1000.0, 1.0);

        // then
        assertThat(order).isNotNull();
        assertThat(order.type()).isEqualTo(Order.OrderType.BUY);
        assertThat(order.quantity()).isEqualTo(99);            // floor((1000*0.99)/10)
        assertThat(order.executedPrice()).isEqualTo(10.0);
        assertThat(order.fee()).isCloseTo(99 * 10.0 * feeRate, within(1e-9));
        assertThat(submitted).hasSize(1);
        assertThat(filled).hasSize(1);
        assertThat(submitted.get(0).isEntry()).isTrue();
        assertThat(filled.get(0).isEntry()).isTrue();
        assertThat(filled.get(0).signal()).isEqualTo(sig);
    }

    @Test
    void 거래량_한도_때문에_수량이_0이면_주문이_거절되어야한다() {
        // given
        List<OnOrderRejectedEvent> rejected = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(OnOrderRejectedEvent.class, rejected::add);

        OrderExecutor ex = new OrderExecutor(0.0, 0.0, bus);
        Bar bar = new Bar(TestFixtures.baseTime(), 10, 10, 10, 10, 1_000_000);
        // positionSizePct=0이면 maxQty=0 => ZERO_QUANTITY 거절
        StrategySignal sig = new StrategySignal(Signal.BUY, null, null, null, 0.0, false);

        // when
        Order order = ex.executeEntry(sig, bar, 10.0, 1000.0, 0.1);

        // then
        assertThat(order).isNull();
        assertThat(rejected).hasSize(1);
        assertThat(rejected.get(0).rejection().reason().name()).isEqualTo("ZERO_QUANTITY");
    }

    @Test
    void 슬리피지와_수수료로_총비용이_현금을_초과하면_주문이_거절되어야한다() {
        // given
        List<OnOrderRejectedEvent> rejected = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(OnOrderRejectedEvent.class, rejected::add);

        // fillPrice로 수량을 잡고(execPrice+fee까지 포함한) cost는 availableCash를 넘게 만들기
        double feeRate = 0.01;
        double slipRate = 0.05;
        OrderExecutor ex = new OrderExecutor(feeRate, slipRate, bus,
                ExecutionConfig.builder().slippageModel(new FixedRateSlippage(slipRate)).build(slipRate));

        Bar bar = new Bar(TestFixtures.baseTime(), 100, 100, 100, 100, 1_000_000);
        StrategySignal sig = new StrategySignal(Signal.BUY, null, null, 1.0, false);

        // when
        Order order = ex.executeEntry(sig, bar, 100.0, 1000.0, 1.0); // maxQtyByCash=10, cost는 슬리피지/수수료로 초과

        // then
        assertThat(order).isNull();
        assertThat(rejected).hasSize(1);
        assertThat(rejected.get(0).rejection().reason().name()).isEqualTo("INSUFFICIENT_CASH");
    }

    @Test
    void 청산주문은_포지션방향에_따라_매도_또는_매수로_생성되어야한다() {
        // given
        List<OnOrderSubmittedEvent> submitted = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(OnOrderSubmittedEvent.class, submitted::add);

        OrderExecutor ex = new OrderExecutor(0.0, 0.0, bus,
                ExecutionConfig.builder().slippageModel(new FixedRateSlippage(0.0)).build(0.0));
        Bar bar = new Bar(TestFixtures.baseTime(), 10, 10, 10, 10, 1_000_000);

        Position longPos = TestFixtures.longPosition(5, 10);
        Position shortPos = TestFixtures.shortPosition(5, 10);

        // when
        Order longExit = ex.executeExit(longPos, 12.0, bar);
        Order shortExit = ex.executeExit(shortPos, 12.0, bar);

        // then
        assertThat(longExit.type()).isEqualTo(Order.OrderType.SELL);
        assertThat(shortExit.type()).isEqualTo(Order.OrderType.BUY);
        assertThat(submitted).hasSize(2);
        assertThat(submitted.get(0).isEntry()).isFalse();
        assertThat(submitted.get(1).isEntry()).isFalse();
    }
}

