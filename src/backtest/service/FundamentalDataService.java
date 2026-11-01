package backtest.service;

import backtest.engine.data.FundamentalSeries;
import backtest.engine.data.ValuationLookup;
import backtest.service.data.fmp.FmpFundamentalsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 재무(기업가치) 데이터 조회 + 캐시.
 *
 * Financial Modeling Prep(FMP) income-statement에서 EPS를 받아 TTM으로 환산해
 * {@link ValuationLookup}을 만든다. PER 등은 상위 계층에서 이 EPS와 당일 종가로 계산한다.
 *
 * TTM 산출 규칙은 {@link #toTtm}에 적어 두었다. 요약하면 <b>분기 4개의 합</b>이 원칙이고,
 * 분기가 모자란 과거 구간은 <b>연간 EPS를 그대로</b> 쓴다(연간 EPS가 곧 그 해의 TTM이므로).
 *
 * 한계:
 * - 무료 플랜은 요청당 최대 5개까지만 제공한다 (분기 기준 약 1년 남짓).
 * - 분기가 4개 모이는 시점부터 분기 합을 쓰므로, 그 앞은 연간 폴백 구간이다.
 * - 일부 종목은 구독 등급 제한(HTTP 402)으로 데이터를 아예 받을 수 없다(예: DELL) — 이 경우
 *   기업가치 조건은 항상 미충족(null) 처리된다.
 */
@Service
public class FundamentalDataService {

    private static final Logger log = LoggerFactory.getLogger(FundamentalDataService.class);

    private final FmpFundamentalsClient client;
    private final long cacheTtlMillis;

    private record CacheEntry(ValuationLookup lookup, long fetchedAt) {}

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    // 생성자가 둘이라 어느 쪽으로 주입할지 Spring 에 명시해야 한다.
    // 없으면 기본 생성자를 찾다가 앱이 뜨지 않는다.
    @Autowired
    public FundamentalDataService(
            @Value("${market.data.cache-ttl-minutes:30}") long cacheTtlMinutes,
            @Value("${fmp.api-key:}") String fmpApiKey) {
        this.client = new FmpFundamentalsClient(null, null, fmpApiKey);
        this.cacheTtlMillis = Math.max(1, cacheTtlMinutes) * 60_000L;
        if (fmpApiKey == null || fmpApiKey.isBlank()) {
            log.warn("[Fundamentals] fmp.api-key(FMP_API_KEY)가 설정되지 않았습니다. 기업가치 조건은 항상 미충족 처리됩니다.");
        }
    }

    /**
     * 클라이언트를 직접 주입한다. 테스트에서 네트워크를 타지 않기 위한 것 —
     * FMP 무료 플랜은 호출 수가 빠듯해서 테스트가 실제 호출을 하면 안 된다.
     */
    FundamentalDataService(FmpFundamentalsClient client, long cacheTtlMinutes) {
        this.client = client;
        this.cacheTtlMillis = Math.max(1, cacheTtlMinutes) * 60_000L;
    }

    /**
     * 종목의 기업가치 조회기를 반환한다. 실패 시 비어 있는 lookup(모든 지표 null).
     */
    public ValuationLookup lookupFor(String symbol, LocalDate start, LocalDate end) {
        if (symbol == null || symbol.isBlank()) return ValuationLookup.empty();
        String key = symbol.trim().toUpperCase();

        CacheEntry cached = cache.get(key);
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt() < cacheTtlMillis) {
            return cached.lookup();
        }

        ValuationLookup lookup = fetch(key);
        cache.put(key, new CacheEntry(lookup, System.currentTimeMillis()));
        return lookup;
    }

    private ValuationLookup fetch(String symbol) {
        FmpFundamentalsClient.EpsHistory history = client.fetchEpsHistory(symbol);

        List<FundamentalSeries.Point> points = toTtm(history);
        if (points.isEmpty()) {
            log.warn("[Fundamentals] EPS 데이터를 가져오지 못했습니다 (symbol={}). 기업가치 조건은 성립하지 않습니다.", symbol);
            return ValuationLookup.empty();
        }
        log.info("[Fundamentals] {} EPS(TTM) {}건 확보 ({} ~ {})", symbol, points.size(),
                points.get(0).asOfDate(), points.get(points.size() - 1).asOfDate());

        Map<String, FundamentalSeries> series = new HashMap<>();
        series.put("DilutedEPS", FundamentalSeries.of(points));
        return ValuationLookup.of(series);
    }

    /**
     * EPS(TTM) 시계열을 만든다.
     *
     * <p>관측 시점은 분기 날짜와 연간 날짜의 합집합이고, 각 시점마다 이렇게 정한다.
     * <ol>
     *   <li>그 시점까지 분기가 4개 이상이면 → <b>최근 4개의 합</b></li>
     *   <li>아니면 → 그 시점 이하의 가장 최근 <b>연간 EPS를 그대로</b></li>
     *   <li>둘 다 없으면 → 그 시점은 값 없음 (건너뛴다)</li>
     * </ol>
     *
     * <p>연간 EPS를 그대로 쓰는 이유는 <b>연간 EPS 자체가 이미 그 회계연도의 TTM</b>이기
     * 때문이다. 4개를 더하면 4년치가 되어 실제의 4배가 나온다.
     *
     * <p>분기가 3개뿐인데 그것만 더해서 TTM이라고 하지 않는 이유는, 그러면 TTM이 작게
     * 나오고 PER(=주가/TTM)이 크게 나와 멀쩡한 종목이 "고평가"로 잘못 읽히기 때문이다.
     * 반대로 값을 크게 만들면 고평가 구간이 "저평가"로 읽힌다. 어느 쪽이든 없는 값을
     * 지어내는 것이라, 계산할 수 없으면 값 없음으로 두는 것이 맞다.
     *
     * <p>회계연도 말처럼 같은 날짜에 분기와 연간이 모두 있는 경우(AAPL 2025-09-27:
     * 분기 Q4 1.85, 연간 FY 7.46)도 위 규칙으로 자연히 풀린다. 분기가 4개 안 모였으면
     * 연간 7.46을 쓰므로, 그 시점 TTM이 분기 하나(1.85)로 떨어지지 않는다.
     *
     * <p>package-private인 것은 테스트에서 직접 부르기 위해서다.
     */
    static List<FundamentalSeries.Point> toTtm(FmpFundamentalsClient.EpsHistory history) {
        if (history == null || history.isEmpty()) return List.of();

        List<FmpFundamentalsClient.EpsPoint> quarterly = history.quarterly();
        List<FmpFundamentalsClient.EpsPoint> annual = history.annual();

        TreeSet<LocalDate> observationDates = new TreeSet<>();
        quarterly.forEach(p -> observationDates.add(p.asOfDate()));
        annual.forEach(p -> observationDates.add(p.asOfDate()));

        List<FundamentalSeries.Point> out = new ArrayList<>();
        for (LocalDate date : observationDates) {
            Double ttm = ttmAsOf(quarterly, annual, date);
            if (ttm != null) out.add(new FundamentalSeries.Point(date, ttm));
        }
        return out;
    }

    /** 해당 시점의 TTM. 분기 4개 합이 우선, 없으면 연간 폴백, 그것도 없으면 null. */
    private static Double ttmAsOf(List<FmpFundamentalsClient.EpsPoint> quarterly,
                                  List<FmpFundamentalsClient.EpsPoint> annual,
                                  LocalDate date) {
        int lastQuarter = lastIndexUpTo(quarterly, date);
        if (lastQuarter >= 3) {
            double ttm = 0;
            for (int i = lastQuarter - 3; i <= lastQuarter; i++) {
                ttm += quarterly.get(i).eps();
            }
            return ttm;
        }
        int lastAnnual = lastIndexUpTo(annual, date);
        return lastAnnual >= 0 ? annual.get(lastAnnual).eps() : null;
    }

    /** asOfDate가 date 이하인 마지막 원소의 인덱스. 없으면 -1. (목록은 날짜 오름차순) */
    private static int lastIndexUpTo(List<FmpFundamentalsClient.EpsPoint> points, LocalDate date) {
        int idx = -1;
        for (int i = 0; i < points.size(); i++) {
            if (points.get(i).asOfDate().isAfter(date)) break;
            idx = i;
        }
        return idx;
    }
}
