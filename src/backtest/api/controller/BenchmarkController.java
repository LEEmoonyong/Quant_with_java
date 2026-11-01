package backtest.api.controller;

import backtest.api.dto.BenchmarkAnalyzeRequestDto;
import backtest.api.dto.BenchmarkAnalyzeResponseDto;
import backtest.api.dto.BenchmarkSymbolRequestDto;
import backtest.api.service.BenchmarkApiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 벤치마크 분석 REST API.
 */
@RestController
@RequestMapping("/api")
public class BenchmarkController {

    private final BenchmarkApiService benchmarkApiService;

    public BenchmarkController(BenchmarkApiService benchmarkApiService) {
        this.benchmarkApiService = benchmarkApiService;
    }

    /**
     * POST /api/benchmark/analyze - 전략 vs 벤치마크 비교 분석
     */
    @PostMapping("/benchmark/analyze")
    public ResponseEntity<BenchmarkAnalyzeResponseDto> analyze(@Valid @RequestBody BenchmarkAnalyzeRequestDto request) {
        BenchmarkAnalyzeResponseDto response = benchmarkApiService.analyze(request);
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/benchmark/analyzeSymbol - 벤치마크 심볼 기반 비교 분석.
     */
    @PostMapping("/benchmark/analyzeSymbol")
    public ResponseEntity<BenchmarkAnalyzeResponseDto> analyzeWithSymbol(
            @RequestBody BenchmarkSymbolRequestDto request) {
        if (request.strategyEquityCurve() == null || request.strategyEquityCurve().isEmpty()) {
            throw new IllegalArgumentException("strategyEquityCurve는 필수입니다");
        }
        if (request.benchmarkSymbol() == null || request.benchmarkSymbol().isBlank()) {
            throw new IllegalArgumentException("benchmarkSymbol은 필수입니다");
        }

        BenchmarkAnalyzeResponseDto response = benchmarkApiService.analyzeWithSymbol(
                request.strategyEquityCurve(), request.benchmarkSymbol(),
                request.timeframe(), request.startDate(), request.endDate());
        return ResponseEntity.ok(response);
    }
}
