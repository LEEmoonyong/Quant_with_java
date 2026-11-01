package backtest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Yahoo Finance 티커 검색 서비스.
 * NASDAQ, NYSE 등 Yahoo Finance에 등록된 모든 종목 검색.
 * @see <a href="https://query1.finance.yahoo.com/v1/finance/search">Yahoo Finance Search API</a>
 */
@Service
public class YahooSymbolSearchService {

    private static final String SEARCH_URL = "https://query1.finance.yahoo.com/v1/finance/search?q=%s&quotesCount=%d";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public YahooSymbolSearchService() {
        RestTemplate rest = new RestTemplate();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(10_000);
        rest.setRequestFactory(f);
        rest.getInterceptors().add(new ClientHttpRequestInterceptor() {
            @Override
            public ClientHttpResponse intercept(HttpRequest req, byte[] body, ClientHttpRequestExecution ex) throws IOException {
                if (!req.getHeaders().containsKey("User-Agent")) {
                    req.getHeaders().add("User-Agent", "Mozilla/5.0 (compatible; BacktestAPI/1.0)");
                }
                return ex.execute(req, body);
            }
        });
        this.restTemplate = rest;
        this.objectMapper = new ObjectMapper();
    }

    public record SymbolSearchResult(String ticker, String name, String exchange) {}

    /**
     * query로 Yahoo Finance 종목 검색.
     * @param query 검색어 (티커 또는 종목명)
     * @param limit 최대 결과 수
     */
    public List<SymbolSearchResult> search(String query, int limit) {
        String q = (query != null ? query : "").trim();
        if (q.isEmpty()) {
            q = "a";
        }
        try {
            String url = String.format(SEARCH_URL, java.net.URLEncoder.encode(q, java.nio.charset.StandardCharsets.UTF_8), Math.min(Math.max(limit, 1), 50));
            String json = restTemplate.getForObject(url, String.class);
            if (json == null) return List.of();
            return parseSearchResponse(json, limit);
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<SymbolSearchResult> parseSearchResponse(String json, int limit) {
        List<SymbolSearchResult> results = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode quotes = root.path("quotes");
            if (quotes == null || !quotes.isArray()) return List.of();

            for (JsonNode q : quotes) {
                String symbol = asText(q.path("symbol"));
                if (symbol == null || symbol.isBlank()) continue;
                String name = asText(q.path("longname"));
                if (name == null || name.isBlank()) name = asText(q.path("shortname"));
                if (name == null || name.isBlank()) name = symbol;
                String exch = asText(q.path("exchDisp"));
                if (exch == null) exch = asText(q.path("exchange"));
                results.add(new SymbolSearchResult(symbol, name, exch != null ? exch : ""));
                if (results.size() >= limit) break;
            }
        } catch (Exception e) {
            return List.of();
        }
        return results;
    }

    private static String asText(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return null;
        String s = n.asText();
        return (s != null && !s.isBlank()) ? s.trim() : null;
    }
}
