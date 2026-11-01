package backtest.api.service;

import backtest.api.dto.BacktestConfigDto;
import backtest.api.dto.BarDto;
import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.walkforward.ParamGrid;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Optimization / WalkForward 공통 DTO → 도메인 변환.
 * bars, config, paramGrid 변환 중복 제거.
 */
@Component
public class BacktestRequestMapper {

    public List<Bar> toBars(List<BarDto> dtos) {
        if (dtos == null) return List.of();
        return dtos.stream()
                .map(b -> new Bar(b.timestamp(), b.open(), b.high(), b.low(), b.close(), b.volume()))
                .toList();
    }

    public BacktestConfig toConfig(BacktestConfigDto dto) {
        if (dto == null) return BacktestConfig.defaults();
        double taxRate = dto.taxPercent() != null ? dto.taxPercent() / 100.0 : 0.0;
        int warmup = dto.warmupBars() != null && dto.warmupBars() >= 0 ? dto.warmupBars() : 0;
        return new BacktestConfig(dto.initialCapital(), dto.feeRate(), dto.slippageRate(), taxRate,
                dto.leverage(), dto.maintenanceMarginRate(), dto.liquidationMarginLevel(),
                dto.borrowFeeRateAnnual(), 0.02, warmup, dto.positionSizingMode(), dto.positionSizeValue(),
                null, null, null);
    }

    /**
     * Optimization/WalkForward 공통 paramGrid 변환.
     *
     * @param strategyType BUILDER일 때 params.strategyId로 단일 조합 생성
     */
    public ParamGrid toParamGrid(String strategyType, Map<String, List<?>> paramGridMap,
                                 Map<String, Object> params) {
        if ("BUILDER".equalsIgnoreCase(strategyType) && (paramGridMap == null || paramGridMap.isEmpty())) {
            Object strategyId = params != null ? params.get("strategyId") : null;
            if (strategyId != null) {
                return ParamGrid.builder().add("strategyId", List.of(strategyId)).build();
            }
        }
        if (paramGridMap == null || paramGridMap.isEmpty()) return null;

        ParamGrid.Builder b = ParamGrid.builder();
        for (Map.Entry<String, List<?>> e : paramGridMap.entrySet()) {
            List<?> vals = e.getValue();
            if (vals == null || vals.isEmpty()) continue;
            b.add(e.getKey(), new ArrayList<>(vals));
        }
        return b.build();
    }
}
