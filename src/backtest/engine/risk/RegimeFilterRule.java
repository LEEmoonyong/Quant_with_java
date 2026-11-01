package backtest.engine.risk;

import java.util.EnumSet;
import java.util.Set;

/**
 * 시장 레짐 필터. 특정 레짐에서 진입 차단.
 */
public record RegimeFilterRule(Set<MarketRegime> blockedRegimes) implements RiskRule {

    public RegimeFilterRule(MarketRegime... regimes) {
        this(regimes.length == 0 ? EnumSet.noneOf(MarketRegime.class) : EnumSet.of(regimes[0], regimes));
    }

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        if (ctx.regime() == null || !blockedRegimes.contains(ctx.regime())) return RiskDecision.ALLOW;
        return RiskDecision.BLOCK_ENTRY;
    }
}
