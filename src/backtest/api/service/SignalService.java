package backtest.api.service;

import backtest.api.dto.SignalDefinition;
import backtest.api.dto.SignalRequestDto;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 시그널 JSON 파일 저장/조회. signals/{id}.json
 * 전략과 분리된 별도 저장소 (Jackson 직렬화).
 */
@Service
public class SignalService {

    private static final String DIR = "signals";
    private final ObjectMapper mapper;
    private Path baseDir;

    public SignalService() {
        this.mapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    @PostConstruct
    public void init() {
        baseDir = Path.of(DIR);
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new RuntimeException("signals 디렉터리 생성 실패", e);
        }
    }

    public List<SignalDefinition> list() {
        try {
            if (!Files.exists(baseDir)) return List.of();
            List<SignalDefinition> result = new ArrayList<>();
            try (var stream = Files.list(baseDir)) {
                for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                    try {
                        result.add(mapper.readValue(p.toFile(), SignalDefinition.class));
                    } catch (Exception ignored) { /* skip invalid */ }
                }
            }
            result.sort(Comparator.comparing(
                    (SignalDefinition d) -> d.updatedAt() != null ? d.updatedAt() : "",
                    Comparator.reverseOrder()));
            return result;
        } catch (IOException e) {
            throw new RuntimeException("시그널 목록 조회 실패", e);
        }
    }

    public Optional<SignalDefinition> getById(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        Path p = baseDir.resolve(sanitize(id) + ".json");
        if (!Files.exists(p)) return Optional.empty();
        try {
            return Optional.ofNullable(mapper.readValue(p.toFile(), SignalDefinition.class));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public SignalDefinition create(SignalRequestDto req) {
        String now = Instant.now().toString();
        SignalDefinition def = new SignalDefinition(
                UUID.randomUUID().toString(),
                req.name(),
                req.description(),
                req.valuationStrategyGroups(),
                req.entryRuleGroups(),
                now,
                now
        );
        return write(def);
    }

    public SignalDefinition update(String id, SignalRequestDto req) {
        SignalDefinition prev = getById(id)
                .orElseThrow(() -> new IllegalArgumentException("시그널을 찾을 수 없습니다: " + id));
        SignalDefinition def = new SignalDefinition(
                prev.id(),
                req.name(),
                req.description(),
                req.valuationStrategyGroups(),
                req.entryRuleGroups(),
                prev.createdAt() != null ? prev.createdAt() : Instant.now().toString(),
                Instant.now().toString()
        );
        return write(def);
    }

    public void delete(String id) {
        Path p = baseDir.resolve(sanitize(id) + ".json");
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new RuntimeException("시그널 삭제 실패: " + id, e);
        }
    }

    private SignalDefinition write(SignalDefinition def) {
        Path p = baseDir.resolve(sanitize(def.id()) + ".json");
        try {
            mapper.writeValue(p.toFile(), def);
            return def;
        } catch (IOException e) {
            throw new RuntimeException("시그널 저장 실패", e);
        }
    }

    private String sanitize(String id) {
        return id.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
