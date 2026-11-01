package backtest.engine.risk;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class MaxPositionCountRuleTest {

    @Test
    void 포지션수가_상한_미만이면_ALLOW여야한다() {
        // given
        MaxPositionCountRule rule = new MaxPositionCountRule(3);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                2, 0, null
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.ALLOW);
    }

    @Test
    void 포지션수가_상한과_같거나_크면_BLOCK_ENTRY여야한다() {
        // given
        MaxPositionCountRule rule = new MaxPositionCountRule(3);

        RiskContext eq = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                3, 0, null
        );
        RiskContext gt = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                4, 0, null
        );

        // when
        RiskDecision d1 = rule.evaluate(eq);
        RiskDecision d2 = rule.evaluate(gt);

        // then
        assertThat(d1).isEqualTo(RiskDecision.BLOCK_ENTRY);
        assertThat(d2).isEqualTo(RiskDecision.BLOCK_ENTRY);
    }
}

