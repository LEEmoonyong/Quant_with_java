package backtest.service.data;

import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.service.data.alphavantage.AlphaVantageClient;
import backtest.service.data.yahoo.YahooFinanceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/**
 * 외부 시세 API 연동 Provider.
 * - yahoo: Yahoo Finance Chart API (API 키 불필요)
 * - alphavantage: Alpha Vantage (api-key 필수, Free: 5 req/min)
 */
@Component
public class ExternalApiMarketDataProvider implements MarketDataProvider {

    private static final Logger log = LoggerFactory.getLogger(ExternalApiMarketDataProvider.class);

    @Value("${market.data.provider.api-key:}")
    private String apiKey;

    @Value("${market.data.provider.type:yahoo}")
    private String providerType;

    private final YahooFinanceClient yahooClient;
    private final AlphaVantageClient alphaVantageClient;

    public ExternalApiMarketDataProvider() {
        RestTemplate rest = new RestTemplate();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(10_000);
        f.setReadTimeout(20_000);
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
        ObjectMapper om = new ObjectMapper();
        this.yahooClient = new YahooFinanceClient(rest, om);
        this.alphaVantageClient = new AlphaVantageClient(rest, om);
    }

    @Override
    public String id() {
        return "external-" + providerType;
    }

    /** 실시간 API는 SampleProvider(900)보다 항상 먼저 시도 */
    @Override
    public int priority() {
        return 10;
    }

    @Override
    public CandlePriceMode priceMode() {
        return CandlePriceMode.RAW;
    }

    @Override
    public List<Timeframe> supportedTimeframes() {
        if ("yahoo".equalsIgnoreCase(providerType)) {
            return List.of(Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30,
                    Timeframe.H1, Timeframe.D1, Timeframe.W1, Timeframe.MN1);
        }
        if ("alphavantage".equalsIgnoreCase(providerType)) {
            return List.of(Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30,
                    Timeframe.H1, Timeframe.D1, Timeframe.W1, Timeframe.MN1);
        }
        return List.of();
    }

    @Override
    public List<Bar> load(String symbol, Timeframe timeframe, LocalDate start, LocalDate end) {
        if ("yahoo".equalsIgnoreCase(providerType)) {
            log.info("[MarketData] Yahoo Finance 조회: {} {} {} ~ {}", symbol, timeframe, start, end);
            List<Bar> bars = loadFromYahoo(symbol, timeframe, start, end);
            if (bars.isEmpty()) {
                log.warn("[MarketData] Yahoo Finance 데이터 없음: {} {} {} ~ {}", symbol, timeframe, start, end);
            } else {
                log.info("[MarketData] Yahoo Finance 로드 완료: {} bars ({}~{})", bars.size(), bars.get(0).timestamp(), bars.get(bars.size() - 1).timestamp());
            }
            return bars;
        }
        if ("alphavantage".equalsIgnoreCase(providerType) && apiKey != null && !apiKey.isBlank()) {
            log.info("[MarketData] Alpha Vantage 조회: {} {} {} ~ {}", symbol, timeframe, start, end);
            List<Bar> bars = loadFromAlphaVantage(symbol, timeframe, start, end);
            if (!bars.isEmpty()) {
                log.info("[MarketData] Alpha Vantage 로드 완료: {} bars", bars.size());
                return bars;
            }
            log.warn("[MarketData] Alpha Vantage 실패, Yahoo Finance 폴백: {} {}", symbol, timeframe);
            bars = loadFromYahoo(symbol, timeframe, start, end);
            if (bars.isEmpty()) {
                log.warn("[MarketData] Yahoo Finance 폴백도 실패: {} {} {} ~ {}", symbol, timeframe, start, end);
            } else {
                log.info("[MarketData] Yahoo Finance 폴백 성공: {} bars", bars.size());
            }
            return bars;
        }
        if ("alphavantage".equalsIgnoreCase(providerType)) {
            log.warn("[MarketData] Alpha Vantage api-key가 설정되지 않았습니다. Yahoo Finance로 폴백합니다.");
            return loadFromYahoo(symbol, timeframe, start, end);
        }
        log.warn("[MarketData] 알 수 없는 provider 타입: {}. application.properties의 market.data.provider.type을 확인하세요.", providerType);
        return List.of();
    }

    private List<Bar> loadFromYahoo(String symbol, Timeframe timeframe, LocalDate start, LocalDate end) {
        String interval = YahooFinanceClient.toYahooInterval(timeframe);
        if (interval == null) {
            log.warn("[MarketData] Yahoo Finance: {} timeframe은 지원하지 않습니다.", timeframe);
            return List.of();
        }
        return yahooClient.fetchHistory(symbol, start, end, interval);
    }

    private List<Bar> loadFromAlphaVantage(String symbol, Timeframe timeframe, LocalDate start, LocalDate end) {
        return alphaVantageClient.fetchHistory(apiKey, symbol, start, end, timeframe);
    }
}
