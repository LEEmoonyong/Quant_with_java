package backtest.api.service;

import backtest.api.dto.StrategyInfoDto;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 등록된 전략 목록을 제공한다.
 */
@Service
public class StrategyRegistry {

    private static final List<StrategyInfoDto> STRATEGIES = List.of(
            new StrategyInfoDto(
                    "MA_CROSSOVER",
                    "Moving Average Crossover",
                    "단기 이동평균이 장기 이동평균을 상향 돌파 시 매수, 하향 돌파 시 매도",
                    List.of("shortPeriod", "longPeriod", "stopLossPct", "takeProfitPct")
            ),
            new StrategyInfoDto(
                    "RSI_OVERSOLD",
                    "RSI Oversold Rebound",
                    "RSI 과매도 후 반등 시 매수, 과매수 시 매도",
                    List.of("oversold", "overbought", "stopLossPct", "takeProfitPct")
            ),
            new StrategyInfoDto(
                    "BREAKOUT",
                    "Breakout",
                    "N기간 최고가 상향 돌파 시 매수, 최저가 하향 돌파 시 매도",
                    List.of("lookbackPeriod", "stopLossPct", "takeProfitPct")
            )
    );

    public List<StrategyInfoDto> getAll() {
        return STRATEGIES;
    }
}
