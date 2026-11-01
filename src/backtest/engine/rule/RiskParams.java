package backtest.engine.rule;

/**
 * 리스크 파라미터 (손절/익절/포지션 크기).
 */
public record RiskParams(
        Double stopLossPct,
        Double takeProfitPct,
        double positionSizePct
) {
    public static RiskParams of(double stopLossPct, double takeProfitPct, double positionSizePct) {
        return new RiskParams(stopLossPct, takeProfitPct, Math.min(1, Math.max(0, positionSizePct)));
    }

    /** 손절/익절 없음, 포지션 크기 99% */
    public static RiskParams noRisk() {
        return new RiskParams(null, null, 0.99);
    }
}
