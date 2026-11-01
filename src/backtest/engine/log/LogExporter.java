package backtest.engine.log;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * BacktestDebugLog CSV/JSON 내보내기.
 */
public final class LogExporter {

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private LogExporter() {}

    /**
     * CSV로 내보내기. 시트별 파일 또는 단일 파일.
     */
    public static void exportCsv(BacktestDebugLog log, Path dir) throws IOException {
        Files.createDirectories(dir);
        String prefix = sanitizeFileName(log.strategyName());

        exportCsvSignals(log, dir.resolve(prefix + "_signals.csv"));
        exportCsvDecisions(log, dir.resolve(prefix + "_decisions.csv"));
        exportCsvExecutions(log, dir.resolve(prefix + "_executions.csv"));
        exportCsvPositionSizeCalcs(log, dir.resolve(prefix + "_position_size_calcs.csv"));
        exportCsvOrderRejections(log, dir.resolve(prefix + "_order_rejections.csv"));
        exportCsvAssetChanges(log, dir.resolve(prefix + "_asset_changes.csv"));
        exportCsvTrades(log, dir.resolve(prefix + "_trades.csv"));
    }

    /**
     * JSON으로 내보내기.
     */
    public static void exportJson(BacktestDebugLog log, Path path) throws IOException {
        Map<String, Object> root = toMap(log);
        String json = JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
        Files.createDirectories(path.getParent());
        Files.writeString(path, json);
    }

    /**
     * JSON 문자열 반환.
     */
    public static String toJsonString(BacktestDebugLog log) throws JsonProcessingException {
        return JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(toMap(log));
    }

    /**
     * API 응답용 Map 반환.
     */
    public static Map<String, Object> toResponseMap(BacktestDebugLog log) {
        return toMap(log);
    }

