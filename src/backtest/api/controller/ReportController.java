package backtest.api.controller;

import backtest.api.dto.BarDto;
import backtest.api.dto.BacktestResponseDto;
import backtest.api.service.ReportApiService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReportController {

    private final ReportApiService service;

    public ReportController(ReportApiService service) {
        this.service = service;
    }

    @PostMapping("/report")
    public ResponseEntity<String> generate(@RequestBody ReportRequest request) {
        String report = service.generateReport(request.result(), request.bars());
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(report);
    }

    public record ReportRequest(BacktestResponseDto result, List<BarDto> bars) {}
}
