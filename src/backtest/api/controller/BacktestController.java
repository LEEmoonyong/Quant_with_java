package backtest.api.controller;

import backtest.api.dto.BacktestCompareRequestDto;
import backtest.api.dto.BacktestCompareResponseDto;
import backtest.api.dto.BacktestResponseDto;
import backtest.api.dto.MultiSymbolBacktestRequestDto;
import backtest.api.dto.MultiSymbolBacktestResponseDto;
import backtest.api.dto.EventDrivenBacktestRequestDto;
import backtest.api.dto.EventDrivenBacktestResponseDto;
import backtest.api.dto.SingleMarketBacktestRequestDto;
import backtest.api.service.BacktestApiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 백테스트 REST API 컨트롤러.
 */
@RestController
@RequestMapping("/api")
public class BacktestController {

    private final BacktestApiService backtestApiService;

    public BacktestController(BacktestApiService backtestApiService) {
        this.backtestApiService = backtestApiService;
    }

    /**
     * POST /api/backtest - 단일 전략 백테스트
     */
    @PostMapping("/backtest")
    public ResponseEntity<BacktestResponseDto> runBacktest(@Valid @RequestBody SingleMarketBacktestRequestDto request) {
        BacktestResponseDto response = backtestApiService.runSingleMarketBacktest(request);
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/backtest/event-driven - 이벤트 기반 백테스트 (디버그 로그 optional)
     */
    @PostMapping("/backtest/event-driven")
    public ResponseEntity<EventDrivenBacktestResponseDto> runEventDriven(@Valid @RequestBody EventDrivenBacktestRequestDto request) {
        EventDrivenBacktestResponseDto response = backtestApiService.runEventDrivenBacktest(request);
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/backtest/multi-symbol - 멀티 종목 백테스트
     */
    @PostMapping("/backtest/multi-symbol")
    public ResponseEntity<MultiSymbolBacktestResponseDto> runMultiSymbol(@Valid @RequestBody MultiSymbolBacktestRequestDto request) {
        MultiSymbolBacktestResponseDto response = backtestApiService.runMultiSymbolBacktest(request);
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/backtest/compare - 여러 전략 비교
     */
    @PostMapping("/backtest/compare")
    public ResponseEntity<BacktestCompareResponseDto> runCompare(@Valid @RequestBody BacktestCompareRequestDto request) {
        BacktestCompareResponseDto response = backtestApiService.runCompare(request);
        return ResponseEntity.ok(response);
    }

}