    private static void exportCsvSignals(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("barIndex,timestamp,signal,stopLossPct,takeProfitPct,positionSizePct,isShort");
        for (SignalLog s : log.signalLogs()) {
            lines.add(String.join(",",
                    String.valueOf(s.barIndex()),
                    escape(s.timestamp()),
                    s.signal().name(),
                    str(s.stopLossPct()),
                    str(s.takeProfitPct()),
                    str(s.positionSizePct()),
                    String.valueOf(s.isShort())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvDecisions(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("decisionType,reason,barIndex,timestamp,details");
        for (DecisionTrace d : log.decisionTraces()) {
            lines.add(String.join(",", escape(d.decisionType().name()), escape(d.reason()),
                    String.valueOf(d.barIndex()), escape(d.timestamp()), escape(d.details())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvExecutions(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("traceType,barIndex,timestamp,orderType,quantity,execPrice,fee,isEntry");
        for (ExecutionTrace e : log.executionTraces()) {
            String orderType = e.order() != null ? e.order().type().name() : "";
            String qty = e.order() != null ? String.valueOf(e.order().quantity()) : "";
            String execPrice = e.order() != null ? String.valueOf(e.order().executedPrice()) : "";
            String fee = e.order() != null ? String.valueOf(e.order().fee()) : "";
            lines.add(String.join(",", e.traceType().name(), String.valueOf(e.barIndex()), escape(e.timestamp()),
                    orderType, qty, execPrice, fee, String.valueOf(e.isEntry())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvPositionSizeCalcs(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("barIndex,timestamp,availableCash,volumeLimitPct,requestedPositionSizePct,fillPrice,qtyByCash,qtyByVolume,finalQty,constraintApplied");
        for (PositionSizeCalcLog p : log.positionSizeCalcLogs()) {
            lines.add(String.join(",",
                    String.valueOf(p.barIndex()), escape(p.timestamp()),
                    String.valueOf(p.availableCash()), String.valueOf(p.volumeLimitPct()),
                    String.valueOf(p.requestedPositionSizePct()), String.valueOf(p.fillPrice()),
                    String.valueOf(p.qtyByCash()), String.valueOf(p.qtyByVolume()),
                    String.valueOf(p.finalQty()), escape(p.constraintApplied())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvOrderRejections(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("barIndex,timestamp,reason,details");
        for (OrderRejectionLog r : log.orderRejectionLogs()) {
            lines.add(String.join(",", String.valueOf(r.barIndex()), escape(r.timestamp()),
                    r.reason().name(), escape(r.details())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvAssetChanges(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("barIndex,timestamp,reason,cashBefore,cashAfter,equityBefore,equityAfter,delta,details");
        for (AssetChangeLog a : log.assetChangeLogs()) {
            lines.add(String.join(",",
                    String.valueOf(a.barIndex()), escape(a.timestamp()), a.reason().name(),
                    String.valueOf(a.cashBefore()), String.valueOf(a.cashAfter()),
                    String.valueOf(a.equityBefore()), String.valueOf(a.equityAfter()),
                    String.valueOf(a.delta()), escape(a.details())));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static void exportCsvTrades(BacktestDebugLog log, Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("tradeIndex,entryTime,exitTime,side,quantity,pnl,returnPct,entryReason,exitReason");
        for (TradeLog t : log.tradeLogs()) {
            var tr = t.trade();
            String entryReason = t.entryDecision() != null ? t.entryDecision().reason() : "";
            String exitReason = t.exitDecision() != null ? t.exitDecision().reason() : "";
            lines.add(String.join(",",
                    String.valueOf(t.tradeIndex()),
                    escape(tr.entryTime()), escape(tr.exitTime()),
                    tr.entryOrder().isShort() ? "SHORT" : "LONG",
                    String.valueOf(tr.quantity()), String.valueOf(tr.pnl()), String.valueOf(tr.returnPct()),
                    escape(entryReason), escape(exitReason)));
        }
        Files.writeString(path, String.join("\n", lines));
    }

    private static Map<String, Object> toMap(BacktestDebugLog log) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("strategyName", log.strategyName());
        m.put("startTime", log.startTime());
        m.put("endTime", log.endTime());
        m.put("signalLogs", log.signalLogs().stream().map(LogExporter::signalToMap).collect(Collectors.toList()));
        m.put("decisionTraces", log.decisionTraces().stream().map(LogExporter::decisionToMap).collect(Collectors.toList()));
        m.put("executionTraces", log.executionTraces().stream().map(LogExporter::executionToMap).collect(Collectors.toList()));
        m.put("positionSizeCalcLogs", log.positionSizeCalcLogs().stream().map(LogExporter::positionSizeToMap).collect(Collectors.toList()));
        m.put("orderRejectionLogs", log.orderRejectionLogs().stream().map(LogExporter::rejectionToMap).collect(Collectors.toList()));
        m.put("assetChangeLogs", log.assetChangeLogs().stream().map(LogExporter::assetChangeToMap).collect(Collectors.toList()));
        m.put("tradeLogs", log.tradeLogs().stream().map(LogExporter::tradeLogToMap).collect(Collectors.toList()));
        return m;
    }

    private static Map<String, Object> signalToMap(SignalLog s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("barIndex", s.barIndex());
        m.put("timestamp", s.timestamp());
        m.put("signal", s.signal().name());
        m.put("stopLossPct", s.stopLossPct());
        m.put("takeProfitPct", s.takeProfitPct());
        m.put("positionSizePct", s.positionSizePct());
        m.put("isShort", s.isShort());
        return m;
    }

    private static Map<String, Object> decisionToMap(DecisionTrace d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("decisionType", d.decisionType().name());
        m.put("reason", d.reason());
        m.put("barIndex", d.barIndex());
        m.put("timestamp", d.timestamp());
        m.put("details", d.details());
        return m;
    }

    private static Map<String, Object> executionToMap(ExecutionTrace e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("traceType", e.traceType().name());
        m.put("barIndex", e.barIndex());
        m.put("timestamp", e.timestamp());
        m.put("isEntry", e.isEntry());
        if (e.order() != null) {
            m.put("orderType", e.order().type().name());
            m.put("quantity", e.order().quantity());
            m.put("executedPrice", e.order().executedPrice());
            m.put("fee", e.order().fee());
        }
        return m;
    }

    private static Map<String, Object> positionSizeToMap(PositionSizeCalcLog p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("barIndex", p.barIndex());
        m.put("timestamp", p.timestamp());
        m.put("availableCash", p.availableCash());
        m.put("volumeLimitPct", p.volumeLimitPct());
        m.put("requestedPositionSizePct", p.requestedPositionSizePct());
        m.put("fillPrice", p.fillPrice());
        m.put("qtyByCash", p.qtyByCash());
        m.put("qtyByVolume", p.qtyByVolume());
        m.put("finalQty", p.finalQty());
        m.put("constraintApplied", p.constraintApplied());
        return m;
    }

    private static Map<String, Object> rejectionToMap(OrderRejectionLog r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("barIndex", r.barIndex());
        m.put("timestamp", r.timestamp());
        m.put("reason", r.reason().name());
        m.put("details", r.details());
        return m;
    }

    private static Map<String, Object> assetChangeToMap(AssetChangeLog a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("barIndex", a.barIndex());
        m.put("timestamp", a.timestamp());
        m.put("reason", a.reason().name());
        m.put("cashBefore", a.cashBefore());
        m.put("cashAfter", a.cashAfter());
        m.put("equityBefore", a.equityBefore());
        m.put("equityAfter", a.equityAfter());
        m.put("delta", a.delta());
        m.put("details", a.details());
        return m;
    }

    private static Map<String, Object> tradeLogToMap(TradeLog t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tradeIndex", t.tradeIndex());
        m.put("entryTime", t.trade().entryTime());
        m.put("exitTime", t.trade().exitTime());
        m.put("side", t.trade().entryOrder().isShort() ? "SHORT" : "LONG");
        m.put("quantity", t.trade().quantity());
        m.put("pnl", t.trade().pnl());
        m.put("returnPct", t.trade().returnPct());
        m.put("entryDecision", t.entryDecision() != null ? decisionToMap(t.entryDecision()) : null);
        m.put("exitDecision", t.exitDecision() != null ? decisionToMap(t.exitDecision()) : null);
        return m;
    }

    private static String str(Double d) {
        return d == null ? "" : String.valueOf(d);
    }

    private static String escape(Object o) {
        if (o == null) return "";
        String s = o.toString();
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static String sanitizeFileName(String name) {
        return name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
