package backtest.walkforward;

import backtest.engine.Bar;

import java.util.List;

/**
 * Walk-Forward 단일 구간.
 * 학습(인샘플) / 검증(아웃오브샘플) 인덱스 범위.
 */
public record WalkForwardPeriod(
        int periodIndex,
        int trainStartIndex,
        int trainEndIndex,
        int validationStartIndex,
        int validationEndIndex
) {
    public int trainBarCount() {
        return trainEndIndex - trainStartIndex + 1;
    }

    public int validationBarCount() {
        return validationEndIndex - validationStartIndex + 1;
    }

    public boolean isValid(int barCount) {
        return trainStartIndex >= 0 && trainEndIndex < barCount
                && validationStartIndex >= 0 && validationEndIndex < barCount
                && trainEndIndex < validationStartIndex;
    }

    public static WalkForwardPeriod of(int periodIndex, int trainStart, int trainEnd,
                                       int validationStart, int validationEnd) {
        return new WalkForwardPeriod(periodIndex, trainStart, trainEnd, validationStart, validationEnd);
    }
}
