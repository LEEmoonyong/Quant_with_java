package backtest.api.dto;

/**
 * POST /api/jobs/backtest, POST /api/jobs/compare 응답.
 */
public record JobSubmitResponseDto(String jobId) {
}
