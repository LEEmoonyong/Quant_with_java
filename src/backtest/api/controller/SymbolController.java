package backtest.api.controller;

import backtest.service.YahooSymbolSearchService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 종목 검색 API. Yahoo Finance 연동으로 NASDAQ, NYSE 등 전 세계 종목 검색.
 */
@RestController
@RequestMapping("/api/symbols")
public class SymbolController {

    private final YahooSymbolSearchService searchService;

    public SymbolController(YahooSymbolSearchService searchService) {
        this.searchService = searchService;
    }

    /**
     * GET /api/symbols/search?q=apple
     * 알파벳/한글 입력 시 연관 티커 + 종목명 반환.
     */
    @GetMapping("/search")
    public ResponseEntity<List<SymbolInfo>> search(@RequestParam(defaultValue = "") String q,
                                                   @RequestParam(defaultValue = "30") int limit) {
        String query = (q != null ? q : "").trim();
        List<YahooSymbolSearchService.SymbolSearchResult> results = searchService.search(query, Math.min(limit, 50));
        List<SymbolInfo> list = results.stream()
                .map(r -> new SymbolInfo(r.ticker(), r.name(), r.exchange()))
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    /**
     * GET /api/symbols - 검색어 없으면 인기 종목 일부 반환.
     */
    @GetMapping
    public ResponseEntity<List<SymbolInfo>> list() {
        List<YahooSymbolSearchService.SymbolSearchResult> results = searchService.search("a", 20);
        List<SymbolInfo> list = results.stream()
                .map(r -> new SymbolInfo(r.ticker(), r.name(), r.exchange()))
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    public record SymbolInfo(String ticker, String name, String exchange) {
        public SymbolInfo(String ticker, String name) {
            this(ticker, name, null);
        }
    }
}
