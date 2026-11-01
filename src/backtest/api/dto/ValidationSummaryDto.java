package backtest.api.dto;

import backtest.api.validation.ValidationResult;

import java.util.List;

/**
 * 검증 요약. 결과 응답에 포함.
 */
public record ValidationSummaryDto(
        boolean valid,
        int totalRows,
        int parsedRows,
        List<ValidationErrorDto> errors,
        String message
) {
    public record ValidationErrorDto(int line, int column, String code, String message) {
        public static ValidationErrorDto from(backtest.api.validation.ValidationError e) {
            return new ValidationErrorDto(e.line(), e.column(), e.code(), e.message());
        }
    }

    public static ValidationSummaryDto from(ValidationResult r) {
        List<ValidationErrorDto> errs = r.errors().stream()
                .map(ValidationErrorDto::from)
                .toList();
        return new ValidationSummaryDto(r.valid(), r.totalRows(), r.parsedRows(), errs, r.message());
    }
}
