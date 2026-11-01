package backtest.engine;

import backtest.engine.bias.BacktestRange;
import backtest.engine.bias.BiasPreventionConfig;
import backtest.engine.bias.TrainTestMetrics;
import backtest.engine.data.MarketDataContext;
import backtest.engine.data.MarketEvent;
import backtest.engine.event.*;
import backtest.engine.execution.ExecutionTiming;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.margin.MarginAccount;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * MarketDataContext를 지원하는 이벤트 기반 백테스트 엔진.
 * 배당, 액면분할, 거래정지, 상장폐지, 결측 처리 반영.
 */
public class EventDrivenBacktestEngineWithMarketData {

    private final BacktestConfig config;
    private final EventBus eventBus;

    public EventDrivenBacktestEngineWithMarketData(BacktestConfig config) {
        this(config, new EventBus());
    }

    public EventDrivenBacktestEngineWithMarketData(BacktestConfig config, EventBus eventBus) {
        this.config = config;
        this.eventBus = eventBus;
    }

    public EventBus eventBus() {
        return eventBus;
    }

    /**
     * MarketDataContext 사용. resolvedBars, toBarMetadataList, isHaltedAt 활용.
     */
    public BacktestResult run(Strategy strategy, MarketDataContext marketData) {
        return run(strategy, marketData, new IndicatorService(), null);
    }

    public BacktestResult run(Strategy strategy, MarketDataContext marketData,
                              IndicatorService indicatorService, BacktestRange range) {
        List<Bar> bars = marketData.resolvedBarsExcludingSkips(
                backtest.engine.data.MissingDataGap.GapHandling.FILL_PREVIOUS_CLOSE);
        if (bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }

        List<Bar> originalBars = marketData.bars();
        List<BarMetadata> barMetadata = marketData.toBarMetadataList();

        EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
        return engine.run(strategy, bars, indicatorService, range, barMetadata,
                marketData::isHaltedAt);
    }
}
