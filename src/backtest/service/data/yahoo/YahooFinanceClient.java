package backtest.service.data.yahoo;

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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Yahoo Finance Chart API v8 클라이언트.
 * API 키 불필요. 과도한 요청 시 일시 차단될 수 있음.
 * @see <a href="https://query1.finance.yahoo.com/v8/finance/chart/">Chart API</a>
 */
public class YahooFinanceClient {

    private static final Logger log = LoggerFactory.getLogger(YahooFinanceClient.class);

    private static final String BASE_URL = "https://query1.finance.yahoo.com/v8/finance/chart/%s?period1=%d&period2=%d&interval=%s&events=history&includePrePost=false";
    private static final String BASE_URL_V2 = "https://query2.finance.yahoo.com/v8/finance/chart/%s?period1=%d&period2=%d&interval=%s&events=history&includePrePost=false";
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public YahooFinanceClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public YahooFinanceClient() {
        this(new RestTemplate(), new ObjectMapper());
    }

    /**
     * Yahoo interval 문자열로 변환.
     * M1, M5, M15, M30, H1, D1, W1, MN1 지원.
     */
    public static String toYahooInterval(backtest.engine.data.Timeframe tf) {
        if (tf == null) return "1d";
        return switch (tf) {
            case M1 -> "1m";
            case M5 -> "5m";
            case M15 -> "15m";
            case M30 -> "30m";
            case H1 -> "1h";
            case D1 -> "1d";
            case W1 -> "1wk";
            case MN1 -> "1mo";
            default -> null;  // M3, M10, H4, Y1 등은 직접 미지원
        };
    }

    /**
     * Yahoo Finance 요청용 공통 HTTP 헤더.
     * User-Agent와 Referer를 브라우저처럼 설정해 IP 차단을 최소화.
     */
    private static HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
        headers.set("Accept", "application/json, text/plain, */*");
        headers.set("Accept-Language", "en-US,en;q=0.9");
        headers.set("Referer", "https://finance.yahoo.com/");
        headers.set("Origin", "https://finance.yahoo.com");
        return headers;
    }

    /**
     * symbol + start + end + interval 기준으로 OHLCV 조회.
     * query1 실패 시 query2 엔드포인트로 자동 재시도.
     */
    public List<Bar> fetchHistory(String symbol, LocalDate start, LocalDate end, String interval) {
        if (symbol == null || symbol.isBlank() || interval == null || interval.isBlank()) {
            return List.of();
        }
        long period1 = start.atStartOfDay(MARKET_ZONE).toEpochSecond();
        long period2 = end.plusDays(1).atStartOfDay(MARKET_ZONE).toEpochSecond();
        String sym = symbol.trim().toUpperCase();

        String[] urls = {
            String.format(BASE_URL, sym, period1, period2, interval),
            String.format(BASE_URL_V2, sym, period1, period2, interval)
        };

        HttpEntity<Void> entity = new HttpEntity<>(buildHeaders());

        for (int i = 0; i < urls.length; i++) {
            try {
                ResponseEntity<String> resp = restTemplate.exchange(urls[i], HttpMethod.GET, entity, String.class);
                if (resp.getStatusCode().isError() || resp.getBody() == null) {
                    log.warn("[Yahoo] HTTP 오류 (endpoint={}): {}", i + 1, resp.getStatusCode());
                    continue;
                }
                List<Bar> bars = parseResponse(resp.getBody());
                if (!bars.isEmpty()) {
                    return bars;
                }
                log.warn("[Yahoo] 응답은 받았으나 파싱된 bar 없음 (endpoint={}, symbol={}, interval={})", i + 1, sym, interval);
            } catch (Exception e) {
                log.warn("[Yahoo] 요청 실패 (endpoint={}, symbol={}, interval={}): {}", i + 1, sym, interval, e.getMessage());
            }
        }
        return List.of();
    }

    private List<Bar> parseResponse(String json) {
        List<Bar> bars = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(json);
            // 에러 응답 감지
            JsonNode error = root.path("chart").path("error");
            if (!error.isNull() && !error.isMissingNode() && error.isObject()) {
                log.warn("[Yahoo] API 오류 응답: {}", error);
                return List.of();
            }
            JsonNode result = root.path("chart").path("result").get(0);
            if (result == null || result.isMissingNode()) return List.of();

            JsonNode timestamps = result.path("timestamp");
            JsonNode quote = result.path("indicators").path("quote").get(0);
            if (quote == null || quote.isMissingNode() || !timestamps.isArray()) return List.of();

            JsonNode opens = quote.path("open");
            JsonNode highs = quote.path("high");
            JsonNode lows = quote.path("low");
            JsonNode closes = quote.path("close");
            JsonNode volumes = quote.path("volume");

            int n = timestamps.size();
            for (int i = 0; i < n; i++) {
                long ts = timestamps.get(i).asLong();
                Double o = asDouble(opens, i);
                Double h = asDouble(highs, i);
                Double l = asDouble(lows, i);
                Double c = asDouble(closes, i);
                long v = asLong(volumes, i);

                if (o == null || h == null || l == null || c == null || c <= 0) continue;
                if (h < l) continue;

                LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(ts), MARKET_ZONE);
                bars.add(new Bar(dateTime, o, h, l, c, Math.max(0, v)));
            }
        } catch (Exception e) {
            return List.of();
        }
        return bars;
    }

    private static Double asDouble(JsonNode arr, int i) {
        if (arr == null || !arr.isArray() || i >= arr.size()) return null;
        JsonNode n = arr.get(i);
        if (n == null || n.isNull()) return null;
        double v = n.asDouble();
        return Double.isFinite(v) ? v : null;
    }

    private static long asLong(JsonNode arr, int i) {
        if (arr == null || !arr.isArray() || i >= arr.size()) return 0;
        JsonNode n = arr.get(i);
        if (n == null || n.isNull()) return 0;
        return n.asLong(0);
    }
}
