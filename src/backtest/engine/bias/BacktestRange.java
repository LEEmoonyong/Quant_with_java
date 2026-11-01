package backtest.engine.bias;

import java.time.LocalDateTime;
import java.util.List;

import backtest.engine.Bar;

/**
 * 백테스트 데이터 구간. Train/Test 분할, Data Snooping 방지.
 */
public record BacktestRange(
        int startIndex,
        int endIndex,
        Integer trainEndIndex
) {
    public BacktestRange {
        if (startIndex < 0 || endIndex < startIndex) {
            throw new IllegalArgumentException("잘못된 구간입니다.");
        }
        if (trainEndIndex != null && (trainEndIndex < startIndex || trainEndIndex > endIndex)) {
            throw new IllegalArgumentException("trainEndIndex가 구간 범위를 벗어납니다.");
        }
    }

    /**
     * 전체 구간 사용 (train/test 분할 없음).
     */
    public static BacktestRange full(int barCount) {
        return new BacktestRange(0, Math.max(0, barCount - 1), null);
    }

    /**
     * 전체 구간 + train 비율로 test 시작 인덱스 지정.
     */
    public static BacktestRange withTrainRatio(int barCount, double trainRatio) {
        if (barCount < 2) return full(barCount);
        int end = barCount - 1;
        int trainEnd = (int) Math.round((barCount - 1) * Math.max(0, Math.min(1, trainRatio)));
        return new BacktestRange(0, end, trainEnd);
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean hasTestRange() {
        return trainEndIndex != null && trainEndIndex < endIndex;
    }

    public int testStartIndex() {
        return trainEndIndex != null ? trainEndIndex + 1 : startIndex;
    }

    public int testBarCount() {
        return hasTestRange() ? endIndex - trainEndIndex : 0;
    }

    public int trainBarCount() {
        return trainEndIndex != null ? trainEndIndex - startIndex + 1 : (endIndex - startIndex + 1);
    }

    public static BacktestRange fromDates(List<Bar> bars, LocalDateTime startDate,
                                         LocalDateTime endDate, LocalDateTime trainEndDate) {
        int start = findIndex(bars, startDate, true);
        int end = findIndex(bars, endDate, false);
        Integer trainEnd = trainEndDate != null ? findIndex(bars, trainEndDate, false) : null;
        return new BacktestRange(Math.max(0, start), Math.min(bars.size() - 1, end), trainEnd);
    }

    private static int findIndex(List<Bar> bars, LocalDateTime target, boolean allowAfter) {
        for (int i = 0; i < bars.size(); i++) {
            if (!bars.get(i).timestamp().isBefore(target)) return i;
        }
        return allowAfter ? bars.size() : bars.size() - 1;
    }

    public static class Builder {
        private int startIndex = 0;
        private int endIndex;
        private Integer trainEndIndex;

        public Builder startIndex(int startIndex) {
            this.startIndex = startIndex;
            return this;
        }

        public Builder endIndex(int endIndex) {
            this.endIndex = endIndex;
            return this;
        }

        public Builder trainEndIndex(int trainEndIndex) {
            this.trainEndIndex = trainEndIndex;
            return this;
        }

        public Builder trainRatio(double ratio) {
            int len = endIndex - startIndex + 1;
            this.trainEndIndex = startIndex + (int) Math.round(len * Math.max(0, Math.min(1, ratio)));
            return this;
        }

        public BacktestRange build() {
            return new BacktestRange(startIndex, endIndex, trainEndIndex);
        }
    }
}
