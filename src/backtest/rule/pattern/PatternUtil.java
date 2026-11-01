package backtest.rule.pattern;

import backtest.engine.Bar;

import java.util.List;

/**
 * 차트 패턴 휴리스틱 구현에서 공통으로 사용하는 유틸리티.
 * <p>
 * 주의: 본 프로젝트의 패턴 규칙은 "정확한 정통 패턴 인식"이 아니라,
 * 백테스트에서 동작 가능한 단순 휴리스틱(피벗/구간 고저/간단한 평균) 기반으로 구현한다.
 */
public final class PatternUtil {
    private PatternUtil() {}

    /** 구간 [from, to] 의 최고가 */
    public static double highestHigh(List<Bar> bars, int from, int to) {
        double max = Double.NEGATIVE_INFINITY;
        for (int i = Math.max(0, from); i <= Math.min(bars.size() - 1, to); i++) {
            if (bars.get(i).high() > max) max = bars.get(i).high();
        }
        return max;
    }

    /** 구간 [from, to] 의 최저가 */
    public static double lowestLow(List<Bar> bars, int from, int to) {
        double min = Double.POSITIVE_INFINITY;
        for (int i = Math.max(0, from); i <= Math.min(bars.size() - 1, to); i++) {
            if (bars.get(i).low() < min) min = bars.get(i).low();
        }
        return min;
    }

    /** 봉 인덱스 i가 좌우 window 내 로컬 최저/피벗 저점인지 */
    public static boolean isPivotLow(List<Bar> bars, int i, int window) {
        double low = bars.get(i).low();
        for (int j = Math.max(0, i - window); j <= Math.min(bars.size() - 1, i + window); j++) {
            if (j == i) continue;
            if (bars.get(j).low() < low) return false;
        }
        return true;
    }

    /** 봉 인덱스 i가 좌우 window 내 로컬 최고/피벗 고점인지 */
    public static boolean isPivotHigh(List<Bar> bars, int i, int window) {
        double high = bars.get(i).high();
        for (int j = Math.max(0, i - window); j <= Math.min(bars.size() - 1, i + window); j++) {
            if (j == i) continue;
            if (bars.get(j).high() > high) return false;
        }
        return true;
    }

    /** 단순이동평균 종가 */
    public static double smaClose(List<Bar> bars, int endIdx, int period) {
        if (endIdx + 1 < period) return Double.NaN;
        double sum = 0;
        for (int i = endIdx - period + 1; i <= endIdx; i++) sum += bars.get(i).close();
        return sum / period;
    }
}

