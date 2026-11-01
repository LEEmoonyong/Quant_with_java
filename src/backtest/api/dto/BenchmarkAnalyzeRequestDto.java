package backtest.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * POST /api/benchmark/analyze 요청.
 * strategyEquityCurve 필수.
 * benchmarkEquityCurve 또는 (benchmarkPeriodReturns + initialCapital) 중 하나 필수.
 */
public record BenchmarkAnalyzeRequestDto(
        @NotEmpty(message = "strategyEquityCurve는 비어있을 수 없습니다")
        List<Double> strategyEquityCurve,

        List<Double> benchmarkEquityCurve,

        List<Double> benchmarkPeriodReturns,

        Double initialCapital,

        List<BarDto> bars
) {}
