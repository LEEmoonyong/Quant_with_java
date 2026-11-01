package backtest.engine.risk;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

public class ConcentrationLimitRuleTest {

    @Test
    void ConcentrationProvider가_없으면_ALLOW여야한다() {
        // given
        ConcentrationLimitRule rule = new ConcentrationLimitRule(30.0, 50.0);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                0, 0, null
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.ALLOW);
    }

    @Test
    void 종목비중이_상한을_초과하면_BLOCK_ENTRY여야한다() {
        // given
        ConcentrationProvider prov = new ConcentrationProvider() {
            @Override public Map<String, Double> symbolWeights() { return Map.of("AAPL", 0.31); }
            @Override public Map<String, Double> sectorWeights() { return Map.of(); }
        };
        ConcentrationLimitRule rule = new ConcentrationLimitRule(30.0, 50.0);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                0, 0, prov
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.BLOCK_ENTRY);
    }

    @Test
    void 섹터비중이_상한을_초과하면_BLOCK_ENTRY여야한다() {
        // given
        ConcentrationProvider prov = new ConcentrationProvider() {
            @Override public Map<String, Double> symbolWeights() { return Map.of("AAPL", 0.10); }
            @Override public Map<String, Double> sectorWeights() { return Map.of("TECH", 0.501); }
        };
        ConcentrationLimitRule rule = new ConcentrationLimitRule(30.0, 50.0);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                0, 0, prov
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.BLOCK_ENTRY);
    }

    @Test
    void 임계_이내면_ALLOW여야한다() {
        // given
        ConcentrationProvider prov = new ConcentrationProvider() {
            @Override public Map<String, Double> symbolWeights() { return Map.of("AAPL", 0.30); } // 30%는 허용
            @Override public Map<String, Double> sectorWeights() { return Map.of("TECH", 0.50); } // 50%는 허용
        };
        ConcentrationLimitRule rule = new ConcentrationLimitRule(30.0, 50.0);
        RiskContext ctx = new RiskContext(
                null, 0, null, null,
                List.of(), List.of(),
                1000.0, 1000.0, 1000.0,
                0, null, 0, 0, "", 0, MarketRegime.UNKNOWN,
                0, 0, prov
        );

        // when
        RiskDecision d = rule.evaluate(ctx);

        // then
        assertThat(d).isEqualTo(RiskDecision.ALLOW);
    }
}

