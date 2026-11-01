package backtest.engine.risk;

import java.util.Map;

/**
 * 종목/섹터 집중도 제한 확장 포인트.
 * ConcentrationProvider가 없으면 ALLOW. 있으면 임계 초과 시 BLOCK_ENTRY.
 */
public record ConcentrationLimitRule(
        double maxSymbolWeightPct,
        double maxSectorWeightPct
) implements RiskRule {

    @Override
    public RiskDecision evaluate(RiskContext ctx) {
        var prov = ctx.concentrationProvider();
        if (prov == null) return RiskDecision.ALLOW;

        Map<String, Double> symWeights = prov.symbolWeights();
        if (symWeights != null) {
            for (double w : symWeights.values()) {
                if (w * 100 > maxSymbolWeightPct) return RiskDecision.BLOCK_ENTRY;
            }
        }

        Map<String, Double> secWeights = prov.sectorWeights();
        if (secWeights != null) {
            for (double w : secWeights.values()) {
                if (w * 100 > maxSectorWeightPct) return RiskDecision.BLOCK_ENTRY;
            }
        }

        return RiskDecision.ALLOW;
    }
}
