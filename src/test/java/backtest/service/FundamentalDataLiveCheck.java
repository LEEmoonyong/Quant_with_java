package backtest.service;

import backtest.engine.data.FundamentalSeries;
import backtest.engine.data.ValuationLookup;
import backtest.service.data.fmp.FmpFundamentalsClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 실제 FMP 를 호출해 TTM/PER 을 눈으로 확인하는 <b>수동</b> 점검.
 *
 * <p>평소에는 돌지 않는다. 무료 플랜은 호출 수가 빠듯해서 자동으로 돌리면 유량이 마른다.
 * 필요할 때만 이렇게 실행한다 (환경변수 {@code FMP_API_KEY} 필요, 호출 2회):
 *
 * <pre>
 * ./mvnw -o test -Dtest=FundamentalDataLiveCheck -Dfmp.live=true
 * </pre>
 *
 * <p>확인 기준: AAPL 최근 시점 PER(주가 230 가정)이 <b>26 근처</b>여야 한다.
 * 9~10 이 나오면 연간 EPS 가 다시 분기 합에 섞여 들어간 것이다.
 */
@EnabledIfSystemProperty(named = "fmp.live", matches = "true")
class FundamentalDataLiveCheck {

    private static final double ASSUMED_PRICE = 230.0;

    @Test
    @DisplayName("AAPL 실데이터로 TTM/PER 출력")
    void printAaplTtm() {
        String key = System.getenv("FMP_API_KEY");
        assertFalse(key == null || key.isBlank(), "FMP_API_KEY 가 필요합니다.");

        FmpFundamentalsClient client = new FmpFundamentalsClient(null, null, key);
        FmpFundamentalsClient.EpsHistory h = client.fetchEpsHistory("AAPL");

        System.out.println("=== FMP 원본 ===");
        System.out.println("분기 " + h.quarterly().size() + "건");
        h.quarterly().forEach(p -> System.out.printf("   %s  %.2f%n", p.asOfDate(), p.eps()));
        System.out.println("연간 " + h.annual().size() + "건");
        h.annual().forEach(p -> System.out.printf("   %s  %.2f%n", p.asOfDate(), p.eps()));

        List<FundamentalSeries.Point> ttm = FundamentalDataService.toTtm(h);
        System.out.println();
        System.out.printf("=== 산출 TTM (PER 은 주가 %.0f 가정) ===%n", ASSUMED_PRICE);
        System.out.printf("%-12s %8s  %-12s %7s  %s%n", "시점", "TTM", "공시간주일", "PER", "근거");
        for (FundamentalSeries.Point p : ttm) {
            long quartersUpTo = h.quarterly().stream()
                    .filter(q -> !q.asOfDate().isAfter(p.asOfDate())).count();
            String basis = quartersUpTo >= 4 ? "분기 4개 합" : "연간 그대로";
            System.out.printf("%-12s %8.2f  %-12s %7.1f  %s%n",
                    p.asOfDate(), p.value(), p.availableFrom(), ASSUMED_PRICE / p.value(), basis);
        }

        FundamentalDataService svc = new FundamentalDataService(client, 30);
        ValuationLookup v = svc.lookupFor("AAPL", null, null);
        LocalDate today = LocalDate.now();
        System.out.println();
        System.out.println("=== 오늘(" + today + ") 기준 조회 ===");
        System.out.println("EPS(TTM) = " + v.eps(today));
        System.out.println("PER      = " + v.per(today, ASSUMED_PRICE));
    }
}
