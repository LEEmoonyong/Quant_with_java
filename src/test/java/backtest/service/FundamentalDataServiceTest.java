package backtest.service;

import backtest.engine.data.FundamentalSeries;
import backtest.engine.data.ValuationLookup;
import backtest.service.data.fmp.FmpFundamentalsClient;
import backtest.service.data.fmp.FmpFundamentalsClient.EpsHistory;
import backtest.service.data.fmp.FmpFundamentalsClient.EpsPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EPS(TTM) 산출 검증.
 *
 * <p>고정 데이터는 2026-08-03 AAPL 실측값(FMP 무료 플랜)이다. 네트워크를 타지 않도록
 * {@link FmpFundamentalsClient}를 스텁으로 바꿔 쓴다 — 무료 플랜은 호출 수가 빠듯해서
 * 테스트가 실제 호출을 하면 안 된다.
 *
 * <p>이 테스트가 지키는 핵심: <b>연간 EPS와 분기 EPS를 섞어서 더하지 않는다.</b>
 * 예전 구현은 둘을 한 목록으로 합친 뒤 연속 4개를 더해서, 연간 4개의 합(23.93)을
 * TTM이라고 내놨다. 실제의 약 4배라 PER이 26이어야 할 자리에 9.6이 나왔고,
 * "PER 15 이하면 매수" 같은 저평가 조건이 고평가 구간에서 참이 됐다.
 */
class FundamentalDataServiceTest {

    // --- AAPL 실측 (2026-08-03, FMP 무료 플랜) ---

    private static final List<EpsPoint> AAPL_QUARTERLY = List.of(
            eps("2025-06-28", 1.57),
            eps("2025-09-27", 1.85),   // 회계연도 말 — 연간에도 같은 날짜가 있다
            eps("2025-12-27", 2.84),
            eps("2026-03-28", 2.01),
            eps("2026-06-27", 2.03));

    private static final List<EpsPoint> AAPL_ANNUAL = List.of(
            eps("2021-09-25", 5.61),
            eps("2022-09-24", 6.11),
            eps("2023-09-30", 6.13),
            eps("2024-09-28", 6.08),
            eps("2025-09-27", 7.46));

    private static EpsPoint eps(String date, double value) {
        return new EpsPoint(LocalDate.parse(date), value);
    }

    /** 결과를 날짜->TTM 맵으로. 순서도 보존한다. */
    private static Map<LocalDate, Double> ttm(List<EpsPoint> quarterly, List<EpsPoint> annual) {
        Map<LocalDate, Double> out = new LinkedHashMap<>();
        for (FundamentalSeries.Point p : FundamentalDataService.toTtm(new EpsHistory(quarterly, annual))) {
            out.put(p.asOfDate(), p.value());
        }
        return out;
    }

    private static void assertTtm(Map<LocalDate, Double> actual, String date, double expected) {
        Double v = actual.get(LocalDate.parse(date));
        assertNotNull(v, date + " 시점의 TTM이 있어야 한다. 실제: " + actual);
        assertEquals(expected, v, 1e-9, date + " 시점의 TTM");
    }

    @Nested
    @DisplayName("TTM 산출")
    class Ttm {

        @Test
        @DisplayName("분기 5개만 주면 4개가 모이는 시점부터 2개가 나온다")
        void quarterlyOnly() {
            Map<LocalDate, Double> t = ttm(AAPL_QUARTERLY, List.of());

            assertEquals(2, t.size(), "분기 4개가 모이는 시점부터만 값이 있다. 실제: " + t);
            assertTtm(t, "2026-03-28", 8.27);   // 1.57+1.85+2.84+2.01
            assertTtm(t, "2026-06-27", 8.73);   // 1.85+2.84+2.01+2.03
        }

        @Test
        @DisplayName("연간과 분기를 함께 주어도 둘을 섞어 더하지 않는다")
        void doesNotMixAnnualIntoQuarterlySum() {
            Map<LocalDate, Double> t = ttm(AAPL_QUARTERLY, AAPL_ANNUAL);

            // 예전 결함이 만들던 값들. 하나라도 나오면 다시 섞이고 있는 것이다.
            for (double bad : new double[]{23.93, 19.89, 15.63, 12.34}) {
                assertTrue(t.values().stream().noneMatch(v -> Math.abs(v - bad) < 1e-6),
                        "연간을 합산에 섞은 값 " + bad + " 이 나왔다. 실제: " + t);
            }

            // 과거 구간은 연간을 그대로, 분기 4개가 모인 뒤부터는 분기 합
            assertTtm(t, "2021-09-25", 5.61);
            assertTtm(t, "2022-09-24", 6.11);
            assertTtm(t, "2023-09-30", 6.13);
            assertTtm(t, "2024-09-28", 6.08);
            assertTtm(t, "2025-06-28", 6.08);
            assertTtm(t, "2025-09-27", 7.46);
            assertTtm(t, "2025-12-27", 7.46);
            assertTtm(t, "2026-03-28", 8.27);
            assertTtm(t, "2026-06-27", 8.73);
            assertEquals(9, t.size(), "분기·연간 날짜의 합집합만큼 나와야 한다. 실제: " + t);
        }

