package backtest.service.data.kis;

import backtest.engine.Bar;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 한국투자증권(KIS) 해외주식 기간별시세 클라이언트.
 *
 * 한 번 호출에 기준일(BYMD)로부터 과거 100건을 반환하므로,
 * 요청 구간을 채울 때까지 기준일을 앞당기며 반복 조회한다.
 *
 * 응답 필드: xymd(일자), open, high, low, clos(종가), tvol(거래량)
 */
public class KisOverseasPriceClient {

    private static final Logger log = LoggerFactory.getLogger(KisOverseasPriceClient.class);

    private static final String PATH = "/uapi/overseas-price/v1/quotations/dailyprice";
    private static final String TR_ID = "HHDFS76240000";
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 한 번 호출에 반환되는 최대 건수 */
    private static final int PAGE_SIZE = 100;
    /** 무한루프 방지 상한 (100건 * 60 = 약 24년치) */
    private static final int MAX_PAGES = 60;

    /**
     * 연속 호출 간 최소 간격(ms).
     * KIS는 초당 호출을 제한하며, 초과 시 EGW00201("초당 거래건수를 초과하였습니다")로 실패한다.
     */
    private static final long CALL_INTERVAL_MS = 600;
    /** 초당 제한에 걸렸을 때 재시도 횟수 */
    private static final int RATE_LIMIT_RETRIES = 3;
    /** 재시도 전 대기(ms) */
    private static final long RETRY_BACKOFF_MS = 1200;
    /** 초당 호출 제한 응답 코드 */
    private static final String RATE_LIMIT_CODE = "EGW00201";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final KisAuthClient auth;
    private final String baseUrl;

    public KisOverseasPriceClient(RestTemplate restTemplate, ObjectMapper objectMapper,
                                  KisAuthClient auth, String baseUrl) {
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.auth = auth;
        this.baseUrl = baseUrl;
    }

    /**
     * 해외주식 일봉 조회.
     *
     * @param excd 거래소코드 (NAS/NYS/AMS 등)
     * @return 시간 오름차순 bars. 실패 시 빈 목록.
     */
    public List<Bar> fetchDaily(String symbol, String excd, LocalDate start, LocalDate end) {
        if (symbol == null || symbol.isBlank() || auth == null || !auth.isConfigured()) {
            return List.of();
        }
        String token = auth.accessToken();
        if (token == null) {
            log.warn("[KIS] 접근토큰이 없어 시세 조회를 건너뜁니다 (symbol={})", symbol);
            return List.of();
        }

        LocalDate to = end != null ? end : LocalDate.now();
        LocalDate from = start != null ? start : to.minusYears(1);

        // 날짜 → Bar. 페이지가 겹쳐도 중복이 제거되도록 맵에 모은다.
        Map<LocalDate, Bar> collected = new LinkedHashMap<>();
        LocalDate cursor = to;

        for (int page = 0; page < MAX_PAGES; page++) {
            if (page > 0) sleep(CALL_INTERVAL_MS);   // 초당 호출 제한 준수
            List<Bar> chunk = fetchPageWithRetry(symbol, excd, cursor, token);
            if (chunk.isEmpty()) break;

            LocalDate oldest = null;
            for (Bar b : chunk) {
                LocalDate d = b.timestamp().toLocalDate();
                if (oldest == null || d.isBefore(oldest)) oldest = d;
                if (!d.isBefore(from) && !d.isAfter(to)) {
                    collected.putIfAbsent(d, b);
                }
            }
            if (oldest == null || !oldest.isAfter(from)) break;  // 요청 구간을 모두 덮음
            if (chunk.size() < PAGE_SIZE) break;                  // 더 과거 데이터 없음

            cursor = oldest.minusDays(1);
        }

        List<Bar> out = new ArrayList<>(collected.values());
        out.sort((a, b) -> a.timestamp().compareTo(b.timestamp()));
        return out;
    }

