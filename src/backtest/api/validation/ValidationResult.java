package backtest.api.validation;

import java.util.List;

/**
 * CSV/데이터 검증 결과.
 */
public record ValidationResult(
        boolean valid,
        int totalRows,
        int parsedRows,
        List<ValidationError> errors,
        String message
) {
    public ValidationResult(boolean valid, int totalRows, int parsedRows, List<ValidationError> errors) {
        this(valid, totalRows, parsedRows,
                errors != null ? List.copyOf(errors) : List.of(),
                valid ? "검증 통과" : "검증 실패: " + (errors != null ? errors.size() : 0) + "건 오류");
    }

    public ValidationResult {
        errors = errors != null ? List.copyOf(errors) : List.of();
    }
}
