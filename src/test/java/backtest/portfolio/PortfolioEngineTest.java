package backtest.portfolio;

import backtest.TestFixtures;
import backtest.engine.Bar;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

public class PortfolioEngineTest {

    @Test
    void 다중자산_매수후_매도하면_트레이드와_자산곡선이_생성되어야한다() {
        // given
        LocalDateTime t0 = TestFixtures.baseTime();
        LocalDateTime t1 = t0.plusDays(1);

        List<Bar> aBars = List.of(
                new Bar(t0, 10, 10, 10, 10, 1_000_000),
                new Bar(t1, 12, 12, 12, 12, 1_000_000)
        );
        List<Bar> bBars = List.of(
                new Bar(t0, 20, 20, 20, 20, 1_000_000),
                new Bar(t1, 18, 18, 18, 18, 1_000_000)
        );
        MultiAssetTimeSeries ts = new MultiAssetTimeSeries(
                Map.of("AAA", aBars, "BBB", bBars),
                Map.of("AAA", "TECH", "BBB", "FIN")
        );

        PortfolioConfig config = new PortfolioConfig(
                1000.0,
                List.of("AAA", "BBB"),
                10,
                100.0,
                Map.of(),
                RebalanceSchedule.DAILY,
                PortfolioConfig.AllocationType.FIXED_RATIO,
                1.0,
                null,
                0.0,
                0.0
        );

        PortfolioStrategy strategy = new PortfolioStrategy() {
            @Override
            public List<PortfolioOrder> generateRebalanceOrders(Portfolio portfolio, Map<String, Double> prices,
                                                               LocalDate date, PortfolioConfig config,
                                                               MultiAssetTimeSeries data) {
                LocalDate d0 = t0.toLocalDate();
                LocalDateTime ts = date.atTime(9, 0);
                if (date.equals(d0)) {
                    return List.of(
                            PortfolioOrder.buy("AAA", 10, prices.get("AAA"), 0.0, ts),
                            PortfolioOrder.buy("BBB", 5, prices.get("BBB"), 0.0, ts)
                    );
                }
                // 다음 날: 전량 매도
                PortfolioPosition a = portfolio.getPosition("AAA");
                PortfolioPosition b = portfolio.getPosition("BBB");
                return List.of(
                        PortfolioOrder.sell("AAA", a != null ? a.getQuantity() : 0, prices.get("AAA"), 0.0, ts),
                        PortfolioOrder.sell("BBB", b != null ? b.getQuantity() : 0, prices.get("BBB"), 0.0, ts)
                ).stream().filter(o -> o.quantity() > 0).toList();
            }
        };

        PortfolioEngine engine = new PortfolioEngine(config, ts);

        // when
        PortfolioResult r = engine.run(strategy);

        // then
        assertThat(r.equityCurve()).hasSize(2);
        assertThat(r.trades()).hasSize(2);
        assertThat(r.metrics().totalTrades()).isEqualTo(2);

        // AAA: 10주 10 -> 12 (이익 20), BBB: 5주 20 -> 18 (손실 -10), 합계 +10
        assertThat(r.metrics().totalReturnPct()).isCloseTo(1.0, within(1e-9));
        assertThat(r.metrics().winRatePct()).isCloseTo(50.0, within(1e-9));
    }

    @Test
    void 리밸런싱주기가_NONE이면_주문이_실행되지_않아야한다() {
        // given
        LocalDateTime t0 = TestFixtures.baseTime();
        LocalDateTime t1 = t0.plusDays(1);
        MultiAssetTimeSeries ts = new MultiAssetTimeSeries(Map.of(
                "AAA", List.of(
                        new Bar(t0, 10, 10, 10, 10, 1_000_000),
                        new Bar(t1, 12, 12, 12, 12, 1_000_000)
                )
        ));

        PortfolioConfig config = new PortfolioConfig(
                1000.0, List.of("AAA"), 10, 100.0, Map.of(),
                RebalanceSchedule.NONE,
                PortfolioConfig.AllocationType.FIXED_RATIO, 1.0,
                null, 0.0, 0.0
        );
        PortfolioEngine engine = new PortfolioEngine(config, ts);

        PortfolioStrategy strategy = (portfolio, prices, date, cfg, data) ->
                List.of(PortfolioOrder.buy("AAA", 10, prices.get("AAA"), 0, date.atTime(9, 0)));

        // when
        PortfolioResult r = engine.run(strategy);

        // then
        assertThat(r.trades()).isEmpty();
        assertThat(r.metrics().totalTrades()).isEqualTo(0);
        assertThat(r.equityCurve()).hasSize(2);
        assertThat(r.metrics().totalReturnPct()).isCloseTo(0.0, within(1e-9));
    }
}