    /** 초당 호출 제한(EGW00201)에 걸리면 잠시 쉬었다 다시 시도한다. */
    private List<Bar> fetchPageWithRetry(String symbol, String excd, LocalDate bymd, String token) {
        for (int attempt = 0; attempt <= RATE_LIMIT_RETRIES; attempt++) {
            try {
                return fetchPage(symbol, excd, bymd, token);
            } catch (RateLimitedException e) {
                if (attempt == RATE_LIMIT_RETRIES) {
                    log.warn("[KIS] 초당 호출 제한으로 재시도 {}회 모두 실패 (symbol={}, bymd={})",
                            RATE_LIMIT_RETRIES, symbol, bymd);
                    return List.of();
                }
                sleep(RETRY_BACKOFF_MS * (attempt + 1));
            }
        }
        return List.of();
    }

    /** KIS 초당 호출 제한 신호. */
    private static class RateLimitedException extends RuntimeException {
        RateLimitedException(String msg) {
            super(msg);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private List<Bar> fetchPage(String symbol, String excd, LocalDate bymd, String token) {
        String url = UriComponentsBuilder.fromHttpUrl(baseUrl + PATH)
                .queryParam("AUTH", "")
                .queryParam("EXCD", excd)
                .queryParam("SYMB", symbol.trim().toUpperCase())
                .queryParam("GUBN", "0")           // 0=일
                .queryParam("BYMD", bymd != null ? bymd.format(YMD) : "")
                // 0=원주가, 1=수정주가(배당 조정). 기존 Yahoo Provider가 원본 close를 쓰므로
                // 두 Provider의 시세가 어긋나지 않도록 0으로 맞춘다.
                // (검증: MODP=0 → Yahoo close와 일치, MODP=1 → Yahoo adjclose와 일치)
                .queryParam("MODP", "0")
                .toUriString();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("authorization", "Bearer " + token);
            headers.set("appkey", auth.appKey());
            headers.set("appsecret", auth.appSecret());
            headers.set("tr_id", TR_ID);
            headers.set("custtype", "P");

            ResponseEntity<String> resp = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            if (resp.getBody() == null) return List.of();
            return parse(resp.getBody(), symbol);
        } catch (RateLimitedException e) {
            throw e;   // 상위에서 대기 후 재시도
        } catch (Exception e) {
            String msg = e.getMessage();
            // 초당 호출 제한은 HTTP 500 + EGW00201로 온다. 재시도 대상이므로 구분해 던진다.
            if (msg != null && msg.contains(RATE_LIMIT_CODE)) {
                throw new RateLimitedException(msg);
            }
            log.warn("[KIS] 시세 조회 실패 (symbol={}, bymd={}): {}", symbol, bymd, msg);
            return List.of();
        }
    }

    private List<Bar> parse(String body, String symbol) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        String rtCd = root.path("rt_cd").asText("");
        if (!"0".equals(rtCd)) {
            String msgCd = root.path("msg_cd").asText("");
            if (RATE_LIMIT_CODE.equals(msgCd)) {
                throw new RateLimitedException(root.path("msg1").asText(""));
            }
            log.warn("[KIS] 응답 오류 (symbol={}): rt_cd={} msg={}", symbol, rtCd, root.path("msg1").asText(""));
            return List.of();
        }
        JsonNode arr = root.path("output2");
        List<Bar> out = new ArrayList<>();
        if (!arr.isArray()) return out;

        for (JsonNode n : arr) {
            String ymd = n.path("xymd").asText(null);
            if (ymd == null || ymd.isBlank()) continue;
            try {
                LocalDate date = LocalDate.parse(ymd, YMD);
                double open = parseDouble(n, "open");
                double high = parseDouble(n, "high");
                double low = parseDouble(n, "low");
                double close = parseDouble(n, "clos");
                long volume = (long) parseDouble(n, "tvol");
                if (close <= 0) continue;   // 휴장일 등 무효 데이터 제외
                out.add(new Bar(LocalDateTime.of(date, java.time.LocalTime.of(9, 30)),
                        open, high, low, close, volume));
            } catch (Exception ignored) { /* skip malformed row */ }
        }
        return out;
    }

    private double parseDouble(JsonNode node, String field) {
        String v = node.path(field).asText("");
        if (v == null || v.isBlank()) return 0;
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
