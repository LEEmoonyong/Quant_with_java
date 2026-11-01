package backtest.api.controller;

import backtest.api.dto.WalkForwardRequestDto;
import backtest.api.dto.WalkForwardResponseDto;
import backtest.api.service.WalkForwardApiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class WalkForwardController {

    private final WalkForwardApiService service;

    public WalkForwardController(WalkForwardApiService service) {
        this.service = service;
    }

    @PostMapping("/walkforward")
    public ResponseEntity<WalkForwardResponseDto> run(@Valid @RequestBody WalkForwardRequestDto request) {
        WalkForwardResponseDto response = service.run(request);
        return ResponseEntity.ok(response);
    }
}
