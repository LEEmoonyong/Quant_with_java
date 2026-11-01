package backtest.service.data.kis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 한국투자증권(KIS) Open API OAuth 토큰 관리.
 *
 * 접근토큰은 발급 후 24시간 유효하다. 한투는 토큰 발급 호출도 제한하므로
 * 만료 전까지 재사용하고, 만료가 임박했을 때만 재발급한다.
 */
public class KisAuthClient {

    private static final Logger log = LoggerFactory.getLogger(KisAuthClient.class);

    private static final String TOKEN_PATH = "/oauth2/tokenP";
    private static final DateTimeFormatter EXPIRE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 만료 이 시간 전에는 미리 재발급한다. */
    private static final long REFRESH_MARGIN_MINUTES = 10;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String appKey;
    private final String appSecret;

    private String cachedToken;
    private LocalDateTime expiresAt;

    public KisAuthClient(RestTemplate restTemplate, ObjectMapper objectMapper,
                         String baseUrl, String appKey, String appSecret) {
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.baseUrl = baseUrl;
        this.appKey = appKey;
        this.appSecret = appSecret;
    }

    public boolean isConfigured() {
        return appKey != null && !appKey.isBlank() && appSecret != null && !appSecret.isBlank();
    }

    public String appKey() {
        return appKey;
    }

    public String appSecret() {
        return appSecret;
    }

    /**
     * 유효한 접근토큰을 반환한다. 캐시된 토큰이 유효하면 그대로 재사용한다.
     *
     * @return 발급 실패 시 null
     */
    public synchronized String accessToken() {
        if (!isConfigured()) return null;
        if (cachedToken != null && expiresAt != null
                && LocalDateTime.now().isBefore(expiresAt.minusMinutes(REFRESH_MARGIN_MINUTES))) {
            return cachedToken;
        }
        return issueToken();
    }

    private String issueToken() {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            String body = objectMapper.createObjectNode()
                    .put("grant_type", "client_credentials")
                    .put("appkey", appKey)
                    .put("appsecret", appSecret)
                    .toString();

            HttpEntity<String> entity = new HttpEntity<>(body, headers);
            String response = restTemplate.postForObject(baseUrl + TOKEN_PATH, entity, String.class);
            if (response == null) return null;

            JsonNode root = objectMapper.readTree(response);
            String token = root.path("access_token").asText(null);
            if (token == null || token.isBlank()) {
                log.warn("[KIS] 토큰 발급 응답에 access_token 없음: {}", response);
                return null;
            }
            String expired = root.path("access_token_token_expired").asText(null);
            this.expiresAt = expired != null
                    ? LocalDateTime.parse(expired, EXPIRE_FORMAT)
                    : LocalDateTime.now().plusHours(23);
            this.cachedToken = token;
            log.info("[KIS] 접근토큰 발급 완료 (만료: {})", this.expiresAt);
            return token;
        } catch (Exception e) {
            log.warn("[KIS] 토큰 발급 실패: {}", e.getMessage());
            return null;
        }
    }
}
