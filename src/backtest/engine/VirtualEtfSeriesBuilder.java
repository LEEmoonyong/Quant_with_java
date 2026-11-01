package backtest.engine;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 구성 종목 봉 데이터로부터 동일가중 수익률 평균 방식의 Virtual ETF 봉 시계열 생성.
 * basePrice(100)에서 시작, 각 봉의 수익률 = 구성 종목 수익률의 평균.
 */
public final class VirtualEtfSeriesBuilder {

    private VirtualEtfSeriesBuilder() {}

    /**
     * 구성 종목별 봉 리스트와 정의로 synthetic ETF 봉 시계열 생성.
     *
     * @param barsByTicker ticker -> 해당 종목의 봉 리스트 (시간순)
     * @param constituents 사용할 종목 순서 (barsByTicker에 있는 것만 사용)
     * @param basePrice    시작 가격 (100)
     * @return 시간순 정렬된 synthetic 봉 리스트
     */
    public static List<Bar> build(Map<String, List<Bar>> barsByTicker,
                                 List<String> constituents,
                                 double basePrice) {
        if (constituents == null || constituents.isEmpty() || basePrice <= 0) {
            return List.of();
        }
        List<String> available = constituents.stream()
                .filter(t -> barsByTicker != null && barsByTicker.containsKey(t) && !barsByTicker.get(t).isEmpty())
                .toList();
        if (available.isEmpty()) return List.of();

        // union 타임스탬프:
        // - 모든 constituent가 동일 timestamps를 보장하지 않으면 기존 intersection 방식은 빈 합성 시계열이 된다.
        // - 여기서는 union 기반으로, 해당 시점에 prev/cur가 존재하는 constituent만 평균 수익률에 사용한다.
        Set<LocalDateTime> allTimes = new LinkedHashSet<>();
        Map<String, Map<LocalDateTime, Bar>> index = new HashMap<>();
        for (String t : available) {
            List<Bar> bars = barsByTicker.get(t);
            Map<LocalDateTime, Bar> m = new HashMap<>();
            for (Bar b : bars) {
                if (b == null || b.timestamp() == null) continue;
                allTimes.add(b.timestamp());
                m.put(b.timestamp(), b);
            }
            index.put(t, m);
        }
        if (allTimes.isEmpty()) return List.of();

        List<LocalDateTime> sortedTimes = allTimes.stream().sorted().toList();

        List<Bar> result = new ArrayList<>();
        double prevClose = basePrice;
        for (int i = 0; i < sortedTimes.size(); i++) {
            LocalDateTime ts = sortedTimes.get(i);
            if (i == 0) {
                result.add(new Bar(ts, basePrice, basePrice, basePrice, basePrice, 0));
                continue;
            }
            LocalDateTime prevTs = sortedTimes.get(i - 1);
            double avgReturn = 0;
            int count = 0;
            long volumeSum = 0;
            for (String t : available) {
                Map<LocalDateTime, Bar> m = index.get(t);
                Bar cur = m != null ? m.get(ts) : null;
                Bar prev = m != null ? m.get(prevTs) : null;
                if (cur != null && prev != null && prev.close() > 0) {
                    avgReturn += (cur.close() / prev.close() - 1.0);
                    count++;
                    volumeSum += cur.volume();
                }
            }
            // 해당 구간에서 수익률 계산 가능한 구성종목이 0개면,
            // flat bar(open=high=low=close)는 차트에서 수평 직선으로 렌더링되어
            // "실제 가격이 평탄한 구간"과 "데이터가 없는 구간"을 구분할 수 없으므로 봉을 추가하지 않고 건너뛴다.
            if (count == 0) {
                continue;
            }

            avgReturn /= count;
            double close = prevClose * (1.0 + avgReturn);
            double open = prevClose;
            double high = Math.max(open, close);
            double low = Math.min(open, close);
            result.add(new Bar(ts, open, high, low, close, volumeSum));
            prevClose = close;
        }
        return result;
    }
}
