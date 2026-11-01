package backtest.api.service;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 섹터 목록 및 종목 카탈로그 제공.
 * 향후 외부 API로 교체 가능한 구조.
 */
@Service
public class UniverseCatalogService {

    private static final List<String> DEFAULT_SECTORS = List.of(
            "Technology", "Communication Services", "Consumer Cyclical", "Consumer Defensive",
            "Financial Services", "Healthcare", "Industrials", "Energy", "Basic Materials",
            "Real Estate", "Utilities"
    );

    public List<String> getSectors() {
        return DEFAULT_SECTORS;
    }
}
