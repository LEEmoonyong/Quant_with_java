package backtest.api.validation;

import backtest.api.dto.BarDto;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class BarValidatorTest {

    @Test
    void bars가_비어있으면_invalid여야한다() {
        // given
        List<BarDto> bars = List.of();

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).isNotEmpty();
        assertThat(r.errors().get(0).code()).isEqualTo("EMPTY");
    }

    @Test
    void 정상_OHLCV와_오름차순_timestamp면_valid여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        var t1 = t0.plusDays(1);
        List<BarDto> bars = List.of(
                new BarDto(t0, 10, 11, 9, 10, 100),
                new BarDto(t1, 10, 12, 10, 11, 0)
        );

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isTrue();
        assertThat(r.errors()).isEmpty();
        assertThat(r.parsedRows()).isEqualTo(2);
    }

    @Test
    void timestamp가_null이면_오류여야한다() {
        // given
        List<BarDto> bars = List.of(new BarDto(null, 10, 11, 9, 10, 100));

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("EMPTY_TIMESTAMP"));
    }

    @Test
    void 가격이_0이하면_오류여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        List<BarDto> bars = List.of(new BarDto(t0, 0, 1, 1, 1, 100));

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NEGATIVE_PRICE"));
    }

    @Test
    void high가_low보다_작으면_오류여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        List<BarDto> bars = List.of(new BarDto(t0, 10, 9, 10, 10, 100));

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("OHLC_INVALID"));
    }

    @Test
    void open_close가_low_high_범위를_벗어나면_오류여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        List<BarDto> bars = List.of(new BarDto(t0, 12, 11, 9, 10, 100));

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("OHLC_RANGE"));
    }

    @Test
    void 거래량이_음수면_오류여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        List<BarDto> bars = List.of(new BarDto(t0, 10, 11, 9, 10, -1));

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NEGATIVE_VOLUME"));
    }

    @Test
    void timestamp가_내림차순이면_오류여야한다() {
        // given
        var t0 = LocalDateTime.of(2024, 1, 1, 9, 0);
        var t1 = t0.plusDays(1);
        List<BarDto> bars = List.of(
                new BarDto(t1, 10, 11, 9, 10, 100),
                new BarDto(t0, 10, 11, 9, 10, 100)
        );

        // when
        ValidationResult r = BarValidator.validate(bars);

        // then
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e -> e.code().equals("NOT_SORTED"));
    }
}

