package backtest.api.controller;

import backtest.api.dto.ValidationSummaryDto;
import backtest.api.validation.CsvBarValidator;
import backtest.api.validation.ValidationResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * CSV OHLCV 데이터 검증 API.
 */
@RestController
@RequestMapping("/api/bars")
public class BarValidationController {

    /**
     * POST /api/bars/validate - CSV 문자열 검증
     * @param body {"csv": "timestamp,open,high,low,close,volume\n2024-01-01,100,..."}
     */
    @PostMapping("/validate")
    public ResponseEntity<ValidationSummaryDto> validateCsv(@RequestBody(required = false) CsvValidateRequest body) {
        String csv = body != null && body.csv() != null ? body.csv() : "";
        List<String> lines = csv.isEmpty() ? List.of() : List.of(csv.split("\r?\n"));
        ValidationResult result = CsvBarValidator.validate(lines);
        return ResponseEntity.ok(ValidationSummaryDto.from(result));
    }

    public record CsvValidateRequest(String csv) {}
}
