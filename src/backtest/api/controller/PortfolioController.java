package backtest.api.controller;

import backtest.api.dto.PortfolioBacktestRequestDto;
import backtest.api.dto.PortfolioBacktestResponseDto;
import backtest.api.service.PortfolioApiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 포트폴리오 백테스트 REST API.
 */
@RestController
@RequestMapping("/api")
public class PortfolioController {

    private final PortfolioApiService portfolioApiService;

    public PortfolioController(PortfolioApiService portfolioApiService) {
        this.portfolioApiService = portfolioApiService;
    }

    /**
     * POST /api/portfolio/backtest - 포트폴리오 백테스트
     */
    @PostMapping("/portfolio/backtest")
    public ResponseEntity<PortfolioBacktestResponseDto> runBacktest(
            @Valid @RequestBody PortfolioBacktestRequestDto request) {
        PortfolioBacktestResponseDto response = portfolioApiService.runBacktest(request);
        return ResponseEntity.ok(response);
    }
}
