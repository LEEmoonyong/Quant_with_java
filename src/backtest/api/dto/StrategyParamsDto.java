package backtest.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * 전략 파라미터 DTO.
 * strategyType에 따라 params의 키가 달라진다.
 * <p>
 * MA_CROSSOVER: shortPeriod, longPeriod, stopLossPct, takeProfitPct
 * RSI_OVERSOLD: oversold, overbought, stopLossPct, takeProfitPct
 * BREAKOUT: lookbackPeriod, stopLossPct, takeProfitPct
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StrategyParamsDto(
        String strategyType,
        Map<String, Object> params
) {
}
