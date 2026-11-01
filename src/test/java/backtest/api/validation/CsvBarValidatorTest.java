package backtest.api.validation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class CsvBarValidatorTest {

    @Test
    void 입력이_비어있으면_invalid여야한다() {
        // given
        List<String> lines = List.of();

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("EMPTY"));
    }

    @Test
    void 헤더만_있으면_invalid여야한다() {
        // given
        List<String> lines = List.of("timestamp,open,high,low,close,volume");

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NO_DATA"));
    }

    @Test
    void 정상_csv는_valid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                "2024-01-01T09:00,10,11,9,10,100",
                "2024-01-02T09:00,10,12,10,11,0"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isTrue();
        assertThat(r.parsedRows()).isEqualTo(2);
        assertThat(r.errors()).isEmpty();
    }

    @Test
    void 컬럼수가_부족하면_invalid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                "2024-01-01T09:00,10,11,9,10"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("COLUMN_COUNT"));
    }

    @Test
    void 숫자파싱이_실패하면_invalid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                "2024-01-01T09:00,10,XX,9,10,100"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("INVALID_NUMBER"));
    }

    @Test
    void 가격이_0이하면_invalid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                "2024-01-01T09:00,0,1,1,1,100"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NEGATIVE_PRICE"));
    }

    @Test
    void 타임스탬프가_비어있으면_invalid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                ",10,11,9,10,100"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("EMPTY_TIMESTAMP"));
    }

    @Test
    void 오름차순정렬이_아니면_invalid여야한다() {
        // given
        List<String> lines = List.of(
                "timestamp,open,high,low,close,volume",
                "2024-01-02T09:00,10,11,9,10,100",
                "2024-01-01T09:00,10,11,9,10,100"
        );

        // when
        ValidationResult r = CsvBarValidator.validate(lines);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NOT_SORTED"));
    }
}

