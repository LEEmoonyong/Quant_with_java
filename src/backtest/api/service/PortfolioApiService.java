package backtest.api.service;

import backtest.api.dto.*;
import backtest.engine.Bar;
import backtest.portfolio.*;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 포트폴리오 백테스트 API 서비스.
 */
@Service
public class PortfolioApiService {

    public PortfolioBacktestResponseDto runBacktest(PortfolioBacktestRequestDto request) {
        Map<String, List<Bar>> barsBySymbol = new HashMap<>();
        for (Map.Entry<String, List<BarDto>> e : request.barsBySymbol().entrySet()) {
            barsBySymbol.put(e.getKey(), e.getValue().stream()
                    .map(b -> new Bar(b.timestamp(), b.open(), b.high(), b.low(), b.close(), b.volume()))
                    .toList());
        }

        PortfolioConfigDto cdto = request.config();
        if (cdto == null) cdto = new PortfolioConfigDto(null, null, null, null, null, null, null, null, null, null, null);

        double initialCapital = cdto.initialCapital() != null ? cdto.initialCapital() : 10_000_000;
        List<String> targetUniverse = cdto.targetUniverse();
        if (targetUniverse == null || targetUniverse.isEmpty()) targetUniverse = List.copyOf(barsBySymbol.keySet());
        int maxPositions = cdto.maxPositions() != null ? cdto.maxPositions() : 10;
        double maxSymbolWeightPct = cdto.maxSymbolWeightPct() != null ? cdto.maxSymbolWeightPct() : 20.0;
        RebalanceSchedule schedule = parseSchedule(cdto.rebalanceSchedule());
        double feeRate = cdto.feeRate() != null ? cdto.feeRate() : 0.001;
        double slippageRate = cdto.slippageRate() != null ? cdto.slippageRate() : 0.0005;
        Double maxMdd = cdto.maxPortfolioDrawdownPct();
        double allocParam = cdto.allocationParam() != null ? cdto.allocationParam() : 0.1;

        PortfolioConfig config = new PortfolioConfig(
                initialCapital, targetUniverse, maxPositions, maxSymbolWeightPct,
                cdto.maxSectorWeightPct(), schedule,
                PortfolioConfig.AllocationType.FIXED_RATIO, allocParam,
                maxMdd, feeRate, slippageRate
        );

        MultiAssetTimeSeries data = new MultiAssetTimeSeries(barsBySymbol, request.symbolToSector());
        PortfolioStrategy strategy = new EqualWeightRebalanceStrategy(0.02);
        PortfolioEngine engine = new PortfolioEngine(config, data);
        PortfolioResult result = engine.run(strategy);

        var m = result.metrics();
        return new PortfolioBacktestResponseDto(
                result.equityCurve(),
                new PortfolioBacktestResponseDto.PortfolioMetricsDto(
                        m.totalReturnPct(), m.maxDrawdownPct(), m.sharpeRatio(),
                        m.totalTrades(), m.winRatePct(), m.totalFees()
                )
        );
    }

    private static RebalanceSchedule parseSchedule(String s) {
        if (s == null) return RebalanceSchedule.MONTHLY;
        return switch (s.toUpperCase()) {
            case "NONE" -> RebalanceSchedule.NONE;
            case "DAILY" -> RebalanceSchedule.DAILY;
            case "WEEKLY" -> RebalanceSchedule.WEEKLY;
            case "MONTHLY" -> RebalanceSchedule.MONTHLY;
            default -> RebalanceSchedule.MONTHLY;
        };
    }
}
