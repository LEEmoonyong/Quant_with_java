package backtest.api.dto;

/**
 * Industry 목록 조회용 DTO.
 * <p>
 * - sector: 섹터 이름 (예: Technology)
 * - value: 내부 식별용 industry 값 (예: "Semiconductors")
 * - label: 사용자 표시용 이름
 * - source: 'fallback' | 'finviz' 등 카탈로그 소스
 */
public record IndustryDto(
        String sector,
        String value,
        String label,
        String source
) {}

