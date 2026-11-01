package backtest.walkforward;

import java.util.ArrayList;
import java.util.List;

/**
 * Walk-Forward 설정.
 * Rolling / Expanding 윈도우, 학습·검증·스텝 크기.
 */
public record WalkForwardConfig(
        WindowType windowType,
        int trainSize,
        int validationSize,
        int stepSize
) {
    public WalkForwardConfig {
        if (trainSize < 2 || validationSize < 1 || stepSize < 1) {
            throw new IllegalArgumentException("trainSize>=2, validationSize>=1, stepSize>=1");
        }
    }

    public enum WindowType {
        /** 고정 크기 학습 창이 시점을 따라 이동 */
        ROLLING,
        /** 학습 창이 점점 커지고, 검증 구간만 이동 */
        EXPANDING
    }

    /**
     * 전체 데이터 bar 개수로 구간 목록 생성.
     */
    public List<WalkForwardPeriod> buildPeriods(int barCount) {
        List<WalkForwardPeriod> periods = new ArrayList<>();
        int periodIndex = 0;

        if (windowType == WindowType.ROLLING) {
            int trainStart = 0;
            while (trainStart + trainSize + validationSize <= barCount) {
                int trainEnd = trainStart + trainSize - 1;
                int valStart = trainEnd + 1;
                int valEnd = valStart + validationSize - 1;
                if (valEnd >= barCount) break;
                periods.add(WalkForwardPeriod.of(periodIndex++, trainStart, trainEnd, valStart, valEnd));
                trainStart += stepSize;
            }
        } else {
            int trainEnd = trainSize - 1;
            int valStart = trainEnd + 1;
            while (valStart + validationSize <= barCount) {
                int valEnd = valStart + validationSize - 1;
                periods.add(WalkForwardPeriod.of(periodIndex++, 0, trainEnd, valStart, valEnd));
                trainEnd += stepSize;
                valStart = trainEnd + 1;
            }
        }
        return periods;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private WindowType windowType = WindowType.ROLLING;
        private int trainSize = 252;
        private int validationSize = 63;
        private int stepSize = 63;

        public Builder windowType(WindowType type) {
            this.windowType = type;
            return this;
        }

        public Builder rolling() {
            this.windowType = WindowType.ROLLING;
            return this;
        }

        public Builder expanding() {
            this.windowType = WindowType.EXPANDING;
            return this;
        }

        public Builder trainSize(int size) {
            this.trainSize = size;
            return this;
        }

        public Builder validationSize(int size) {
            this.validationSize = size;
            return this;
        }

        public Builder stepSize(int size) {
            this.stepSize = size;
            return this;
        }

        public WalkForwardConfig build() {
            return new WalkForwardConfig(windowType, trainSize, validationSize, stepSize);
        }
    }
}
