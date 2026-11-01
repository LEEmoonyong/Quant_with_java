package backtest.service.data.fmp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Financial Modeling Prep(FMP) income-statement 클라이언트.
 * EPS 시계열 조회에 사용한다 (PER 계산은 상위 계층에서 주가와 결합해 수행).
 *
 * 한계: 무료 플랜은 요청당 limit이 최대 5개로 제한된다.
 * 일부 종목은 구독 등급 제한(HTTP 402)으로 데이터를 받을 수 없다(응답 없이 빈 목록 반환).
 *
 * @see <a href="https://site.financialmodelingprep.com/developer/docs">FMP API Docs</a>
 */
public class FmpFundamentalsClient {

    private static final Logger log = LoggerFactory.getLogger(FmpFundamentalsClient.class);

    private static final String BASE_URL = "https://financialmodelingprep.com/stable/income-statement";
    private static final int MAX_LIMIT = 5;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public FmpFundamentalsClient(RestTemplate restTemplate, ObjectMapper objectMapper, String apiKey) {
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.apiKey = apiKey;
    }

    /** 보고 시점(asOfDate)과 EPS(희석) 한 쌍. */
    public record EpsPoint(LocalDate asOfDate, double eps) {}

    /**
     * 분기 EPS와 연간 EPS. <b>절대 한 목록으로 합치지 않는다.</b>
     *
     * <p>둘은 단위가 다르다. 분기 EPS는 3개월치라 TTM을 만들려면 4개를 더해야 하지만,
     * 연간 EPS는 그 자체가 이미 1년치(=TTM)라 더하면 안 된다. 예전에는 이 둘을 날짜순
     * 한 목록으로 합쳐서 돌려줬고, 받는 쪽이 전부 분기인 줄 알고 연속 4개를 더해
     * "연간 4개의 합"(AAPL 기준 23.93 = 실제의 4배) 같은 값을 TTM이라고 내놨다.
     * 타입으로 갈라 두면 그 실수를 되풀이할 수 없다.
     *
     * <p>두 목록 모두 asOfDate 오름차순이다.
     */
    public record EpsHistory(List<EpsPoint> quarterly, List<EpsPoint> annual) {
        public EpsHistory {
            quarterly = quarterly != null ? List.copyOf(quarterly) : List.of();
            annual = annual != null ? List.copyOf(annual) : List.of();
        }

        public static EpsHistory empty() {
            return new EpsHistory(List.of(), List.of());
        }

        public boolean isEmpty() {
            return quarterly.isEmpty() && annual.isEmpty();
        }
    }

    /**
     * 분기 EPS를 최근 5개까지 조회하고, 더 과거 구간을 보완할 연간 EPS도 함께 가져온다.
     *
     * <p>연간은 <b>폴백용</b>이다. 분기가 4개 모이지 않는 과거 구간에서 그 값을 그대로
     * TTM으로 쓰기 위한 것이지, 분기와 섞어 더하라는 뜻이 아니다.
     *
     * @return 분기/연간이 구분된 결과. 키가 없거나 구독 등급 제한(402)이면 빈 결과.
     */
    public EpsHistory fetchEpsHistory(String symbol) {
        if (symbol == null || symbol.isBlank() || apiKey == null || apiKey.isBlank()) {
            return EpsHistory.empty();
        }
        String sym = symbol.trim().toUpperCase();
        return new EpsHistory(sortedByDate(fetch(sym, "quarter")), sortedByDate(fetch(sym, "annual")));
    }

    /** asOfDate 오름차순 정렬 + 같은 날짜 중복 제거(뒤에 온 값 우선). */
    private static List<EpsPoint> sortedByDate(List<EpsPoint> points) {
        java.util.Map<LocalDate, Double> byDate = new java.util.LinkedHashMap<>();
        for (EpsPoint p : points) byDate.put(p.asOfDate(), p.eps());
        List<EpsPoint> out = new ArrayList<>(byDate.size());
        byDate.forEach((d, v) -> out.add(new EpsPoint(d, v)));
        out.sort(java.util.Comparator.comparing(EpsPoint::asOfDate));
        return out;
    }

    private List<EpsPoint> fetch(String symbol, String period) {
        String url = BASE_URL + "?symbol=" + URLEncoder.encode(symbol, StandardCharsets.UTF_8)
                + "&period=" + period + "&limit=" + MAX_LIMIT + "&apikey=" + apiKey;
        try {
            ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
            if (resp.getBody() == null) return List.of();
            return parse(resp.getBody());
        } catch (Exception e) {
            // 402(구독 제한)를 포함해 실패 시 빈 목록. 상위 계층은 이를 "재무데이터 없음"으로 처리한다.
            log.warn("[FMP] EPS 조회 실패 (symbol={}, period={}): {}", symbol, period, e.getMessage());
            return List.of();
        }
    }

    private List<EpsPoint> parse(String body) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        List<EpsPoint> out = new ArrayList<>();
        if (!root.isArray()) return out;
        for (JsonNode item : root) {
            String date = item.path("date").asText(null);
            JsonNode epsNode = item.path("epsDiluted");
            if (epsNode.isMissingNode() || epsNode.isNull()) epsNode = item.path("eps");
            if (date == null || epsNode.isMissingNode() || epsNode.isNull()) continue;
            try {
                out.add(new EpsPoint(LocalDate.parse(date), epsNode.asDouble()));
            } catch (Exception ignored) { /* skip malformed entry */ }
        }
        return out;
    }
}
