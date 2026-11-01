package backtest.engine.risk;

import java.util.Map;

/**
 * 종목/섹터별 비중 제공. 집중도 규칙 확장 포인트.
 * 다중 종목·포트폴리오 지원 시 구현하여 RiskContext에 연결.
 */
public interface ConcentrationProvider {

    /**
     * 종목별 포트폴리오 비중 (0~1).
     */
    Map<String, Double> symbolWeights();

    /**
     * 섹터별 포트폴리오 비중 (0~1).
     */
    Map<String, Double> sectorWeights();
}
