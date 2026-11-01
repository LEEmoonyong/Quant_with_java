package backtest.api.validation;

/**
 * 검증 오류 상세. "몇 번째 줄, 어떤 컬럼, 어떤 코드, 메시지"
 */
public record ValidationError(
        int line,
        int column,
        String code,
        String message
) {}
