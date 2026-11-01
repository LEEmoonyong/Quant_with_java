package backtest.api.service;

import backtest.api.dto.*;
import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.engine.Strategy;
import backtest.optimization.*;
import backtest.walkforward.ParamGrid;
import backtest.walkforward.ParameterSet;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * 최적화 API 서비스.
 * BacktestRequestMapper 사용, StrategyOptimizer(ParameterEvaluationEngine) 기반.
 */
@Service
public class OptimizationApiService {

    private final UserStrategyService userStrategyService;
    private final BacktestRequestMapper mapper;

    public OptimizationApiService(UserStrategyService userStrategyService,
                                  BacktestRequestMapper mapper) {
        this.userStrategyService = userStrategyService;
        this.mapper = mapper;
    }

    public OptimizationResponseDto run(OptimizationRequestDto request) {
        List<Bar> bars = mapper.toBars(request.bars());
        BacktestConfig config = mapper.toConfig(request.config());
        ParamGrid grid = mapper.toParamGrid(request.strategyType(), request.paramGrid(), request.params());

        if (grid == null || grid.generate().isEmpty()) {
            return new OptimizationResponseDto(List.of());
        }

        StrategyOptimizer.SearchType searchType = "RANDOM".equalsIgnoreCase(request.searchType())
                ? StrategyOptimizer.SearchType.RANDOM : StrategyOptimizer.SearchType.GRID;

        BiFunction<String, Map<String, Object>, Strategy> strategyCreator =
                (type, params) -> StrategyFactory.create(type, params, userStrategyService);

        StrategyOptimizer optimizer = new StrategyOptimizer(config, strategyCreator)
                .searchType(searchType)
                .topN(request.topN() != null ? request.topN() : 10)
                .trainRatio(request.trainRatio() != null ? request.trainRatio() : 0.7);
        if (searchType == StrategyOptimizer.SearchType.RANDOM && request.randomTrials() != null) {
            optimizer.randomTrials(request.randomTrials());
        }

        List<OptimizationRun> runs = optimizer.run(request.strategyType(), grid, bars);
        List<OptimizationRunDto> dtos = runs.stream().map(this::toDto).toList();
        return new OptimizationResponseDto(dtos);
    }

    private OptimizationRunDto toDto(OptimizationRun r) {
        Map<String, Object> params = new LinkedHashMap<>(r.params().toMap());
        MetricsSummaryDto inSample = toMetrics(r.inSampleMetrics());
        MetricsSummaryDto oos = r.hasOutOfSample() ? toMetrics(r.outOfSampleMetrics()) : null;
        return new OptimizationRunDto(params, inSample, oos, r.inSampleScore(), r.outOfSampleScore());
    }

    private MetricsSummaryDto toMetrics(backtest.engine.PerformanceMetrics m) {
        if (m == null) return null;
        return new MetricsSummaryDto(
                m.totalReturnPct(), m.maxDrawdownPct(), m.sharpeRatio(), m.profitFactor(), m.totalTrades());
    }
}
