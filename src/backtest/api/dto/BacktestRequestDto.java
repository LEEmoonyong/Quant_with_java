package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * POST /api/backtest 요청 DTO.
 * 데이터 소스: bars(직접) | symbol+interval/timeframe+startDate+endDate(시장데이터)
 */
public record BacktestRequestDto(
        @Valid @NotNull StrategyParamsDto strategy,
        List<BarDto> bars,
        BacktestConfigDto config,
        RiskConfigDto riskConfig,
        RegimeConfigDto regimeConfig,
        Boolean eventDrivenMode,
        Boolean includeDebugLog,
        String symbol,
        String interval,
        String timeframe,
        String startDate,
        String endDate
) {
    public BacktestRequestDto(StrategyParamsDto strategy, List<BarDto> bars, BacktestConfigDto config) {
        this(strategy, bars, config, null, null, null, null, null, null, null, null, null);
    }

    public BacktestRequestDto(StrategyParamsDto strategy, List<BarDto> bars, BacktestConfigDto config,
                              RiskConfigDto riskConfig, RegimeConfigDto regimeConfig) {
        this(strategy, bars, config, riskConfig, regimeConfig, null, null, null, null, null, null, null);
    }

    /** interval 우선, 없으면 timeframe 반환 (시장/BUILDER용) */
    public String effectiveIntervalOrTimeframe() {
        if (interval != null && !interval.isBlank()) return interval;
        return timeframe;
    }

    public boolean useEventDriven() {
        return Boolean.TRUE.equals(eventDrivenMode);
    }

    public boolean useDebugLog() {
        return Boolean.TRUE.equals(includeDebugLog);
    }

    /** bars가 존재하고 비어있지 않음 */
    public boolean hasBars() {
        return bars != null && !bars.isEmpty();
    }

    /** 시장 데이터 모드: symbol + (interval 또는 timeframe) + startDate + endDate */
    public boolean useMarketData() {
        return symbol != null && !symbol.isBlank()
                && effectiveIntervalOrTimeframe() != null && !effectiveIntervalOrTimeframe().isBlank()
                && startDate != null && !startDate.isBlank()
                && endDate != null && !endDate.isBlank();
    }

    /** BUILDER 전략 + 유니버스: strategyId + (interval 또는 timeframe) + startDate + endDate (symbol 없음) */
    public boolean useBuilderUniverse() {
        if (!"BUILDER".equalsIgnoreCase(strategy != null ? strategy.strategyType() : null)) return false;
        Object id = strategy.params() != null ? strategy.params().get("strategyId") : null;
        return id != null && effectiveIntervalOrTimeframe() != null && !effectiveIntervalOrTimeframe().isBlank()
                && startDate != null && !startDate.isBlank()
                && endDate != null && !endDate.isBlank();
    }
}
