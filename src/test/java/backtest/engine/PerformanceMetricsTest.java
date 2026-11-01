package backtest.engine;

import backtest.TestFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class PerformanceMetricsTest {

    @Test
    void 자산곡선이_비어있으면_예외가_발생해야한다() {
        // given
        List<Double> equity = List.of();

        // when / then
        assertThatThrownBy(() -> PerformanceMetrics.from(List.of(), equity, 1000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자산 곡선");
    }

    @Test
    void MDD가_정확히_계산되어야한다() {
        // given
        // peak 120 -> trough 90 => (120-90)/120*100 = 25%
        List<Double> equity = List.of(100.0, 120.0, 90.0, 130.0);

        // when
        PerformanceMetrics m = PerformanceMetrics.from(List.of(), equity, 100.0);

        // then
        assertThat(m.maxDrawdownPct()).isCloseTo(25.0, within(1e-9));
    }

    @Test
    void 거래가_없으면_거래관련_지표가_0이어야한다() {
        // given
        List<Double> equity = List.of(100.0, 100.0, 100.0);

        // when
        PerformanceMetrics m = PerformanceMetrics.from(List.of(), equity, 100.0);

        // then
        assertThat(m.totalTrades()).isEqualTo(0);
        assertThat(m.winRatePct()).isEqualTo(0.0);
        assertThat(m.profitFactor()).isEqualTo(0.0);
        assertThat(m.totalFees()).isEqualTo(0.0);
        assertThat(m.sharpeRatio()).isEqualTo(0.0);
        assertThat(m.sortinoRatio()).isEqualTo(0.0);
    }

    @Test
    void 승률_프로핏팩터_평균손익이_정확해야한다() {
        // given
        var t0 = TestFixtures.baseTime();
        Order e1 = new Order(Order.OrderType.BUY, 1, 100, 100, 1, t0, false);
        Order x1 = new Order(Order.OrderType.SELL, 1, 110, 110, 1, t0.plusDays(1), false);
        Trade win = new Trade(e1, x1, PositionSide.LONG, 1, 10, 10.0, 0, t0, t0.plusDays(1), false);

        Order e2 = new Order(Order.OrderType.BUY, 1, 100, 100, 1, t0.plusDays(2), false);
        Order x2 = new Order(Order.OrderType.SELL, 1, 95, 95, 1, t0.plusDays(3), false);
        Trade loss = new Trade(e2, x2, PositionSide.LONG, 1, -5, -5.0, 0, t0.plusDays(2), t0.plusDays(3), false);

        List<Trade> trades = List.of(win, loss);
        List<Double> equity = List.of(100.0, 110.0, 105.0);

        // when
        PerformanceMetrics m = PerformanceMetrics.from(trades, equity, 100.0);

        // then
        assertThat(m.totalTrades()).isEqualTo(2);
        assertThat(m.winningTrades()).isEqualTo(1);
        assertThat(m.losingTrades()).isEqualTo(1);
        assertThat(m.winRatePct()).isCloseTo(50.0, within(1e-9));
        assertThat(m.totalFees()).isCloseTo((1 + 1) + (1 + 1), within(1e-9));
        assertThat(m.profitFactor()).isCloseTo(10.0 / 5.0, within(1e-9));
        assertThat(m.averageWin()).isCloseTo(10.0, within(1e-9));
        assertThat(m.averageLoss()).isCloseTo(5.0, within(1e-9)); // 양수로 반환
        assertThat(m.payoffRatio()).isCloseTo(10.0 / 5.0, within(1e-9));
    }

    @Test
    void 손실이_없고_이익이_있으면_프로핏팩터가_무한대여야한다() {
        // given
        var t0 = TestFixtures.baseTime();
        Order e1 = new Order(Order.OrderType.BUY, 1, 100, 100, 0, t0, false);
        Order x1 = new Order(Order.OrderType.SELL, 1, 110, 110, 0, t0.plusDays(1), false);
        Trade win = new Trade(e1, x1, PositionSide.LONG, 1, 10, 10.0, 0, t0, t0.plusDays(1), false);

        // when
        PerformanceMetrics m = PerformanceMetrics.from(List.of(win), List.of(100.0, 110.0), 100.0);

        // then
        assertThat(m.profitFactor()).isEqualTo(Double.POSITIVE_INFINITY);
    }
}

