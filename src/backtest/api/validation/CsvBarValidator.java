package backtest.api.validation;

import java.util.ArrayList;
import java.util.List;

/**
 * CSV OHLCV 데이터 검증기.
 * Parser와 분리하여 검증 실패 시 상세 에러 반환.
 */
public final class CsvBarValidator {

    private CsvBarValidator() {}

    /**
     * @param lines CSV 라인 (헤더 포함 가능)
     * @return 검증 결과. valid==false 이면 errors에 상세 목록
     */
    public static ValidationResult validate(List<String> lines) {
        List<ValidationError> errors = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            errors.add(new ValidationError(0, -1, "EMPTY", "입력 데이터가 비어 있습니다."));
            return new ValidationResult(false, 0, 0, errors);
        }

        int startRow = 0;
        String first = lines.get(0).trim().toLowerCase();
        if (first.contains("timestamp") || first.contains("date") || first.contains("open")) {
            startRow = 1;
        }

        if (startRow >= lines.size()) {
            errors.add(new ValidationError(0, -1, "NO_DATA", "헤더만 있고 데이터 행이 없습니다."));
            return new ValidationResult(false, lines.size(), 0, errors);
        }

        int parsedCount = 0;
        String prevTimestamp = null;

        for (int i = startRow; i < lines.size(); i++) {
            int lineNum = i + 1;
            String line = lines.get(i).trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split(",", -1);
            if (parts.length < 6) {
                errors.add(new ValidationError(lineNum, -1, "COLUMN_COUNT",
                        "필수 컬럼 6개(timestamp,open,high,low,close,volume) 필요. 현재 " + parts.length + "개"));
                continue;
            }

            // timestamp
            String ts = parts[0].trim();
            if (ts.isEmpty()) {
                errors.add(new ValidationError(lineNum, 0, "EMPTY_TIMESTAMP", "timestamp가 비어 있습니다."));
                continue;
            }

            // OHLC
            Double open = parseDouble(parts[1]);
            Double high = parseDouble(parts[2]);
            Double low = parseDouble(parts[3]);
            Double close = parseDouble(parts[4]);

            if (open == null || high == null || low == null || close == null) {
                errors.add(new ValidationError(lineNum, 1, "INVALID_NUMBER", "OHLC는 숫자여야 합니다."));
                continue;
            }
            if (open <= 0 || high <= 0 || low <= 0 || close <= 0) {
                errors.add(new ValidationError(lineNum, 1, "NEGATIVE_PRICE", "가격은 0보다 커야 합니다."));
                continue;
            }
            if (high < low) {
                errors.add(new ValidationError(lineNum, 2, "OHLC_INVALID", "high >= low 여야 합니다."));
                continue;
            }
            if (open < low || open > high || close < low || close > high) {
                errors.add(new ValidationError(lineNum, 1, "OHLC_RANGE", "open, close는 [low, high] 범위 내여야 합니다."));
                continue;
            }

            // volume
            long vol = parseLong(parts[5]);
            if (vol < 0) {
                errors.add(new ValidationError(lineNum, 5, "NEGATIVE_VOLUME", "거래량은 0 이상이어야 합니다."));
                continue;
            }

            // 정렬 체크
            if (prevTimestamp != null && ts.compareTo(prevTimestamp) < 0) {
                errors.add(new ValidationError(lineNum, 0, "NOT_SORTED", "timestamp는 오름차순 정렬되어야 합니다. 이전: " + prevTimestamp));
                continue;
            }
            prevTimestamp = ts;

            parsedCount++;
        }

        boolean valid = errors.isEmpty();
        String message = valid
                ? String.format("검증 통과: %d행 파싱됨", parsedCount)
                : String.format("검증 실패: %d건 오류, %d행 파싱됨", errors.size(), parsedCount);
        return new ValidationResult(valid, lines.size(), parsedCount, errors, message);
    }

    private static Double parseDouble(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long parseLong(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
