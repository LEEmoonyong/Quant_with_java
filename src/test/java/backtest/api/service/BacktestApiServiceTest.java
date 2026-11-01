package backtest.api.service;

import backtest.TestFixtures;
import backtest.api.dto.BacktestConfigDto;
import backtest.api.dto.SingleMarketBacktestRequestDto;
import backtest.api.dto.StrategyParamsDto;
import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.service.FundamentalDataService;
import backtest.service.MarketDataService;
import backtest.service.data.CandlePriceMode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

public class BacktestApiServiceTest {

    @Test
    void 요청이_null이거나_strategy가_null이면_예외가_발생해야한다() {
        // given
        BacktestApiService svc = new BacktestApiService(mock(UserStrategyService.class), mock(MarketDataService.class), mock(UniverseResolverService.class), mock(FundamentalDataService.class));

        // when / then
        assertThatThrownBy(() -> svc.runSingleMarketBacktest(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> svc.runSingleMarketBacktest(new SingleMarketBacktestRequestDto(null, new BacktestConfigDto(null, null, null), "AAPL", "1d", "2024-01-01", "2024-01-10")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("strategy");
    }

    @Test
    void 일반전략에서_symbol이_비어있으면_예외가_발생해야한다() {
        // given
        BacktestApiService svc = new BacktestApiService(mock(UserStrategyService.class), mock(MarketDataService.class), mock(UniverseResolverService.class), mock(FundamentalDataService.class));
        SingleMarketBacktestRequestDto req = new SingleMarketBacktestRequestDto(
                new StrategyParamsDto("MA_CROSSOVER", Map.of()),
                new BacktestConfigDto(null, null, null),
                " ",
                "1d",
                "2024-01-01",
                "2024-01-10"
        );

        // when / then
        assertThatThrownBy(() -> svc.runSingleMarketBacktest(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("symbol");
    }

    @Test
    void 시장데이터가_비어있으면_예외가_발생해야한다() {
        // given
        UserStrategyService userStrategyService = mock(UserStrategyService.class);
        MarketDataService marketDataService = mock(MarketDataService.class);
        UniverseResolverService universeResolverService = mock(UniverseResolverService.class);
        BacktestApiService svc = new BacktestApiService(userStrategyService, marketDataService, universeResolverService, mock(FundamentalDataService.class));

        when(marketDataService.load(eq("AAPL"), any(Timeframe.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(new MarketDataService.LoadResult(List.of(), "mock", false, null, null, null, CandlePriceMode.RAW));

        SingleMarketBacktestRequestDto req = new SingleMarketBacktestRequestDto(
                new StrategyParamsDto("MA_CROSSOVER", Map.of()),
                new BacktestConfigDto(1000.0, 0.0, 0.0),
                "AAPL",
                "1d",
                "2024-01-01",
                "2024-01-10"
        );

        // when / then
        assertThatThrownBy(() -> svc.runSingleMarketBacktest(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("데이터가 없습니다");
    }

    @Test
    void 정상_요청이면_응답이_생성되어야한다() {
        // given
        UserStrategyService userStrategyService = mock(UserStrategyService.class);
        MarketDataService marketDataService = mock(MarketDataService.class);
        UniverseResolverService universeResolverService = mock(UniverseResolverService.class);
        BacktestApiService svc = new BacktestApiService(userStrategyService, marketDataService, universeResolverService, mock(FundamentalDataService.class));

        List<Bar> bars = List.of(
                new Bar(TestFixtures.baseTime(), 10, 10, 10, 10, 1_000_000),
                new Bar(TestFixtures.baseTime().plusDays(1), 10, 11, 9, 10, 1_000_000),
                new Bar(TestFixtures.baseTime().plusDays(2), 10, 12, 9, 11, 1_000_000)
        );
        when(marketDataService.load(eq("AAPL"), any(Timeframe.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(new MarketDataService.LoadResult(bars, "mock", false, null, bars.get(0).timestamp(), bars.get(bars.size() - 1).timestamp(), CandlePriceMode.RAW));

        SingleMarketBacktestRequestDto req = new SingleMarketBacktestRequestDto(
                new StrategyParamsDto("MA_CROSSOVER", Map.of("shortPeriod", 2, "longPeriod", 3, "stopLossPct", 0.05, "takeProfitPct", 0.1)),
                new BacktestConfigDto(1000.0, 0.0, 0.0),
                "AAPL",
                "1d",
                "2024-01-01",
                "2024-01-10"
        );

        // when
        var resp = svc.runSingleMarketBacktest(req);

        // then
        assertThat(resp).isNotNull();
        assertThat(resp.strategyName()).isNotBlank();
        assertThat(resp.equityCurve()).isNotEmpty();
        assertThat(resp.marketContext()).isNotNull();
        verify(marketDataService, times(1)).load(eq("AAPL"), any(Timeframe.class), any(LocalDate.class), any(LocalDate.class));
    }
}

