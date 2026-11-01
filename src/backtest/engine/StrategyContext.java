package backtest.engine;

import backtest.engine.bias.LookAheadGuard;
import backtest.engine.data.ValuationLookup;
import backtest.engine.indicator.IndicatorService;

import java.util.List;

/**
 * 전략이 신호를 생성할 때 참조하는 컨텍스트.
 * 시계열 데이터, 현재 인덱스, 포지션, 자본 상태, 지표 서비스(캐시)를 담는다.
 * Look-ahead bias 방지: visibleBars()는 currentIndex 이하만 반환.
 */
public record StrategyContext(
        List<Bar> bars,
        int currentIndex,
        Position position,
        double cash,
        double equity,
        IndicatorService indicatorService,
        boolean enforceLookAhead,
        ValuationLookup valuationLookup
) {
    public StrategyContext(List<Bar> bars, int currentIndex, Position position, double cash, double equity) {
        this(bars, currentIndex, position, cash, equity, null, false, null);
    }

    public StrategyContext(List<Bar> bars, int currentIndex, Position position, double cash, double equity,
                           IndicatorService indicatorService) {
        this(bars, currentIndex, position, cash, equity, indicatorService, false, null);
    }

    public StrategyContext(List<Bar> bars, int currentIndex, Position position, double cash, double equity,
                           IndicatorService indicatorService, boolean enforceLookAhead) {
        this(bars, currentIndex, position, cash, equity, indicatorService, enforceLookAhead, null);
    }

    /**
     * 현재 봉 시점의 기업가치 지표(PER 등). 데이터가 없으면 null.
     * 주가에 의존하므로 봉마다 값이 달라진다.
     */
    public Double valuationMetric(String metricKey) {
        if (valuationLookup == null) return null;
        return valuationLookup.metric(metricKey, currentBar().timestamp().toLocalDate(), currentPrice());
    }

    public Bar currentBar() {
        return bars.get(currentIndex);
    }

    public double currentPrice() {
        return currentBar().close();
    }

    public boolean hasPosition() {
        return position != null;
    }

    /**
     * Look-ahead 방지: currentIndex 이하 bar만 반환. 미래 데이터 접근 불가.
     */
    public List<Bar> visibleBars() {
        return LookAheadGuard.visibleBars(bars, currentIndex);
    }

    /**
     * 인덱스 from(포함) ~ to(미포함) 범위의 바. enforceLookAhead 시 to > currentIndex+1이면 예외.
     */
    public List<Bar> subBars(int from, int to) {
        if (enforceLookAhead) {
            LookAheadGuard.validateSubBars(from, to, currentIndex, bars.size());
        }
        return bars.subList(Math.max(0, from), Math.min(bars.size(), to));
    }
}
