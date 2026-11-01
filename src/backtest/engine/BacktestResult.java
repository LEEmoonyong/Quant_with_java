package backtest.engine;

import backtest.engine.bias.TrainTestMetrics;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 백테스트 실행 결과.
 * BacktestRange로 train/test 분할 시 trainTestMetrics 제공.
 * bars: 리포트(월별/연별 등) 생성을 위한 사용 구간 봉 목록. equityCurve와 1:1 대응.
 * exitMetas: trades와 1:1 대응 (청산 사유, barsHeld, MFE/MAE %).
 * signalCountEntry/Exit, skippedSignalsByWarmup/ByCapital: 진단용 신호 카운트.
 * rejectedEntryAttempts: 진입 시도 후 자본/사이징으로 거부된 내역(진단용).
 */
public record BacktestResult(
        List<Trade> trades,
        List<Order> orders,
        List<Double> equityCurve,
        PerformanceMetrics metrics,
        BacktestConfig config,
        TrainTestMetrics trainTestMetrics,
        List<Bar> bars,
        List<ExitMeta> exitMetas,
        int signalCountEntry,
        int signalCountExit,
        int skippedSignalsByWarmup,
        int skippedSignalsByCapital,
        int rawEntrySignalCount,
        int rawExitSignalCount,
        List<EntryAttemptResult> rejectedEntryAttempts
) {
    public BacktestResult(List<Trade> trades, List<Order> orders, List<Double> equityCurve,
                          PerformanceMetrics metrics, BacktestConfig config) {
        this(trades, orders, equityCurve, metrics, config, null, null, null, 0, 0, 0, 0, 0, 0, null);
    }

    public BacktestResult(List<Trade> trades, List<Order> orders, List<Double> equityCurve,
                          PerformanceMetrics metrics, BacktestConfig config, TrainTestMetrics trainTestMetrics) {
        this(trades, orders, equityCurve, metrics, config, trainTestMetrics, null, null, 0, 0, 0, 0, 0, 0, null);
    }

    public BacktestResult(List<Trade> trades, List<Order> orders, List<Double> equityCurve,
                          PerformanceMetrics metrics, BacktestConfig config, TrainTestMetrics trainTestMetrics, List<Bar> bars) {
        this(trades, orders, equityCurve, metrics, config, trainTestMetrics, bars, null, 0, 0, 0, 0, 0, 0, null);
    }

    public BacktestResult(List<Trade> trades, List<Order> orders, List<Double> equityCurve,
                          PerformanceMetrics metrics, BacktestConfig config, TrainTestMetrics trainTestMetrics, List<Bar> bars, List<ExitMeta> exitMetas) {
        this(trades, orders, equityCurve, metrics, config, trainTestMetrics, bars, exitMetas, 0, 0, 0, 0, 0, 0, null);
    }

    public BacktestResult {
        trades = trades != null ? List.copyOf(trades) : Collections.emptyList();
        orders = orders != null ? List.copyOf(orders) : Collections.emptyList();
        equityCurve = equityCurve != null ? List.copyOf(equityCurve) : Collections.emptyList();
        bars = bars != null ? List.copyOf(bars) : null;
        exitMetas = exitMetas != null ? List.copyOf(exitMetas) : null;
        rejectedEntryAttempts = rejectedEntryAttempts != null ? List.copyOf(rejectedEntryAttempts) : List.of();
    }

    public Optional<TrainTestMetrics> trainTestMetricsOpt() {
        return Optional.ofNullable(trainTestMetrics);
    }

    public Optional<List<Bar>> barsOpt() {
        return Optional.ofNullable(bars);
    }
}
