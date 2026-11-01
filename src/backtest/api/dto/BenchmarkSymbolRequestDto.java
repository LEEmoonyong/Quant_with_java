package backtest.api.dto;

import java.util.List;

public record BenchmarkSymbolRequestDto(
        List<Double> strategyEquityCurve,
        String benchmarkSymbol,
        String timeframe,
        String startDate,
        String endDate
) {}
