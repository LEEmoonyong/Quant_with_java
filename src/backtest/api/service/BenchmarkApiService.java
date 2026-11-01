package backtest.api.service;

import backtest.api.dto.BarDto;
import backtest.api.dto.BenchmarkAnalyzeRequestDto;
import backtest.api.dto.BenchmarkAnalyzeResponseDto;
import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.engine.report.BenchmarkAnalyzer;
import backtest.engine.report.ComparativePerformanceReport;
import backtest.service.MarketDataService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 벤치마크 분석 API 서비스.
 */
@Service
public class BenchmarkApiService {

    private final MarketDataService marketDataService;

    public BenchmarkApiService(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    /**
     * 벤치마크 심볼 기반 분석.
     * 벤치마크 종목의 시장 데이터를 자동 로드하여 자산곡선을 생성 후 비교.
     */
    public BenchmarkAnalyzeResponseDto analyzeWithSymbol(
            List<Double> strategyEquityCurve, String benchmarkSymbol,
            String timeframe, String startDate, String endDate) {
        Timeframe tf = Timeframe.from(timeframe != null ? timeframe : "D1");
        if (tf == null) tf = Timeframe.D1;
        LocalDate start = LocalDate.parse(startDate);
        LocalDate end = LocalDate.parse(endDate);

        var loadResult = marketDataService.load(benchmarkSymbol, tf, start, end);
        if (loadResult.bars() == null || loadResult.bars().isEmpty()) {
            throw new IllegalArgumentException("벤치마크 종목의 데이터를 불러올 수 없습니다: " + benchmarkSymbol);
        }

        List<Bar> benchBars = loadResult.bars();
        // 벤치마크 close 가격으로 자산곡선 생성 (초기 자본 = 전략 초기 자본과 동일)
        double initialCapital = strategyEquityCurve.get(0);
        List<Double> benchmarkCurve = new ArrayList<>();
        double basePrice = benchBars.get(0).close();
        for (Bar b : benchBars) {
            benchmarkCurve.add(initialCapital * (b.close() / basePrice));
        }

        // 전략 곡선과 벤치마크 곡선 길이 맞추기 (짧은 쪽에 맞춤)
        int len = Math.min(strategyEquityCurve.size(), benchmarkCurve.size());
        List<Double> trimmedStrategy = strategyEquityCurve.subList(0, len);
        List<Double> trimmedBenchmark = benchmarkCurve.subList(0, len);
        List<Bar> trimmedBars = benchBars.subList(0, Math.min(len, benchBars.size()));

        ComparativePerformanceReport report = BenchmarkAnalyzer.analyze(
                trimmedStrategy, trimmedBenchmark, trimmedBars);
        return toDto(report);
    }

    public BenchmarkAnalyzeResponseDto analyze(BenchmarkAnalyzeRequestDto request) {
        List<Bar> bars = request.bars() != null
                ? request.bars().stream()
                    .map(b -> new Bar(b.timestamp(), b.open(), b.high(), b.low(), b.close(), b.volume()))
                    .toList()
                : null;

        ComparativePerformanceReport report;
        if (request.benchmarkEquityCurve() != null && !request.benchmarkEquityCurve().isEmpty()) {
            report = BenchmarkAnalyzer.analyze(
                    request.strategyEquityCurve(),
                    request.benchmarkEquityCurve(),
                    bars
            );
        } else if (request.benchmarkPeriodReturns() != null && !request.benchmarkPeriodReturns().isEmpty()
                && request.initialCapital() != null && request.initialCapital() > 0) {
            report = BenchmarkAnalyzer.analyze(
                    request.strategyEquityCurve(),
                    request.benchmarkPeriodReturns(),
                    request.initialCapital(),
                    bars
            );
        } else {
            throw new IllegalArgumentException(
                    "benchmarkEquityCurve 또는 (benchmarkPeriodReturns + initialCapital)이 필요합니다.");
        }

        return toDto(report);
    }

    private BenchmarkAnalyzeResponseDto toDto(ComparativePerformanceReport report) {
        var m = report.metrics();
        var metricsDto = new BenchmarkAnalyzeResponseDto.ComparativeMetricsDto(
                m.alphaPct(), m.beta(), m.excessReturnPct(), m.trackingErrorPct(),
                m.informationRatio(), m.strategyMaxDrawdownPct(), m.benchmarkMaxDrawdownPct()
        );

        List<BenchmarkAnalyzeResponseDto.ChartDataPointDto> chartDtos = report.chartData().stream()
                .map(c -> new BenchmarkAnalyzeResponseDto.ChartDataPointDto(
                        c.timestamp() != null ? c.timestamp().toString() : "",
                        c.strategyCumulativeReturnPct(),
                        c.benchmarkCumulativeReturnPct(),
                        c.strategyDrawdownPct(),
                        c.benchmarkDrawdownPct()
                ))
                .toList();

        return new BenchmarkAnalyzeResponseDto(
                report.strategyEquityCurve(),
                report.benchmarkEquityCurve(),
                report.strategyPeriodReturns(),
                report.benchmarkPeriodReturns(),
                report.excessReturns(),
                metricsDto,
                chartDtos
        );
    }
}
