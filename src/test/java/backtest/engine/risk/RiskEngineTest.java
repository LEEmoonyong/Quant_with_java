package backtest.engine.risk;

import backtest.TestFixtures;
import backtest.engine.Bar;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

public class RiskEngineTest {

    @Test
    void 룰이_ALLOW면_allowEntry가_true여야한다() {
        // given
        RiskRule rule = mock(RiskRule.class);
        when(rule.evaluate(any())).thenReturn(RiskDecision.ALLOW);
        RiskEngine engine = new RiskEngine().addRule(rule);

        List<Bar> bars = TestFixtures.createBarsFromCloses(100, 100, 100, 100, 100, 100, 100, 100, 100, 100,
                100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100);
        RiskContext ctx = RiskContext.builder()
                .bars(bars)
                .barIndex(20)
                .initialCapital(1000)
                .equityCurve(List.of(1000.0))
                .build();

        // when
        boolean allowed = engine.allowEntry(ctx);

        // then
        assertThat(allowed).isTrue();
        assertThat(engine.lastDecision()).isEqualTo(RiskDecision.ALLOW);
        assertThat(engine.isCircuitBreakerTripped()).isFalse();
        verify(rule, times(1)).evaluate(any());
    }

    @Test
    void 룰이_BLOCK_ENTRY면_allowEntry가_false여야한다() {
        // given
        RiskRule rule = mock(RiskRule.class);
        when(rule.evaluate(any())).thenReturn(RiskDecision.BLOCK_ENTRY);
        RiskEngine engine = new RiskEngine().addRule(rule);

        RiskContext ctx = RiskContext.builder().initialCapital(1000).equityCurve(List.of(1000.0)).build();

        // when
        boolean allowed = engine.allowEntry(ctx);

        // then
        assertThat(allowed).isFalse();
        assertThat(engine.lastDecision()).isEqualTo(RiskDecision.BLOCK_ENTRY);
        assertThat(engine.isCircuitBreakerTripped()).isFalse();
    }

    @Test
    void 룰이_FORCE_EXIT면_allowEntry가_false여야한다() {
        // given
        RiskRule rule = mock(RiskRule.class);
        when(rule.evaluate(any())).thenReturn(RiskDecision.FORCE_EXIT);
        RiskEngine engine = new RiskEngine().addRule(rule);

        RiskContext ctx = RiskContext.builder().initialCapital(1000).equityCurve(List.of(1000.0)).build();

        // when
        boolean allowed = engine.allowEntry(ctx);

        // then
        assertThat(allowed).isFalse();
        assertThat(engine.lastDecision()).isEqualTo(RiskDecision.FORCE_EXIT);
        assertThat(engine.isCircuitBreakerTripped()).isFalse();
    }

    @Test
    void 룰이_CIRCUIT_BREAKER면_allowEntry가_false이고_서킷브레이커가_트립되어야한다() {
        // given
        RiskRule rule = mock(RiskRule.class);
        when(rule.evaluate(any())).thenReturn(RiskDecision.CIRCUIT_BREAKER);
        RiskEngine engine = new RiskEngine().addRule(rule);

        RiskContext ctx = RiskContext.builder().initialCapital(1000).equityCurve(List.of(1000.0)).build();

        // when
        boolean allowed = engine.allowEntry(ctx);

        // then
        assertThat(allowed).isFalse();
        assertThat(engine.lastDecision()).isEqualTo(RiskDecision.CIRCUIT_BREAKER);
        assertThat(engine.isCircuitBreakerTripped()).isTrue();
    }

    @Test
    void shouldForceExit는_FORCE_EXIT_룰이_하나라도_있으면_true여야한다() {
        // given
        RiskRule allow = mock(RiskRule.class);
        when(allow.evaluate(any())).thenReturn(RiskDecision.ALLOW);
        RiskRule forceExit = mock(RiskRule.class);
        when(forceExit.evaluate(any())).thenReturn(RiskDecision.FORCE_EXIT);

        RiskEngine engine = new RiskEngine()
                .addRule(allow)
                .addRule(forceExit);

        RiskContext ctx = RiskContext.builder().initialCapital(1000).equityCurve(List.of(1000.0)).build();

        // when
        boolean should = engine.shouldForceExit(ctx);

        // then
        assertThat(should).isTrue();
        verify(forceExit, times(1)).evaluate(any());
    }

    @Test
    void resetCircuitBreaker로_서킷브레이커를_해제할_수_있어야한다() {
        // given
        RiskRule rule = mock(RiskRule.class);
        when(rule.evaluate(any())).thenReturn(RiskDecision.CIRCUIT_BREAKER);
        RiskEngine engine = new RiskEngine().addRule(rule);

        RiskContext ctx = RiskContext.builder().initialCapital(1000).equityCurve(List.of(1000.0)).build();
        engine.allowEntry(ctx);
        assertThat(engine.isCircuitBreakerTripped()).isTrue();

        // when
        engine.resetCircuitBreaker();

        // then
        assertThat(engine.isCircuitBreakerTripped()).isFalse();
    }
}

