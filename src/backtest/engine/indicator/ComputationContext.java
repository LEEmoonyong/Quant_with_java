package backtest.engine.indicator;

import backtest.engine.Bar;

import java.util.List;

/**
 * 지표 계산 컨텍스트.
 * 종목별 bars, symbol, IndicatorService를 묶는다.
 * 백테스트 1회 실행당 1개 생성, 전략 간 공유.
 */
public record ComputationContext(
        List<Bar> bars,
        String symbol,
        IndicatorService indicatorService
) {
    public ComputationContext(List<Bar> bars, IndicatorService indicatorService) {
        this(bars, "default", indicatorService);
    }

    public List<Bar> bars() {
        return bars;
    }

    public String symbol() {
        return symbol;
    }

    public IndicatorService indicatorService() {
        return indicatorService;
    }
}
