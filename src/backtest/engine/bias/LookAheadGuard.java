package backtest.engine.bias;

import backtest.engine.Bar;

import java.util.Collections;
import java.util.List;

/**
 * Look-Ahead Bias 방지. currentIndex 이후 bar 접근 차단.
 */
public final class LookAheadGuard {

    private LookAheadGuard() {
    }

    /**
     * currentIndex 이하(포함)의 bar만 반환. 미래 데이터 접근 불가.
     */
    public static List<Bar> visibleBars(List<Bar> bars, int currentIndex) {
        if (bars == null || bars.isEmpty()) return List.of();
        int to = Math.min(currentIndex + 1, bars.size());
        if (to <= 0) return List.of();
        return Collections.unmodifiableList(bars.subList(0, to));
    }

    /**
     * subBars(from, to) 호출 시 to > currentIndex+1 이면 예외.
     */
    public static void validateSubBars(int from, int to, int currentIndex, int barCount) {
        if (to > currentIndex + 1) {
            throw new IllegalArgumentException(
                    "Look-ahead 금지: toExclusive(%d) > currentIndex+1(%d). 미래 데이터 접근 불가."
                            .formatted(to, currentIndex + 1));
        }
        if (from < 0 || to > barCount || from > to) {
            throw new IllegalArgumentException("subBars 범위가 유효하지 않습니다: from=%d, to=%d".formatted(from, to));
        }
    }

    /**
     * 인덱스가 유효한지 검사.
     */
    public static void validateIndex(int index, int currentIndex) {
        if (index > currentIndex) {
            throw new IllegalArgumentException(
                    "Look-ahead 금지: index(%d) > currentIndex(%d)".formatted(index, currentIndex));
        }
    }
}
