package backtest.api.controller;

import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.service.MarketDataService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 종목 가격 조회 API. 포트폴리오 트래커가 현재가/이력가를 조회할 때 사용.
 */
@RestController
@RequestMapping("/api/quote")
public class QuoteController {

    private final MarketDataService marketDataService;

    public QuoteController(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    /**
     * GET /api/quote/latest?symbol=AAPL
     * 최근 영업일 종가 + 전일 대비 변동률 반환.
     */
    @GetMapping("/latest")
    public ResponseEntity<LatestQuote> latest(@RequestParam String symbol) {
        LocalDate end = LocalDate.now();
        // 1차: 최근 14일 (휴장/주말 대비). 비어있으면 점진적으로 확장하여
        // 데이터 갱신이 지연되었거나, 시스템 시각이 데이터 범위를 벗어난 경우에도
        // "가장 최근에 알려진" 가격을 돌려주도록 한다.
        int[] lookbacks = {14, 90, 365, 365 * 5};
        List<Bar> bars = List.of();
        for (int days : lookbacks) {
            LocalDate start = end.minusDays(days);
            var res = marketDataService.load(symbol, Timeframe.D1, start, end);
            if (!res.bars().isEmpty()) {
                bars = res.bars();
                break;
            }
        }
        if (bars.isEmpty()) {
            return ResponseEntity.ok(new LatestQuote(symbol, null, 0.0, 0.0));
        }
        Bar last = bars.get(bars.size() - 1);
        double prevClose = bars.size() >= 2 ? bars.get(bars.size() - 2).close() : last.close();
        double changePct = prevClose > 0 ? (last.close() / prevClose - 1.0) * 100.0 : 0.0;
        return ResponseEntity.ok(new LatestQuote(
                symbol,
                last.timestamp().toLocalDate().toString(),
                last.close(),
                changePct
        ));
    }

    /**
     * GET /api/quote/history?symbol=AAPL&start=2023-01-01&end=2024-12-31
     * 일봉 종가 이력 반환 (포트폴리오 자산 곡선 계산용).
     */
    @GetMapping("/history")
    public ResponseEntity<List<HistoryPoint>> history(
            @RequestParam String symbol,
            @RequestParam String start,
            @RequestParam String end
    ) {
        LocalDate s = LocalDate.parse(start);
        LocalDate e = LocalDate.parse(end);
        var res = marketDataService.load(symbol, Timeframe.D1, s, e);
        List<HistoryPoint> out = new ArrayList<>(res.bars().size());
        for (Bar b : res.bars()) {
            out.add(new HistoryPoint(b.timestamp().toLocalDate().toString(), b.close()));
        }
        return ResponseEntity.ok(out);
    }

    /**
     * GET /api/quote/candles?symbol=AAPL&timeframe=D1&days=200
     * 차트용 OHLCV 캔들 반환. timeframe은 M1/M5/M15/H1/D1/W1 등.
     *
     * 분봉은 데이터 제공자 제약으로 최근 구간만 조회된다(Yahoo 기준 1분봉 약 7일).
     */
    @GetMapping("/candles")
    public ResponseEntity<CandleResponse> candles(
            @RequestParam String symbol,
            @RequestParam(defaultValue = "D1") String timeframe,
            @RequestParam(defaultValue = "200") int days
    ) {
        Timeframe tf = Timeframe.from(timeframe);
        if (tf == null) {
            throw new IllegalArgumentException("지원하지 않는 timeframe: " + timeframe);
        }
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(Math.max(1, Math.min(days, 3650)));

        var res = marketDataService.load(symbol, tf, start, end);
        List<Candle> out = new ArrayList<>(res.bars().size());
        for (Bar b : res.bars()) {
            out.add(new Candle(b.timestamp().toString(), b.open(), b.high(), b.low(), b.close(), b.volume()));
        }
        return ResponseEntity.ok(new CandleResponse(
                symbol.trim().toUpperCase(), tf.name(), res.dataSource(), out));
    }

    public record Candle(String timestamp, double open, double high, double low, double close, long volume) {}
    public record CandleResponse(String symbol, String timeframe, String dataSource, List<Candle> candles) {}

    /**
     * GET /api/quote/priceAt?symbol=AAPL&date=2023-05-16
     * 특정 일자 종가 (매수가 자동 채움용). 해당일 데이터 없으면 가장 가까운 직전 영업일 종가.
     */
    @GetMapping("/priceAt")
    public ResponseEntity<PriceAt> priceAt(
            @RequestParam String symbol,
            @RequestParam String date
    ) {
        LocalDate d = LocalDate.parse(date);
        LocalDate from = d.minusDays(14);
        LocalDate to = d.plusDays(1);
        var res = marketDataService.load(symbol, Timeframe.D1, from, to);
        if (res.bars().isEmpty()) {
            return ResponseEntity.ok(new PriceAt(symbol, null, 0.0));
        }
        Bar pick = null;
        for (Bar b : res.bars()) {
            if (!b.timestamp().toLocalDate().isAfter(d)) pick = b;
        }
        if (pick == null) pick = res.bars().get(0);
        return ResponseEntity.ok(new PriceAt(symbol, pick.timestamp().toLocalDate().toString(), pick.close()));
    }

    public record LatestQuote(String symbol, String date, double close, double changePct) {}
    public record HistoryPoint(String date, double close) {}
    public record PriceAt(String symbol, String date, double close) {}
}
