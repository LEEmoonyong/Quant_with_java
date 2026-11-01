package backtest.api.dto;

/**
 * 기업가치 조건 한 건.
 */
public record ValuationFilterDto(
        String id,
        String metric,
        String operator,
        Double value,
        Double minValue,
        Double maxValue,
        Integer rankN,
        Double weight,
        String sortDirection,
        String nullHandling,
        Boolean enabled
) {
    public ValuationFilterDto {
        if (id == null || id.isBlank()) id = java.util.UUID.randomUUID().toString();
        operator = operator != null ? operator : ">=";
        sortDirection = sortDirection != null ? sortDirection : "asc";
        nullHandling = nullHandling != null ? nullHandling : "exclude";
        enabled = enabled != null ? enabled : true;
    }
}
