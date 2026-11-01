package backtest.desk;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 아이디어 JSON 저장소 — {@code ideas/{id}.json}.
 *
 * <p>전략·시그널과 같은 방식이다(DB 없이 실행 위치 기준 상대경로). 그래서 {@code run/} 에서
 * 실행하면 {@code run/ideas/} 가 생긴다.
 *
 * <p><b>단계 전이는 저장소를 거친다.</b> 서비스가 메모리에서 바꾸고 저장을 잊는 실수를
 * 없애려는 것이다 — 결재 이력이 디스크에 없으면 남아 있지 않은 것과 같다.
 */
@Service
public class IdeaStore {

    private static final Logger log = LoggerFactory.getLogger(IdeaStore.class);
    private static final String DIR = "ideas";

    /** 파일명이 되므로 좁게 친다. 경로 구분자가 들어올 여지를 없앤다. */
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    private final ObjectMapper mapper;
    private Path baseDir;

    public IdeaStore() {
        this.mapper = new ObjectMapper()
                // Instant 를 읽고 쓰려면 필요하다. 없으면 저장 시점에 터진다.
                .registerModule(new JavaTimeModule())
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    @PostConstruct
    public void init() {
        baseDir = Path.of(DIR);
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new IllegalStateException("ideas 디렉터리 생성 실패", e);
        }
    }

    /** 테스트가 임시 디렉터리를 넣는 통로. */
    public void useDirectory(Path dir) {
        this.baseDir = dir;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("ideas 디렉터리 생성 실패", e);
        }
    }

    public List<InvestmentIdea> list() {
        if (baseDir == null || !Files.exists(baseDir)) return List.of();
        List<InvestmentIdea> out = new ArrayList<>();
        try (var stream = Files.list(baseDir)) {
            for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                try {
                    out.add(mapper.readValue(p.toFile(), InvestmentIdea.class));
                } catch (Exception e) {
                    // 한 파일이 깨졌다고 목록 전체가 죽으면 화면을 못 연다.
                    log.warn("아이디어 파일을 읽지 못했다: {} ({})", p, e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("아이디어 목록 조회 실패", e);
        }
        out.sort(Comparator.comparing(InvestmentIdea::updatedAt).reversed());
        return out;
    }

    public Optional<InvestmentIdea> find(String id) {
        if (id == null || !ID.matcher(id).matches()) return Optional.empty();
        Path p = baseDir.resolve(id + ".json");
        if (!Files.exists(p)) return Optional.empty();
        try {
            return Optional.of(mapper.readValue(p.toFile(), InvestmentIdea.class));
        } catch (IOException e) {
            log.warn("아이디어를 읽지 못했다: {} ({})", id, e.getMessage());
            return Optional.empty();
        }
    }

    public InvestmentIdea get(String id) {
        return find(id).orElseThrow(
                () -> new IllegalArgumentException("아이디어를 찾을 수 없다: " + id));
    }

    public InvestmentIdea save(InvestmentIdea idea) {
        if (idea.id() == null || !ID.matcher(idea.id()).matches()) {
            throw new IllegalArgumentException(
                    "아이디어 id 는 영문 소문자·숫자·`-`·`_` 만 쓸 수 있다 (파일명이 된다): " + idea.id());
        }
        idea.validate();
        try {
            mapper.writeValue(baseDir.resolve(idea.id() + ".json").toFile(), idea);
        } catch (IOException e) {
            throw new IllegalStateException("아이디어 저장 실패: " + idea.id(), e);
        }
        return idea;
    }

    public void delete(String id) {
        if (id == null || !ID.matcher(id).matches()) return;
        try {
            Files.deleteIfExists(baseDir.resolve(id + ".json"));
        } catch (IOException e) {
            throw new IllegalStateException("아이디어 삭제 실패: " + id, e);
        }
    }
}
