package backtest.api.controller;

import backtest.api.dto.OptimizationRequestDto;
import backtest.api.dto.OptimizationResponseDto;
import backtest.api.service.OptimizationApiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class OptimizationController {

    private final OptimizationApiService service;

    public OptimizationController(OptimizationApiService service) {
        this.service = service;
    }

    @PostMapping("/optimization")
    public ResponseEntity<OptimizationResponseDto> run(@Valid @RequestBody OptimizationRequestDto request) {
        OptimizationResponseDto response = service.run(request);
        return ResponseEntity.ok(response);
    }
}
