package backtest.api.service;

import backtest.api.dto.*;
import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.engine.PerformanceMetrics;
import backtest.engine.Strategy;
import backtest.optimization.StrategyOptimizer;
import backtest.walkforward.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Walk-Forward API 서비스.
 * BacktestRequestMapper 사용, StrategyOptimizer 기반 통합.
 */
@Service
public class WalkForwardApiService {

    private final UserStrategyService userStrategyService;
    private final BacktestRequestMapper mapper;

    public WalkForwardApiService(UserStrategyService userStrategyService,
                                 BacktestRequestMapper mapper) {
        this.userStrategyService = userStrategyService;
        this.mapper = mapper;
    }

    public WalkForwardResponseDto run(WalkForwardRequestDto request) {
        List<Bar> bars = mapper.toBars(request.bars());
        BacktestConfig config = mapper.toConfig(request.config());
        ParamGrid grid = mapper.toParamGrid(request.strategyType(), request.paramGrid(), request.params());

        if (grid == null || grid.generate().isEmpty()) {
            return new WalkForwardResponseDto(request.strategyType(), List.of());
        }

        WalkForwardConfig.WindowType wt = "EXPANDING".equalsIgnoreCase(request.windowType())
                ? WalkForwardConfig.WindowType.EXPANDING : WalkForwardConfig.WindowType.ROLLING;
        WalkForwardConfig wfConfig = WalkForwardConfig.builder()
                .windowType(wt)
                .trainSize(request.trainSize() != null ? request.trainSize() : 252)
                .validationSize(request.validationSize() != null ? request.validationSize() : 63)
                .stepSize(request.stepSize() != null ? request.stepSize() : 63)
                .build();

        WalkForwardOptimizationOptions optOpts = buildOptimizationOptions(request);

        BiFunction<String, Map<String, Object>, Strategy> strategyCreator =
                (type, params) -> StrategyFactory.create(type, params, userStrategyService);

        WalkForwardRunner runner = new WalkForwardRunner(config, wfConfig, strategyCreator)
                .optimizationOptions(optOpts);

        WalkForwardReport report = runner.run(request.strategyType(), grid, bars);

        List<WalkForwardPeriodDto> periods = new ArrayList<>();
        for (int i = 0; i < report.optimizationResults().size(); i++) {
            OptimizationResult opt = report.optimizationResults().get(i);
            ValidationResult val = report.validationResults().get(i);
            Map<String, Object> bestParamsMap = new LinkedHashMap<>(opt.bestParams().toMap());
            periods.add(new WalkForwardPeriodDto(
                    opt.periodIndex(),
                    toMetrics(opt.trainMetrics()),
                    val.validationMetrics() != null ? toMetrics(val.validationMetrics()) : null,
                    bestParamsMap,
                    opt.objectiveValue(),
                    val.validationScore(),
                    opt.bestParams().toString()));
        }

        return new WalkForwardResponseDto(
                report.strategyType(),
                periods,
                report.averageValidationReturn(),
                report.averageValidationSharpe(),
                report.averageValidationMaxDrawdown(),
                report.averageValidationScore(),
                report.totalValidationTrades());
    }

    private WalkForwardOptimizationOptions buildOptimizationOptions(WalkForwardRequestDto request) {
        StrategyOptimizer.SearchType searchType = "RANDOM".equalsIgnoreCase(request.searchType())
                ? StrategyOptimizer.SearchType.RANDOM : StrategyOptimizer.SearchType.GRID;
        int randomTrials = request.randomTrials() != null ? request.randomTrials() : 100;
        int topN = request.topN() != null ? request.topN() : 1;

        return WalkForwardOptimizationOptions.builder()
                .searchType(searchType)
                .randomTrials(randomTrials)
                .topN(topN)
                .build();
    }

    private MetricsSummaryDto toMetrics(PerformanceMetrics m) {
        if (m == null) return null;
        return new MetricsSummaryDto(
                m.totalReturnPct(), m.maxDrawdownPct(), m.sharpeRatio(), m.profitFactor(), m.totalTrades());
    }
}
