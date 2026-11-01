package backtest.engine.risk;

import backtest.TestFixtures;
import backtest.engine.Trade;
import backtest.engine.Order;
import backtest.engine.PositionSide;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class CircuitBreakerRuleTest {

    @Test
    void 일일손실이_트리거를_초과하면_CIRCUIT_BREAKER여야한다() {
        // given
        // initial 1000, dailyPnL=-60 => -6%
        CircuitBreakerRule rule = new CircuitBreakerRule(5.0, 50.0);

        var t0 = TestFixtures.baseTime();
        Trade lossTrade = new Trade(
                new Order(Order.OrderType.BUY, 1, 100, 100, 0, t0, false),
                new Order(Order.OrderType.SELL, 1, 90, 90, 0, t0, false),
                PositionSide.LONG, 1, -60, -6.0, 0, t0, t0, false
        );
        RiskContext ctx = RiskContext.builder()
                // builder는 currentBar 날짜와 trade exit 날짜를 맞춰 dailyPnL을 계산한다
                .bars(TestFixtures.createBarsFromCloses(100, 100))
                .barIndex(0)
                .initialCapital(1000)
                .trades(List.of(lossTrade))
                .equityCurve(List.of(1000.0, 940.0))
                .build();

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.CIRCUIT_BREAKER);
    }

    @Test
    void MDD가_트리거를_초과하면_CIRCUIT_BREAKER여야한다() {
        // given
        // peak 1200, current 900 => dd = 25%
        CircuitBreakerRule rule = new CircuitBreakerRule(50.0, 20.0);

        RiskContext ctx = RiskContext.builder()
                .initialCapital(1000)
                .equityCurve(List.of(1000.0, 1200.0, 900.0))
                .build();

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.CIRCUIT_BREAKER);
        assertThat(ctx.currentDrawdownPct()).isCloseTo(25.0, within(1e-9));
    }

    @Test
    void 조건을_만족하지_않으면_ALLOW여야한다() {
        // given
        CircuitBreakerRule rule = new CircuitBreakerRule(5.0, 20.0);
        RiskContext ctx = RiskContext.builder()
                .initialCapital(1000)
                .equityCurve(List.of(1000.0, 990.0))
                .build();

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.ALLOW);
    }
}

