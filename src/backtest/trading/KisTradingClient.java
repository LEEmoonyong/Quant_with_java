package backtest.trading;

import backtest.service.data.kis.KisAuthClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * 한국투자증권 해외주식 주문·잔고 클라이언트.
 *
 * 안전장치:
 * - 기본 환경은 모의투자(mock). 실전은 kis.trading.env=real 로 명시해야 한다.
 * - kis.trading.enabled=false(기본)면 주문 전송 자체가 차단된다.
 * - 승인된 제안만 {@link #submit}으로 넘어온다 ({@link OrderProposalService} 참고).
 */
@Component
public class KisTradingClient {

    private static final Logger log = LoggerFactory.getLogger(KisTradingClient.class);

    private static final String REAL_URL = "https://openapi.koreainvestment.com:9443";
    private static final String MOCK_URL = "https://openapivts.koreainvestment.com:29443";

    private static final String ORDER_PATH = "/uapi/overseas-stock/v1/trading/order";
    private static final String BALANCE_PATH = "/uapi/overseas-stock/v1/trading/inquire-balance";

    // 미국 거래소(NASD/NYSE/AMEX) 기준 tr_id
    private static final String TR_BUY_REAL = "TTTT1002U";
    private static final String TR_BUY_MOCK = "VTTT1002U";
    private static final String TR_SELL_REAL = "TTTT1006U";
    private static final String TR_SELL_MOCK = "VTTT1001U";
    private static final String TR_BALANCE_REAL = "TTTS3012R";
    private static final String TR_BALANCE_MOCK = "VTTS3012R";

    @Value("${kis.app-key:}")
    private String appKey;

    @Value("${kis.app-secret:}")
    private String appSecret;

    /** 계좌번호 (8자리-2자리, 예: 12345678-01) */
    @Value("${kis.trading.account-no:}")
    private String accountNo;

    /** mock=모의투자(기본), real=실전 */
    @Value("${kis.trading.env:mock}")
    private String env;

    /** 주문 전송 킬 스위치. false면 승인해도 전송되지 않는다. */
    @Value("${kis.trading.enabled:false}")
    private boolean tradingEnabled;

    /** 로그 표기용 (한도 검증 자체는 OrderProposalService가 수행) */
    @Value("${kis.trading.max-order-amount:1000000}")
    private double maxOrderAmount;

    private String formattedMaxOrderAmount() {
        return String.format("%,.0f", maxOrderAmount);
    }

    private RestTemplate rest;
    private ObjectMapper om;
    private KisAuthClient auth;

    @PostConstruct
    void init() {
        this.rest = new RestTemplate();
        this.om = new ObjectMapper();
        this.auth = new KisAuthClient(rest, om, baseUrl(), appKey, appSecret);

        if (!isConfigured()) {
            log.info("[Trading] 실매매 모듈 비활성 (앱키 또는 계좌번호 미설정)");
            return;
        }
        if (isReal()) {
            log.warn("[Trading] ==================================================");
            log.warn("[Trading]  실전투자(real) 계좌에 연결되었습니다.");
            log.warn("[Trading]  주문 전송: {}", tradingEnabled ? "허용됨 — 승인 시 실제 체결됩니다" : "차단됨");
            log.warn("[Trading]  1회 주문 한도: {}", formattedMaxOrderAmount());
            log.warn("[Trading] ==================================================");
        } else {
            log.info("[Trading] 모의투자(mock) 환경으로 동작합니다");
            log.info("[Trading] 주문 전송 {} (kis.trading.enabled)", tradingEnabled ? "허용" : "차단됨");
        }
    }

    private String baseUrl() {
        return isReal() ? REAL_URL : MOCK_URL;
    }

    public boolean isReal() {
        return "real".equalsIgnoreCase(env);
    }

    public boolean isTradingEnabled() {
        return tradingEnabled;
    }

    public boolean isConfigured() {
        return appKey != null && !appKey.isBlank()
                && appSecret != null && !appSecret.isBlank()
                && accountNo != null && !accountNo.isBlank();
    }

    public String envName() {
        return isReal() ? "real" : "mock";
    }

    /** 계좌번호 앞 8자리 */
    private String cano() {
        String digits = accountNo.replaceAll("[^0-9]", "");
        return digits.length() >= 8 ? digits.substring(0, 8) : digits;
    }

    /** 계좌상품코드 뒤 2자리 */
    private String acntPrdtCd() {
        String digits = accountNo.replaceAll("[^0-9]", "");
        return digits.length() >= 10 ? digits.substring(8, 10) : "01";
    }

    private HttpHeaders headers(String trId) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("authorization", "Bearer " + auth.accessToken());
        h.set("appkey", appKey);
        h.set("appsecret", appSecret);
        h.set("tr_id", trId);
        h.set("custtype", "P");
        return h;
    }

    /** 잔고 조회 결과 한 줄. */
    public record Holding(String symbol, String name, double quantity,
                          double avgPrice, double currentPrice, double evalAmount, double profitLoss) {}

    /**
     * 해외주식 잔고 조회. 읽기 전용이라 kis.trading.enabled와 무관하게 동작한다.
     */
    public List<Holding> fetchBalance(String exchange) {
        if (!isConfigured()) return List.of();
        String trId = isReal() ? TR_BALANCE_REAL : TR_BALANCE_MOCK;
        String url = UriComponentsBuilder.fromHttpUrl(baseUrl() + BALANCE_PATH)
                .queryParam("CANO", cano())
                .queryParam("ACNT_PRDT_CD", acntPrdtCd())
                .queryParam("OVRS_EXCG_CD", exchange != null ? exchange : "NASD")
                .queryParam("TR_CRCY_CD", "USD")
                .queryParam("CTX_AREA_FK200", "")
                .queryParam("CTX_AREA_NK200", "")
                .toUriString();
        try {
            ResponseEntity<String> resp = rest.exchange(url, HttpMethod.GET,
                    new HttpEntity<>(headers(trId)), String.class);
            if (resp.getBody() == null) return List.of();
            JsonNode root = om.readTree(resp.getBody());
            if (!"0".equals(root.path("rt_cd").asText(""))) {
                log.warn("[Trading] 잔고조회 실패: {}", root.path("msg1").asText(""));
                return List.of();
            }
            List<Holding> out = new ArrayList<>();
            for (JsonNode n : root.path("output1")) {
                out.add(new Holding(
                        n.path("ovrs_pdno").asText(""),
                        n.path("ovrs_item_name").asText(""),
                        n.path("ovrs_cblc_qty").asDouble(0),
                        n.path("pchs_avg_pric").asDouble(0),
                        n.path("now_pric2").asDouble(0),
                        n.path("ovrs_stck_evlu_amt").asDouble(0),
                        n.path("frcr_evlu_pfls_amt").asDouble(0)));
            }
            return out;
        } catch (Exception e) {
            log.warn("[Trading] 잔고조회 오류: {}", e.getMessage());
            return List.of();
        }
    }

    /** 주문 전송 결과. */
    public record SubmitResult(boolean success, String orderNo, String message) {}

    /**
     * 실제 주문 전송. {@link OrderProposalService}에서 승인된 제안에 대해서만 호출한다.
     *
     * 킬 스위치가 꺼져 있으면 전송하지 않고 실패로 응답한다.
     */
    public SubmitResult submit(OrderProposal p) {
        if (!isConfigured()) {
            return new SubmitResult(false, null, "실매매 설정이 없습니다 (앱키/계좌번호 확인)");
        }
        if (!tradingEnabled) {
            return new SubmitResult(false, null,
                    "주문 전송이 차단되어 있습니다. kis.trading.enabled=true 로 설정해야 전송됩니다.");
        }

        String trId = p.side() == OrderSide.BUY
                ? (isReal() ? TR_BUY_REAL : TR_BUY_MOCK)
                : (isReal() ? TR_SELL_REAL : TR_SELL_MOCK);

        ObjectNode body = om.createObjectNode();
        body.put("CANO", cano());
        body.put("ACNT_PRDT_CD", acntPrdtCd());
        body.put("OVRS_EXCG_CD", p.exchange() != null ? p.exchange() : "NASD");
        body.put("PDNO", p.symbol());
        body.put("ORD_QTY", String.valueOf(p.quantity()));
        body.put("OVRS_ORD_UNPR", p.limitPrice() > 0 ? String.valueOf(p.limitPrice()) : "0");
        body.put("CTAC_TLNO", "");
        body.put("MGCO_APTM_ODNO", "");
        body.put("SLL_TYPE", p.side() == OrderSide.SELL ? "00" : "");
        body.put("ORD_SVR_DVSN_CD", "0");
        body.put("ORD_DVSN", "00");   // 00=지정가

        try {
            log.info("[Trading] 주문 전송 ({}): {} {} {}주 @ {}", envName(),
                    p.side(), p.symbol(), p.quantity(), p.limitPrice());
            ResponseEntity<String> resp = rest.exchange(baseUrl() + ORDER_PATH, HttpMethod.POST,
                    new HttpEntity<>(body.toString(), headers(trId)), String.class);
            JsonNode root = om.readTree(resp.getBody() != null ? resp.getBody() : "{}");
            String rtCd = root.path("rt_cd").asText("");
            String msg = root.path("msg1").asText("");
            if (!"0".equals(rtCd)) {
                log.warn("[Trading] 주문 거부: {}", msg);
                return new SubmitResult(false, null, msg);
            }
            String odno = root.path("output").path("ODNO").asText("");
            log.info("[Trading] 주문 접수 완료: 주문번호={}", odno);
            return new SubmitResult(true, odno, msg);
        } catch (Exception e) {
            log.warn("[Trading] 주문 전송 오류: {}", e.getMessage());
            return new SubmitResult(false, null, e.getMessage());
        }
    }
}
