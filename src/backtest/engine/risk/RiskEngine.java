package backtest.engine.risk;

import backtest.engine.Bar;

import java.util.ArrayList;
import java.util.List;

/**
 * 독립 리스크 관리 엔진. RiskRule 집합 평가.
 */
public class RiskEngine {

    private final List<RiskRule> rules = new ArrayList<>();
    private RegimeFilter regimeFilter;
    private int lookbackForVolatility = 20;

    private boolean circuitBreakerTripped;
    private RiskDecision lastDecision;

    public RiskEngine addRule(RiskRule rule) {
        rules.add(rule);
        return this;
    }

    public RiskEngine regimeFilter(RegimeFilter filter) {
        this.regimeFilter = filter;
        return this;
    }

    public RiskEngine volatilityLookback(int bars) {
        this.lookbackForVolatility = Math.max(1, bars);
        return this;
    }

    /**
     * 신규 진입 허용 여부. CIRCUIT_BREAKER 또는 BLOCK_ENTRY 시 false.
     */
    public boolean allowEntry(RiskContext ctx) {
        RiskContext enriched = enrichContext(ctx);
        RiskDecision d = evaluate(enriched);
        lastDecision = d;

        if (d == RiskDecision.CIRCUIT_BREAKER) {
            circuitBreakerTripped = true;
            return false;
        }
        if (d == RiskDecision.BLOCK_ENTRY || d == RiskDecision.FORCE_EXIT) {
            return false;
        }
        return true;
    }

    /**
     * 포지션 강제 청산 필요 여부.
     */
    public boolean shouldForceExit(RiskContext ctx) {
        RiskContext enriched = enrichContext(ctx);
        for (RiskRule r : rules) {
            if (r.evaluate(enriched) == RiskDecision.FORCE_EXIT) return true;
        }
        return false;
    }

    /**
     * 서킷 브레이커 발동 여부. 발동 후에는 리셋 전까지 계속 true.
     */
    public boolean isCircuitBreakerTripped() {
        return circuitBreakerTripped;
    }

    public void resetCircuitBreaker() {
        circuitBreakerTripped = false;
    }

    public RiskDecision lastDecision() {
        return lastDecision;
    }

    private RiskContext enrichContext(RiskContext ctx) {
        double vol = computeVolatility(ctx);
        double baseline = computeBaselineVolatility(ctx);
        MarketRegime regime = regimeFilter != null && ctx.bars() != null
                ? regimeFilter.getRegime(ctx.bars(), ctx.barIndex())
                : ctx.regime();

        return new RiskContext(
                ctx.bars(), ctx.barIndex(), ctx.currentBar(), ctx.position(),
                ctx.trades(), ctx.equityCurve(), ctx.initialCapital(), ctx.currentEquity(),
                ctx.peakEquity(), ctx.dailyPnL(), ctx.currentDate(), ctx.consecutiveLosses(),
                ctx.symbolPnL(), ctx.symbol(), vol, regime,
                ctx.positionCount(), baseline, ctx.concentrationProvider());
    }

    private double computeVolatility(RiskContext ctx) {
        if (ctx.bars() == null || ctx.barIndex() < lookbackForVolatility) return 0;
        var bars = ctx.bars();
        double sum = 0, sumSq = 0;
        int n = 0;
        for (int i = Math.max(1, ctx.barIndex() - lookbackForVolatility + 1); i <= ctx.barIndex(); i++) {
            double prev = bars.get(i - 1).close();
            if (prev <= 0) continue;
            double r = (bars.get(i).close() - prev) / prev;
            sum += r;
            sumSq += r * r;
            n++;
        }
        if (n < 2) return 0;
        double mean = sum / n;
        return Math.sqrt(sumSq / n - mean * mean);
    }

    private double computeBaselineVolatility(RiskContext ctx) {
        if (ctx.bars() == null) return 0;
        int baseLen = Math.min(lookbackForVolatility * 2, ctx.barIndex());
        if (baseLen < lookbackForVolatility) return 0;
        double sum = 0;
        int windows = 0;
        for (int end = ctx.barIndex() - 1; end >= lookbackForVolatility && windows < 5; end--) {
            double sumR = 0, sumSq = 0;
            int n = 0;
            for (int i = Math.max(1, end - lookbackForVolatility + 1); i <= end; i++) {
                double prev = ctx.bars().get(i - 1).close();
                if (prev <= 0) continue;
                double r = (ctx.bars().get(i).close() - prev) / prev;
                sumR += r;
                sumSq += r * r;
                n++;
            }
            if (n >= 2) {
                double mean = sumR / n;
                sum += Math.sqrt(sumSq / n - mean * mean);
                windows++;
            }
        }
        return windows > 0 ? sum / windows : 0;
    }

    private RiskDecision evaluate(RiskContext ctx) {
        for (RiskRule r : rules) {
            RiskDecision d = r.evaluate(ctx);
            if (d != RiskDecision.ALLOW) return d;
        }
        return RiskDecision.ALLOW;
    }
}