        @Test
        @DisplayName("분기가 3개뿐이고 연간이 없으면 TTM이 없다")
        void threeQuartersIsNotEnough() {
            Map<LocalDate, Double> t = ttm(AAPL_QUARTERLY.subList(0, 3), List.of());

            assertTrue(t.isEmpty(),
                    "4분기가 안 되면 있는 것만 더해서 TTM이라고 하면 안 된다. 실제: " + t);
        }

        @Test
        @DisplayName("연간만 있으면 그 값이 그대로 TTM이다 (4개를 더하지 않는다)")
        void annualIsAlreadyTtm() {
            Map<LocalDate, Double> t = ttm(List.of(), AAPL_ANNUAL);

            assertEquals(5, t.size(), "연간 5개면 TTM도 5개. 실제: " + t);
            assertTtm(t, "2021-09-25", 5.61);
            assertTtm(t, "2022-09-24", 6.11);
            assertTtm(t, "2023-09-30", 6.13);
            assertTtm(t, "2024-09-28", 6.08);
            assertTtm(t, "2025-09-27", 7.46);
        }

        @Test
        @DisplayName("같은 날짜에 분기·연간이 겹치면 그 시점 TTM이 분기 하나가 되지 않는다")
        void overlappingDateUsesTtmNotSingleQuarter() {
            Map<LocalDate, Double> t = ttm(AAPL_QUARTERLY, AAPL_ANNUAL);

            // 2025-09-27 은 분기 Q4(1.85)와 연간 FY(7.46)에 모두 있다.
            // 그 시점의 TTM은 7.46 이어야지, 분기 하나(1.85)면 안 된다.
            assertTtm(t, "2025-09-27", 7.46);
        }

        @Test
        @DisplayName("데이터가 없으면 빈 결과")
        void empty() {
            assertTrue(FundamentalDataService.toTtm(EpsHistory.empty()).isEmpty());
            assertTrue(FundamentalDataService.toTtm(null).isEmpty());
        }
    }

    @Nested
    @DisplayName("PER (주가 230 기준)")
    class Per {

        /** 공시 지연 45일이 지난 시점에서 조회해야 값이 보인다. */
        private ValuationLookup lookup() {
            FundamentalDataService service = new FundamentalDataService(
                    stubClient(AAPL_QUARTERLY, AAPL_ANNUAL), 30);
            return service.lookupFor("AAPL", null, null);
        }

        @Test
        @DisplayName("최근 시점 PER은 26 근처다 — 9~10이면 아직 연간이 섞여 있는 것")
        void recentPerIsAround26() {
            ValuationLookup v = lookup();
            // 2026-06-27 + 45일 = 2026-08-11 이후부터 최신 TTM(8.73)이 보인다.
            Double per = v.per(LocalDate.parse("2026-09-01"), 230.0);

            assertNotNull(per, "PER이 계산돼야 한다");
            assertEquals(230.0 / 8.73, per, 1e-9);
            assertTrue(per > 25 && per < 28, "PER은 26 근처여야 한다. 실제: " + per);
        }

        @Test
        @DisplayName("과거 구간은 연간 폴백으로 37~41 범위가 나온다")
        void pastPerUsesAnnualFallback() {
            ValuationLookup v = lookup();
            // 2021-09-25 + 45일 = 2021-11-09
            assertEquals(230.0 / 5.61, v.per(LocalDate.parse("2021-12-01"), 230.0), 1e-9);
            // 2024-09-28 + 45일 = 2024-11-12
            assertEquals(230.0 / 6.08, v.per(LocalDate.parse("2025-01-01"), 230.0), 1e-9);
        }

        @Test
        @DisplayName("첫 공시 이전에는 값이 없다 (look-ahead 차단)")
        void noValueBeforeFirstDisclosure() {
            ValuationLookup v = lookup();
            assertNull(v.eps(LocalDate.parse("2021-10-01")), "결산일 + 45일 이전에는 값이 없어야 한다");
            assertNull(v.per(LocalDate.parse("2021-10-01"), 230.0));
        }

        @Test
        @DisplayName("EPS를 못 받으면 기업가치 조건은 미충족(null)")
        void missingDataYieldsNull() {
            FundamentalDataService service = new FundamentalDataService(
                    stubClient(List.of(), List.of()), 30);
            ValuationLookup v = service.lookupFor("DELL", null, null);

            assertTrue(v.isEmpty());
            assertNull(v.per(LocalDate.parse("2026-09-01"), 230.0));
        }
    }

    /** 네트워크를 타지 않는 스텁. 정해진 데이터만 돌려준다. */
    private static FmpFundamentalsClient stubClient(List<EpsPoint> quarterly, List<EpsPoint> annual) {
        return new FmpFundamentalsClient(null, null, "test-key") {
            @Override
            public EpsHistory fetchEpsHistory(String symbol) {
                return new EpsHistory(quarterly, annual);
            }
        };
    }
}
