package backtest.api.service;

import backtest.api.dto.RiskConfigDto;
import backtest.engine.risk.*;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RiskConfigDto -> RiskEngine 변환.
 */
public final class RiskEngineBuilder {

    private RiskEngineBuilder() {}

    public static RiskEngine build(RiskConfigDto dto) {
        if (dto == null) return null;
        RiskEngine engine = new RiskEngine();

        if (dto.perSymbolLossLimit() != null && dto.perSymbolLossLimit() > 0) {
            engine.addRule(new PerSymbolLossLimitRule(dto.perSymbolLossLimit()));
        }
        if (dto.dailyLossLimit() != null && dto.dailyLossLimit() > 0) {
            engine.addRule(new DailyLossLimitRule(dto.dailyLossLimit()));
        }
        if (dto.dailyLossLimitPct() != null && dto.dailyLossLimitPct() > 0 && dto.dailyLossLimitPct() <= 100) {
            engine.addRule(new DailyLossLimitPctRule(dto.dailyLossLimitPct()));
        }
        if (dto.consecutiveLossLimit() != null && dto.consecutiveLossLimit() > 0) {
            engine.addRule(new ConsecutiveLossLimitRule(dto.consecutiveLossLimit()));
        }
        if (dto.volatilityThreshold() != null && dto.volatilityThreshold() > 0) {
            engine.addRule(new VolatilitySpikeRule(dto.volatilityThreshold()));
        }
        if (dto.volatilitySpikeMultiplier() != null && dto.volatilitySpikeMultiplier() > 0) {
            engine.addRule(new VolatilitySpikeRelativeRule(dto.volatilitySpikeMultiplier()));
        }
        if (dto.maxPositionCount() != null && dto.maxPositionCount() > 0) {
            engine.addRule(new MaxPositionCountRule(dto.maxPositionCount()));
        }
        if ((dto.maxSymbolWeightPct() != null && dto.maxSymbolWeightPct() > 0)
                || (dto.maxSectorWeightPct() != null && dto.maxSectorWeightPct() > 0)) {
            double sym = dto.maxSymbolWeightPct() != null && dto.maxSymbolWeightPct() > 0 ? dto.maxSymbolWeightPct() : 100;
            double sec = dto.maxSectorWeightPct() != null && dto.maxSectorWeightPct() > 0 ? dto.maxSectorWeightPct() : 100;
            engine.addRule(new ConcentrationLimitRule(sym, sec));
        }
        if (dto.blockedRegimes() != null && dto.blockedRegimes().length > 0) {
            Set<MarketRegime> regimes = Arrays.stream(dto.blockedRegimes())
                    .map(String::toUpperCase)
                    .map(MarketRegime::valueOf)
                    .collect(Collectors.toSet());
            engine.addRule(new RegimeFilterRule(regimes));
        }
        if (dto.portfolioMddLimitPct() != null && dto.portfolioMddLimitPct() > 0) {
            engine.addRule(new PortfolioMddLimitRule(dto.portfolioMddLimitPct(),
                    Boolean.TRUE.equals(dto.portfolioMddForceExit())));
        }
        if (dto.circuitBreakerDailyLossPct() != null || dto.circuitBreakerMddPct() != null) {
            double daily = dto.circuitBreakerDailyLossPct() != null ? dto.circuitBreakerDailyLossPct() : 0;
            double mdd = dto.circuitBreakerMddPct() != null ? dto.circuitBreakerMddPct() : 0;
            if (daily > 0 || mdd > 0) {
                engine.addRule(new CircuitBreakerRule(daily, mdd));
            }
        }
        int lookback = dto.regimeLookback() != null ? dto.regimeLookback() : 20;
        double volThresh = dto.volatilityThreshold() != null ? dto.volatilityThreshold() : 0.025;
        engine.regimeFilter(RegimeFilter.simple(lookback, volThresh));
        if (dto.volatilityLookback() != null) {
            engine.volatilityLookback(dto.volatilityLookback());
        }
        return engine;
    }
}
