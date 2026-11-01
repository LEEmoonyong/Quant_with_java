package backtest.engine.risk;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class DailyLossLimitRuleTest {

    @Test
    void 일일손실이_한도_이내면_ALLOW여야한다() {
        // given
        DailyLossLimitRule rule = new DailyLossLimitRule(100.0);
        RiskContext ctx = RiskContext.builder()
                .initialCapital(1000)
                .equityCurve(List.of(1000.0))
                .build();

        // when
        RiskDecision d = rule.evaluate(ctx); // dailyPnL=0

        // then
        assertThat(d).isEqualTo(RiskDecision.ALLOW);
    }

    @Test
    void 일일손실이_한도를_초과하면_BLOCK_ENTRY여야한다() {
        // given
        DailyLossLimitRule rule = new DailyLossLimitRule(100.0);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                -100.01, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                0, 0, null
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.BLOCK_ENTRY);
    }
}

