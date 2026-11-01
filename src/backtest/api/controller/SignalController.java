package backtest.api.controller;

import backtest.api.dto.SignalDefinition;
import backtest.api.dto.SignalRequestDto;
import backtest.api.dto.SignalScanRequestDto;
import backtest.api.dto.SignalScanResultDto;
import backtest.api.service.SignalScanService;
import backtest.api.service.SignalService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 시그널 CRUD + 스캔 API.
 */
@RestController
@RequestMapping("/api/signals")
public class SignalController {

    private final SignalService signalService;
    private final SignalScanService signalScanService;

    public SignalController(SignalService signalService, SignalScanService signalScanService) {
        this.signalService = signalService;
        this.signalScanService = signalScanService;
    }

    @GetMapping
    public ResponseEntity<List<SignalDefinition>> list() {
        return ResponseEntity.ok(signalService.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SignalDefinition> get(@PathVariable String id) {
        return signalService.getById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<SignalDefinition> create(@Valid @RequestBody SignalRequestDto request) {
        return ResponseEntity.ok(signalService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SignalDefinition> update(@PathVariable String id,
                                                   @Valid @RequestBody SignalRequestDto request) {
        return ResponseEntity.ok(signalService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        signalService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/scan")
    public ResponseEntity<SignalScanResultDto> scan(@RequestBody SignalScanRequestDto request) {
        return ResponseEntity.ok(signalScanService.scan(request));
    }
}
