package backtest.service;

import backtest.engine.Bar;
import backtest.engine.data.Resampler;
import backtest.engine.data.Timeframe;
import backtest.service.data.CandlePriceMode;
import backtest.service.data.MarketDataProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 시장 데이터 로드 서비스. Single source of truth for market data.
 * 백테스트 엔진, 차트, 지표가 모두 동일한 bars를 사용하도록 보장.
 */
@Service
public class MarketDataService {

    private static final Logger log = LoggerFactory.getLogger(MarketDataService.class);

    public static final int MAX_BARS = 50_000;

    private final List<MarketDataProvider> providers;

    /**
     * 합성(SYNTHETIC) 데이터 폴백 허용 여부.
     * false(권장): 외부 API가 빈 결과를 반환하면 SampleProvider로 폴백하지 않고 빈 결과 그대로 반환.
     *              → 미상장/데이터 없음 종목이 합성 데이터로 채워지는 것을 방지.
     * true:       기존 동작 호환. 외부 API 실패 시 SampleProvider(합성 데이터)로 폴백.
     */
    @Value("${market.data.allow-synthetic-fallback:false}")
    private boolean allowSyntheticFallback;

    /** 캐시 TTL (default 30분). 같은 ticker+tf+date 조회를 빠르게 재사용. */
    @Value("${market.data.cache-ttl-minutes:30}")
    private long cacheTtlMinutes;

    private final ConcurrentMap<String, CachedLoad> cache = new ConcurrentHashMap<>();

    private record CachedLoad(LoadResult result, Instant expiresAt) {
        boolean valid() {
            return expiresAt != null && Instant.now().isBefore(expiresAt);
        }
    }

    public MarketDataService(List<MarketDataProvider> providers) {
        this.providers = new ArrayList<>(providers);
        // priority() 오름차순: 낮은 숫자(실시간 API=10)가 SampleProvider(900)보다 먼저 시도됨
        this.providers.sort(Comparator.comparingInt(MarketDataProvider::priority)
                .thenComparing(MarketDataProvider::id));
        log.info("[MarketData] 등록된 Provider(우선순위 순): {}",
                this.providers.stream().map(p -> p.id() + "(p=" + p.priority() + ")").toList());
    }

    /** 외부(non-synthetic) provider가 1개 이상 등록되어 있는지 */
    private boolean hasNonSyntheticProvider() {
        return providers.stream().anyMatch(p -> p.priceMode() != CandlePriceMode.SYNTHETIC);
    }

