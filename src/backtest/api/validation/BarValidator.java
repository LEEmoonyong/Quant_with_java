package backtest.api.validation;

import backtest.api.dto.BarDto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * BarDto 리스트 검증. OHLC 관계, 정렬, 음수 차단.
 */
public final class BarValidator {

    private BarValidator() {}

    public static ValidationResult validate(List<BarDto> bars) {
        List<ValidationError> errors = new ArrayList<>();
        if (bars == null || bars.isEmpty()) {
            errors.add(new ValidationError(0, -1, "EMPTY", "bars가 비어 있습니다."));
            return new ValidationResult(false, 0, 0, errors);
        }

        int parsedCount = 0;
        LocalDateTime prevTs = null;

        for (int i = 0; i < bars.size(); i++) {
            BarDto b = bars.get(i);
            int lineNum = i + 1;

            if (b.timestamp() == null) {
                errors.add(new ValidationError(lineNum, 0, "EMPTY_TIMESTAMP", "timestamp가 비어 있습니다."));
                continue;
            }

            double o = b.open();
            double h = b.high();
            double l = b.low();
            double c = b.close();

            if (o <= 0 || h <= 0 || l <= 0 || c <= 0) {
                errors.add(new ValidationError(lineNum, 1, "NEGATIVE_PRICE", "가격은 0보다 커야 합니다."));
                continue;
            }
            if (h < l) {
                errors.add(new ValidationError(lineNum, 2, "OHLC_INVALID", "high >= low 여야 합니다."));
                continue;
            }
            if (o < l || o > h || c < l || c > h) {
                errors.add(new ValidationError(lineNum, 1, "OHLC_RANGE", "open, close는 [low, high] 범위 내여야 합니다."));
                continue;
            }
            if (b.volume() < 0) {
                errors.add(new ValidationError(lineNum, 5, "NEGATIVE_VOLUME", "거래량은 0 이상이어야 합니다."));
                continue;
            }

            if (prevTs != null && b.timestamp().isBefore(prevTs)) {
                errors.add(new ValidationError(lineNum, 0, "NOT_SORTED", "timestamp는 오름차순 정렬되어야 합니다."));
                continue;
            }
            prevTs = b.timestamp();
            parsedCount++;
        }

        boolean valid = errors.isEmpty();
        String message = valid
                ? String.format("검증 통과: %d행", parsedCount)
                : String.format("검증 실패: %d건 오류, %d행 유효", errors.size(), parsedCount);
        return new ValidationResult(valid, bars.size(), parsedCount, errors, message);
    }
}
