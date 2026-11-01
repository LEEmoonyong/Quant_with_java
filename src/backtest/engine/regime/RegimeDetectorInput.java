package backtest.engine.regime;

import backtest.engine.Bar;

import java.util.Collections;
import java.util.List;

/**
 * RegimeDetector 입력 데이터.
 * 벤치마크, breadth 등 선택적 입력 지원.
 */
public record RegimeDetectorInput(
        List<Bar> benchmarkBars,
        double advanceDeclineRatio,
        IndicatorSource indicatorSource
) {
    public RegimeDetectorInput {
        benchmarkBars = benchmarkBars != null && !benchmarkBars.isEmpty()
                ? List.copyOf(benchmarkBars) : Collections.emptyList();
    }

    public static RegimeDetectorInput empty() {
        return new RegimeDetectorInput(null, 1.0, null);
    }

    public static RegimeDetectorInput withBenchmark(List<Bar> benchmarkBars) {
        return new RegimeDetectorInput(benchmarkBars, 1.0, null);
    }

    public static RegimeDetectorInput withBreadth(double advanceDeclineRatio) {
        return new RegimeDetectorInput(null, advanceDeclineRatio, null);
    }

    public static RegimeDetectorInput full(List<Bar> benchmarkBars, double advanceDeclineRatio) {
        return new RegimeDetectorInput(benchmarkBars, advanceDeclineRatio, null);
    }

    public boolean hasBenchmark() {
        return benchmarkBars != null && !benchmarkBars.isEmpty();
    }

    public boolean hasBreadth() {
        return advanceDeclineRatio > 0 && advanceDeclineRatio != 1.0;
    }

    /** 지표 계산 소스 (캐시 등). null이면 Indicators 정적 메서드 사용. */
    public interface IndicatorSource {
        double smaAt(List<Bar> bars, int period, int index);
        double emaAt(List<Bar> bars, int period, int index);
        double atrAt(List<Bar> bars, int period, int index);
    }
}
