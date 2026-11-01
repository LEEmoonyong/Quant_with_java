package backtest.api.service;

import backtest.api.dto.IndustryDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finviz 등 외부 소스에서 sector별 industry 목록을 가져오는 선택적 계층.
 * <p>
 * - 네트워크/파싱 실패 시 항상 빈 리스트를 반환하여,
 *   상위 IndustryCatalogService 가 로컬 fallback 카탈로그를 사용하도록 한다.
 * - 현재 구현은 안전성을 우선하여, 파싱이 실패하면 결과를 사용하지 않는다.
 */
@Service
public class ExternalIndustryCatalogService {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private final RestClient restClient;

    private static final Duration CACHE_TTL = Duration.ofHours(12);
    private static final int MAX_SCREENER_PAGES = 30; // 20개씩 약 600개 제한
    private static final int MAX_TICKERS_PER_INDUSTRY = 600;
    private static final int MAX_RETRIES = 2;

    private static final Pattern INDUSTRY_LINK_PATTERN = Pattern.compile(
            "href=\"screener\\.ashx\\?[^\\\"]*f=ind_([a-z0-9_]+)[^\\\"]*\"[^>]*>([^<]+)</a>",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TICKER_PATTERN = Pattern.compile(
            "quote\\.ashx\\?t=([A-Z\\.\\-]{1,10})",
            Pattern.CASE_INSENSITIVE
    );

    private record CacheEntry<T>(T value, Instant expiresAt) {
        boolean valid() {
            return value != null && expiresAt != null && Instant.now().isBefore(expiresAt);
        }
    }

    private final Map<String, CacheEntry<List<IndustryDto>>> industriesBySectorCache = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry<List<String>>> tickersByIndustryKeyCache = new ConcurrentHashMap<>();

    public ExternalIndustryCatalogService() {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        rf.setReadTimeout((int) Duration.ofSeconds(10).toMillis());
        this.restClient = RestClient.builder()
                .requestFactory(rf)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .defaultHeader(HttpHeaders.ACCEPT, "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build();
    }

    public List<IndustryDto> getIndustriesBySector(String sector) {
        if (sector == null || sector.isBlank()) {
            return List.of();
        }
        try {
            String sectorKey = toFinvizSectorKey(sector);
            if (sectorKey == null) return List.of();

            CacheEntry<List<IndustryDto>> cached = industriesBySectorCache.get(sectorKey);
            if (cached != null && cached.valid()) {
                return cached.value();
            }

            // Finviz 그룹 페이지 (섹터별 industry 테이블)
            String url = "https://finviz.com/groups.ashx?g=industry&v=120&f=sec_" + URLEncoder.encode(sectorKey, StandardCharsets.UTF_8);

            String html = fetchHtml(url);
            if (html == null || html.isBlank()) {
                return List.of();
            }
            List<IndustryDto> parsed = parseIndustriesFromGroupsHtml(html, sector);
            // 비정상/빈 결과면 상위에서 fallback으로 처리
            if (parsed.isEmpty()) {
                return List.of();
            }

            industriesBySectorCache.put(sectorKey, new CacheEntry<>(parsed, Instant.now().plus(CACHE_TTL)));
            return parsed;
        } catch (Exception ignored) {
            // 네트워크/파싱 등 어떤 예외도 상위에 전파하지 않고 fallback 으로 처리한다.
            return List.of();
        }
    }

    /**
     * Finviz screener를 사용해 industry 키에 속한 티커 목록을 가져온다.
     * 실패 시 빈 리스트 반환(상위에서 fallback 가능).
     */
    public List<String> getTickersByIndustryKey(String industryKey) {
        if (industryKey == null || industryKey.isBlank()) return List.of();
        String key = industryKey.trim().toLowerCase(Locale.ROOT);

        CacheEntry<List<String>> cached = tickersByIndustryKeyCache.get(key);
        if (cached != null && cached.valid()) {
            return cached.value();
        }

        try {
            Set<String> out = new LinkedHashSet<>();

            // Finviz screener는 r=1,21,41... paging
            for (int page = 0; page < MAX_SCREENER_PAGES; page++) {
                int r = 1 + page * 20;
                String url = "https://finviz.com/screener.ashx?v=111&f=ind_" + URLEncoder.encode(key, StandardCharsets.UTF_8) + "&r=" + r;
                String html = fetchHtml(url);
                if (html == null || html.isBlank()) break;
                int before = out.size();
                Matcher m = TICKER_PATTERN.matcher(html);
                while (m.find()) {
                    String t = m.group(1).toUpperCase(Locale.ROOT);
                    out.add(t);
                    if (out.size() >= MAX_TICKERS_PER_INDUSTRY) break;
                }

                // 새로 추가된 티커가 없으면 마지막 페이지로 간주
                if (out.size() == before) break;
                if (out.size() >= MAX_TICKERS_PER_INDUSTRY) break;
            }

            List<String> list = List.copyOf(out);
            tickersByIndustryKeyCache.put(key, new CacheEntry<>(list, Instant.now().plus(CACHE_TTL)));
            return list;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static List<IndustryDto> parseIndustriesFromGroupsHtml(String html, String sectorDisplayName) {
        if (html == null || html.isBlank()) return List.of();
        Map<String, IndustryDto> map = new LinkedHashMap<>();
        Matcher m = INDUSTRY_LINK_PATTERN.matcher(html);
        while (m.find()) {
            String indKey = m.group(1);
            String labelRaw = m.group(2);
            String label = decodeHtml(labelRaw).trim();
            if (indKey == null || indKey.isBlank() || label.isBlank()) continue;
            // value는 indKey(내부 식별), label은 사용자 표시명
            map.putIfAbsent(indKey, new IndustryDto(sectorDisplayName, indKey, label, "finviz"));
        }
        return map.values().stream()
                .sorted(Comparator.comparing(IndustryDto::label, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static String decodeHtml(String s) {
        if (s == null) return "";
        // Finviz HTML 내 최소 엔티티 처리 (필요 최소)
        return s.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    /**
     * UI 섹터 이름 -> Finviz sec_ 키 매핑.
     */
    private static String toFinvizSectorKey(String sector) {
        String s = sector.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "technology" -> "technology";
            case "healthcare" -> "healthcare";
            case "financial services", "financial", "financials" -> "financial";
            case "energy" -> "energy";
            case "industrials" -> "industrials";
            case "consumer cyclical" -> "consumercyclical";
            case "consumer defensive" -> "consumerdefensive";
            case "communication services" -> "communicationservices";
            case "real estate" -> "realestate";
            case "utilities" -> "utilities";
            case "basic materials" -> "basicmaterials";
            default -> null;
        };
    }

    /**
     * 외부 HTML fetch (재시도 + 차단/캡차 감지).
     * 실패 시 null 반환하여 상위에서 fallback 처리.
     */
    private String fetchHtml(String url) {
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                ResponseEntity<String> res = restClient.get().uri(url).retrieve().toEntity(String.class);
                if (!res.getStatusCode().is2xxSuccessful() || res.getBody() == null) {
                    // 429/5xx는 간단 재시도, 그 외는 실패 처리
                    int sc = res.getStatusCode().value();
                    if ((sc == 429 || sc >= 500) && attempt < MAX_RETRIES) {
                        continue;
                    }
                    return null;
                }
                String html = res.getBody();
                if (looksBlocked(html)) {
                    return null;
                }
                return html;
            } catch (Exception ignored) {
                if (attempt >= MAX_RETRIES) return null;
            }
        }
        return null;
    }

    private static boolean looksBlocked(String html) {
        if (html == null) return true;
        String s = html.toLowerCase(Locale.ROOT);
        return s.contains("captcha")
                || s.contains("access denied")
                || s.contains("cloudflare")
                || s.contains("request blocked")
                || s.contains("unusual traffic");
    }
}