    /**
     * symbol + timeframe + startDate + endDate 기준으로 bars 로드.
     * endDate: inclusive (해당 거래일/세션 마지막 봉까지 포함).
     * Provider가 직접 지원하지 않으면 하위 TF 로드 후 resample.
     */
    public LoadResult load(String symbol, Timeframe targetTf, LocalDate start, LocalDate end) {
        if (symbol == null || symbol.isBlank() || targetTf == null || start == null || end == null) {
            return new LoadResult(List.of(), null, false, null, null, null, CandlePriceMode.RAW);
        }
        if (start.isAfter(end)) {
            return new LoadResult(List.of(), null, false, null, null, null, CandlePriceMode.RAW);
        }

        // 캐시 hit 우선 반환 (constituent 검증 시 같은 종목 반복 호출 방지)
        String cacheKey = cacheKey(symbol, targetTf, start, end);
        CachedLoad hit = cache.get(cacheKey);
        if (hit != null) {
            if (hit.valid()) {
                return hit.result();
            }
            cache.remove(cacheKey);
        }

        boolean externalExists = hasNonSyntheticProvider();
        boolean blockSyntheticFallback = !allowSyntheticFallback && externalExists;

        for (MarketDataProvider p : providers) {
            // 외부 API가 등록되어 있고 폴백이 비활성이면, SYNTHETIC provider 스킵
            if (blockSyntheticFallback && p.priceMode() == CandlePriceMode.SYNTHETIC) {
                continue;
            }
            if (p.supports(symbol, targetTf)) {
                List<Bar> bars = p.load(symbol, targetTf, start, end);
                if (bars != null && !bars.isEmpty()) {
                    if (p.priceMode() == CandlePriceMode.SYNTHETIC) {
                        log.warn("[MarketData] 합성 데이터 사용 중 (provider={}, symbol={}). market.data.allow-synthetic-fallback=false 권장.", p.id(), symbol);
                    }
                    if (bars.size() >= MAX_BARS) {
                        bars = bars.subList(0, MAX_BARS);
                    }
                    LoadResult r = buildResult(bars, p.id(), false, null, p.priceMode());
                    putCache(cacheKey, r);
                    return r;
                }
            }
        }

        Timeframe lower = findResampleSource(targetTf);
        if (lower != null) {
            for (MarketDataProvider p : providers) {
                if (blockSyntheticFallback && p.priceMode() == CandlePriceMode.SYNTHETIC) {
                    continue;
                }
                if (p.supports(symbol, lower)) {
                    List<Bar> raw = p.load(symbol, lower, start, end);
                    if (raw != null && !raw.isEmpty()) {
                        if (p.priceMode() == CandlePriceMode.SYNTHETIC) {
                            log.warn("[MarketData] 합성 데이터로 리샘플링 (provider={}, symbol={}). market.data.allow-synthetic-fallback=false 권장.", p.id(), symbol);
                        }
                        List<Bar> resampled = Resampler.resample(raw, targetTf);
                        if (resampled.size() >= MAX_BARS) {
                            resampled = resampled.subList(0, MAX_BARS);
                        }
                        LoadResult r = buildResult(resampled, p.id(), true, lower.name(), p.priceMode());
                        putCache(cacheKey, r);
                        return r;
                    }
                }
            }
        }

        // 빈 결과도 캐시 (짧게만): 동일 종목 반복 검사 방지
        LoadResult empty = new LoadResult(List.of(), null, false, null, null, null, CandlePriceMode.RAW);
        putCache(cacheKey, empty);
        return empty;
    }

    private static String cacheKey(String symbol, Timeframe tf, LocalDate start, LocalDate end) {
        return symbol.trim().toUpperCase() + "|" + tf.name() + "|" + start + "|" + end;
    }

    private void putCache(String key, LoadResult r) {
        if (cacheTtlMinutes <= 0) return;
        cache.put(key, new CachedLoad(r, Instant.now().plus(Duration.ofMinutes(cacheTtlMinutes))));
    }

    /** 캐시 강제 무효화 (테스트/설정 변경 시 사용) */
    public void clearCache() {
        cache.clear();
    }

    private static LoadResult buildResult(List<Bar> bars, String dataSource,
                                          boolean resampled, String resampledFromTf,
                                          CandlePriceMode priceMode) {
        LocalDateTime first = bars.get(0).timestamp();
        LocalDateTime last = bars.get(bars.size() - 1).timestamp();
        return new LoadResult(bars, dataSource, resampled, resampledFromTf, first, last, priceMode);
    }

    private Timeframe findResampleSource(Timeframe target) {
        Timeframe[] order = { Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.H1, Timeframe.D1 };
        for (Timeframe t : order) {
            if (target.canResampleFrom(t)) {
                return t;
            }
        }
        return null;
    }

    public record LoadResult(
            List<Bar> bars,
            String dataSource,
            boolean resampled,
            String resampledFromTf,
            LocalDateTime actualFirstTs,
            LocalDateTime actualLastTs,
            CandlePriceMode priceMode
    ) {
        public LoadResult(List<Bar> bars, String dataSource, boolean resampled, String resampledFromTf) {
            this(bars, dataSource, resampled, resampledFromTf, null, null, CandlePriceMode.RAW);
        }
    }
}
