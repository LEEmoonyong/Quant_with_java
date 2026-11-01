package backtest.api.dto;

import java.util.List;

/**
 * 백테스트 진단 정보. 신호/체결 분리, warmup·자본 스킵, 거부 사유, 경고 등.
 */
public record BacktestDiagnosticsDto(
        int rawEntrySignalCount,
        int rawExitSignalCount,
        int signalCountEntry,
        int signalCountExit,
        int skippedSignalsByWarmup,
        int skippedSignalsByCapital,
        String fillPolicy,
        String intrabarConflictPolicy,
        List<RejectedEntryDto> recentRejectedEntries,
        List<String> warnings,
        Double initialCapital,
        String positionSizingMode,
        Double positionSizeValue
) {
    public BacktestDiagnosticsDto {
        warnings = warnings != null ? List.copyOf(warnings) : List.of();
        recentRejectedEntries = recentRejectedEntries != null ? List.copyOf(recentRejectedEntries) : List.of();
    }
}
