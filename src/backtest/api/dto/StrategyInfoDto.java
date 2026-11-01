package backtest.api.dto;

import java.util.List;

/**
 * GET /api/strategies 응답 - 전략 목록 항목 DTO.
 * @param source "builtin" | "user"
 */
public record StrategyInfoDto(
        String id,
        String name,
        String description,
        List<String> paramNames,
        String source
) {
    public StrategyInfoDto(String id, String name, String description, List<String> paramNames) {
        this(id, name, description, paramNames, "builtin");
    }
}
