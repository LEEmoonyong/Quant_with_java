package backtest.engine.indicator;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 지표 결과 캐시.
 * 멀티스레드 안전, 종목/기간별 캐시, 전략 간 공통 지표 재사용.
 * double[] 또는 compound 결과(MacdResult, BbResult) 저장.
 */
@SuppressWarnings("unchecked")
public final class IndicatorCache {

    private final ConcurrentHashMap<IndicatorKey, Object> cache;
    private final int maxEntries;

    public IndicatorCache() {
        this(-1);
    }

    /**
     * @param maxEntries 최대 엔트리 수. -1이면 무제한.
     */
    public IndicatorCache(int maxEntries) {
        this.cache = new ConcurrentHashMap<>();
        this.maxEntries = maxEntries;
    }

    public double[] getOrComputeSeries(IndicatorKey key, Supplier<double[]> compute) {
        Object existing = cache.get(key);
        if (existing instanceof double[] arr) {
            return arr;
        }
        return (double[]) cache.computeIfAbsent(key, k -> {
            double[] value = compute.get();
            evictIfNeeded();
            return value;
        });
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrCompute(IndicatorKey key, Supplier<T> compute) {
        return (T) cache.computeIfAbsent(key, k -> {
            T value = compute.get();
            evictIfNeeded();
            return value;
        });
    }

    private void evictIfNeeded() {
        if (maxEntries > 0 && cache.size() > maxEntries) {
            cache.keySet().stream().findFirst().ifPresent(cache::remove);
        }
    }

    public int size() {
        return cache.size();
    }

    public void clear() {
        cache.clear();
    }
}
