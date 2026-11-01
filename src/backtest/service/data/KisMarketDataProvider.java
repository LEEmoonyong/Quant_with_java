package backtest.service.data;

import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.service.data.kis.KisAuthClient;
import backtest.service.data.kis.KisOverseasPriceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.util.List;

/**
 * 한국투자증권(KIS) 해외주식 시세 Provider.
 *
 * 앱키/시크릿이 설정된 경우에만 동작하며, Yahoo(priority=10)보다 먼저 시도된다.
 * 미설정이거나 조회 실패 시 빈 목록을 반환해 기존 Provider로 자연스럽게 폴백된다.
 *
 * 일봉(D1)만 지원한다. 분봉은 KIS의 다른 API(inquire_time_itemchartprice)가 필요하다.
 */
@Component
public class KisMarketDataProvider implements MarketDataProvider {

    private static final Logger log = LoggerFactory.getLogger(KisMarketDataProvider.class);

    private static final String REAL_URL = "https://openapi.koreainvestment.com:9443";
    private static final String MOCK_URL = "https://openapivts.koreainvestment.com:29443";

    @Value("${kis.app-key:}")
    private String appKey;

    @Value("${kis.app-secret:}")
    private String appSecret;

    /** real=실전, mock=모의투자 */
    @Value("${kis.env:real}")
    private String env;

    private KisOverseasPriceClient priceClient;
    private KisAuthClient auth;

    @PostConstruct
    void init() {
        RestTemplate rest = new RestTemplate();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(10_000);
        f.setReadTimeout(20_000);
        rest.setRequestFactory(f);
        ObjectMapper om = new ObjectMapper();

        String baseUrl = "mock".equalsIgnoreCase(env) ? MOCK_URL : REAL_URL;
        this.auth = new KisAuthClient(rest, om, baseUrl, appKey, appSecret);
        this.priceClient = new KisOverseasPriceClient(rest, om, auth, baseUrl);

        if (auth.isConfigured()) {
            log.info("[MarketData] KIS Provider 활성화 ({}) - 해외주식 일봉", baseUrl);
        } else {
            log.info("[MarketData] KIS Provider 비활성 (kis.app-key/app-secret 미설정) - Yahoo로 동작합니다");
        }
    }

    @Override
    public String id() {
        return "kis-overseas";
    }

    /** Yahoo(10)보다 먼저 시도 */
    @Override
    public int priority() {
        return 5;
    }

    @Override
    public CandlePriceMode priceMode() {
        return CandlePriceMode.RAW;
    }

    /** KIS 해외주식 기간별시세는 일봉 단위만 제공한다. */
    @Override
    public List<Timeframe> supportedTimeframes() {
        return List.of(Timeframe.D1);
    }

    @Override
    public boolean supports(String symbol, Timeframe timeframe) {
        return auth != null && auth.isConfigured() && timeframe == Timeframe.D1;
    }

    @Override
    public List<Bar> load(String symbol, Timeframe timeframe, LocalDate start, LocalDate end) {
        if (!supports(symbol, timeframe)) return List.of();

        String excd = resolveExchange(symbol);
        log.info("[MarketData] KIS 조회: {} ({}) {} ~ {}", symbol, excd, start, end);
        List<Bar> bars = priceClient.fetchDaily(symbol, excd, start, end);

        if (bars.isEmpty() && !"NYS".equals(excd)) {
            // 거래소 추정이 빗나갔을 수 있으므로 NYSE로 한 번 더 시도
            log.info("[MarketData] KIS 재시도(NYS): {}", symbol);
            bars = priceClient.fetchDaily(symbol, "NYS", start, end);
        }

        if (bars.isEmpty()) {
            log.warn("[MarketData] KIS 데이터 없음: {} — 다음 Provider로 폴백합니다", symbol);
        } else {
            log.info("[MarketData] KIS 로드 완료: {} bars ({} ~ {})", bars.size(),
                    bars.get(0).timestamp(), bars.get(bars.size() - 1).timestamp());
        }
        return bars;
    }

    /**
     * 거래소 코드 추정. KIS는 종목코드만으로 조회할 수 없고 거래소(EXCD)를 함께 요구한다.
     * 나스닥 상장 종목이 다수라 NAS를 기본으로 두고, 실패 시 load()에서 NYS로 재시도한다.
     */
    private String resolveExchange(String symbol) {
        return "NAS";
    }
}
