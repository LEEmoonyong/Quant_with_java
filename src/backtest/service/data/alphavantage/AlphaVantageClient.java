package backtest.service.data.alphavantage;

import backtest.engine.Bar;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Alpha Vantage 시세 API 클라이언트.
 * API 키 필수. Free: 5 req/min, 500 req/day.
 * @see <a href="https://www.alphavantage.co/documentation/">Alpha Vantage Docs</a>
 */
public class AlphaVantageClient {

    private static final String BASE_URL = "https://www.alphavantage.co/query";
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public AlphaVantageClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * Timeframe → Alpha Vantage function + interval 매핑.
     */
    public static String functionFor(backtest.engine.data.Timeframe tf) {
        if (tf == null) return "TIME_SERIES_DAILY";
        return switch (tf) {
            case M1, M5, M15, M30, H1 -> "TIME_SERIES_INTRADAY";
            case D1 -> "TIME_SERIES_DAILY";
            case W1 -> "TIME_SERIES_WEEKLY";
            case MN1 -> "TIME_SERIES_MONTHLY";
            default -> null;
        };
    }

    public static String intervalFor(backtest.engine.data.Timeframe tf) {
        if (tf == null) return null;
        return switch (tf) {
            case M1 -> "1min";
            case M5 -> "5min";
            case M15 -> "15min";
            case M30 -> "30min";
            case H1 -> "60min";
            case D1, W1, MN1 -> null;
            default -> null;
        };
    }

    public static String timeSeriesKey(backtest.engine.data.Timeframe tf) {
        if (tf == null) return "Time Series (Daily)";
        return switch (tf) {
            case M1 -> "Time Series (1min)";
            case M5 -> "Time Series (5min)";
            case M15 -> "Time Series (15min)";
            case M30 -> "Time Series (30min)";
            case H1 -> "Time Series (60min)";
            case D1 -> "Time Series (Daily)";
            case W1 -> "Weekly Time Series";
            case MN1 -> "Monthly Time Series";
            default -> null;
        };
    }

    public List<Bar> fetchHistory(String apiKey, String symbol, LocalDate start, LocalDate end,
                                  backtest.engine.data.Timeframe timeframe) {
        if (apiKey == null || apiKey.isBlank() || symbol == null || symbol.isBlank()) {
            return List.of();
        }
        String function = functionFor(timeframe);
        String interval = intervalFor(timeframe);
        String seriesKey = timeSeriesKey(timeframe);
        if (function == null || seriesKey == null) return List.of();

        for (String outputSize : new String[]{"full", "compact"}) {
            try {
                StringBuilder url = new StringBuilder(BASE_URL)
                        .append("?function=").append(function)
                        .append("&symbol=").append(symbol.trim().toUpperCase())
                        .append("&apikey=").append(apiKey)
                        .append("&outputsize=").append(outputSize)
                        .append("&datatype=json");
                if (interval != null) {
                    url.append("&interval=").append(interval);
                }

                String json = restTemplate.getForObject(url.toString(), String.class);
                if (json == null) continue;

                JsonNode root = objectMapper.readTree(json);
                if (root.has("Error Message") || root.has("Note")) continue;

                JsonNode series = root.path(seriesKey);
                if (series == null || series.isMissingNode() || !series.isObject()) continue;

                List<Bar> bars = new ArrayList<>();
                Iterator<String> keys = series.fieldNames();
                while (keys.hasNext()) {
                    String key = keys.next();
                    JsonNode point = series.get(key);
                    Bar bar = parsePoint(key, point, timeframe);
                    if (bar != null && !bar.timestamp().toLocalDate().isBefore(start)
                            && !bar.timestamp().toLocalDate().isAfter(end)) {
                        bars.add(bar);
                    }
                }
                bars.sort(Comparator.comparing(Bar::timestamp));
                if (!bars.isEmpty()) return bars;
            } catch (Exception e) {
                // fallback to compact on full failure
            }
        }
        return List.of();
    }

    private Bar parsePoint(String dateStr, JsonNode point, backtest.engine.data.Timeframe tf) {
        if (point == null || !point.isObject()) return null;
        Double o = asDouble(point.get("1. open"));
        Double h = asDouble(point.get("2. high"));
        Double l = asDouble(point.get("3. low"));
        Double c = asDouble(point.get("4. close"));
        long v = asLong(point.get("5. volume"));
        if (o == null || h == null || l == null || c == null || c <= 0) return null;
        if (h < l) return null;

        LocalDateTime dateTime;
        try {
            if (dateStr.length() > 10 && dateStr.contains(" ")) {
                dateTime = LocalDateTime.parse(dateStr, DATETIME_FORMAT);
            } else {
                dateTime = LocalDate.parse(dateStr, DATE_FORMAT).atStartOfDay();
            }
        } catch (Exception e) {
            return null;
        }
        return new Bar(dateTime, o, h, l, c, Math.max(0, v));
    }

    private static Double asDouble(JsonNode n) {
        if (n == null || n.isNull()) return null;
        try {
            double v = Double.parseDouble(n.asText().trim());
            return Double.isFinite(v) ? v : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static long asLong(JsonNode n) {
        if (n == null || n.isNull()) return 0;
        try {
            return Long.parseLong(n.asText().trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
