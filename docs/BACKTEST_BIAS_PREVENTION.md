**$env:JAVA_HOME = "C:\Program Files\Java\jdk-20"**
**.\mvnw.cmd spring-boot:run**
**cmd /c "set MAVEN_BATCH_ECHO=& set MAVEN_BATCH_PAUSE=& set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot& set PATH=%JAVA_HOME%\bin;%PATH%& mvnw.cmd -DskipTests spring-boot:run"**


# 백테스트 편향 방지 설계
## 1. 개요

백테스트 결과가 과대평가되는 주요 원인 6가지를 엔진 수준에서 구조적으로 방지한다.

---

## 2. 편향별 설명 및 방지 방안

### 2.1 Look-Ahead Bias (사후확신 편향)

**설명**: 전략이 "아직 알 수 없는 미래 데이터"를 사용하는 경우. 예: bar[i] 시점에 bar[i+1].close() 참조.

**방지**:
- `StrategyContext`가 `currentIndex` 이후 bar 접근 불가하도록 제한
- `ctx.visibleBars()` = bars[0..currentIndex]만 반환 (미래 데이터 차단)
- `ctx.subBars(from, to)` 호출 시 `to > currentIndex+1`이면 예외

**체크리스트**:
- [ ] 지표 계산 시 `toExclusive <= currentIndex+1` 만 사용
- [ ] 신호 생성 시 `currentBar()` 외 미래 bar 접근 금지
- [ ] `visibleBars()` 사용 권장

---

### 2.2 Survivorship Bias (생존자 편향)

**설명**: 상장폐지·합병 등으로 사라진 종목을 제외하면 수익이 과대평가됨.

**방지**:
- `Bar`에 `symbol`, `isDelisted`, `delistDate` 메타데이터 추가 (또는 `BarMetadata`)
- `SymbolBar` 래퍼: symbol + bar + delist 여부
- 상장폐지 봉 도달 시: 포지션 강제 청산, 손실 반영
- 유니버스 구성 시 상장폐지 종목 포함 옵션

**체크리스트**:
- [ ] 데이터셋에 상장폐지 종목 포함 여부 확인
- [ ] `BarMetadata.isLastBar()` 또는 `isDelisted` 처리
- [ ] 엔진이 delist 봉에서 자동 청산

---

### 2.3 Data Snooping (데이터 스누핑)

**설명**: 같은 데이터를 반복 실험하다 "우연히 잘 맞는" 전략을 발견함.

**방지**:
- **Train/Test Split**: 데이터를 in-sample / out-of-sample 구간으로 분리
- **Walk-Forward**: 롤링 기간으로 train→test 반복
- **Data Cutoff**: `BacktestRange`로 시작/종료 인덱스 또는 날짜 지정
- 파라미터 최적화는 train 구간만 사용, test는 1회만 평가

**체크리스트**:
- [ ] `BacktestRange`로 test 구간 고정
- [ ] 최적화 시 test 구간 미사용
- [ ] Out-of-sample 성과 별도 보고

---

### 2.4 Overfitting (과적합)

**설명**: 역사 데이터에 과도하게 맞춘 전략이 실전에서 실패.

**방지**:
- Train/Test 분리 (위와 동일)
- 파라미터 수 최소화, 단순 전략 우선
- Walk-Forward로 기간별 안정성 검증
- `BacktestResult`에 in-sample / out-of-sample 지표 분리 보고

**체크리스트**:
- [ ] Train/test 분할 비율 명시 (예: 70/30)
- [ ] Test 구간 성과만 최종 판단
- [ ] 파라미터 그리드 시 test 미노출

---

### 2.5 Execution Bias (체결 편향)

**설명**: 신호 시점과 실제 체결 시점/가격이 다름을 무시.

**방지**:
- **ExecutionTiming**:
  - `SAME_BAR_CLOSE`: 신호 bar의 종가 체결 (낙관적, 현재 기본값)
  - `NEXT_BAR_OPEN`: 다음 bar 시가 체결 (보수적, 권장)
- 신호 bar[i] → 체결 bar[i+1].open (다음 봉 시가)
- 슬리피지·수수료 필수 적용

**체크리스트**:
- [ ] `ExecutionTiming.NEXT_BAR_OPEN` 사용 권장
- [ ] 슬리피지·수수료 0 금지 옵션
- [ ] 체결가 = 시가/종가 중 설정값 사용

---

### 2.6 Unrealistic Fill Assumptions (비현실적 체결 가정)

**설명**: "종가에 전량 체결" 등 현실에서 불가능한 가정.

**방지**:
- 체결가: 시가/종가 중 선택 (NEXT_BAR_OPEN → 다음 봉 시가)
- 거래량 한도: `volumeFillLimitPct` (봉 거래량의 N%까지만 체결)
- 최소 슬리피지 bps 설정
- 대량 주문 시 가격 임팩트 모델 (선택)

**체크리스트**:
- [ ] `volumeFillLimitPct` 적용 (기본 0.1 = 10%)
- [ ] 슬리피지 0 허용 여부 설정
- [ ] 체결 실패(거래량 부족) 시 부분 체결 또는 미체결 처리

---

## 3. 편향 방지 체크리스트 (엔진 사용 시)

| # | 항목 | 적용 방법 |
|---|------|----------|
| 1 | Look-ahead 방지 | `BiasPreventionConfig.conservative()` 또는 `enforceLookAheadGuard=true` |
| 2 | Survivorship | `List<BarMetadata>` 전달, `isLastBar()` 인 봉에서 강제 청산 |
| 3 | Data snooping | `BacktestRange.withTrainRatio()` 또는 `BacktestRange.builder()` 로 test 구간 고정 |
| 4 | Overfitting | Train 구간만 최적화, test 구간은 1회만 평가 |
| 5 | Execution bias | `ExecutionTiming.NEXT_BAR_OPEN` (다음 봉 시가 체결) |
| 6 | Unrealistic fill | `volumeFillLimitPct` 설정, `allowZeroSlippage=false` |

---

## 4. 구현 구조

```
backtest.engine/
├── bias/                          # 편향 방지
│   ├── BacktestRange.java         # startIndex, endIndex, trainEndIndex
│   ├── LookAheadGuard.java        # visibleBars, subBars 검증
│   └── BiasPreventionConfig.java  # 편향 방지 옵션 집합
├── BarMetadata.java               # symbol, isDelisted, isLastBar
├── SymbolBar.java                 # symbol + bar + metadata
├── BacktestConfig.java            # + executionTiming, biasPrevention, volumeFillLimitPct
├── StrategyContext.java           # visibleBars(), look-ahead 검증
└── BacktestEngine.java            # ExecutionTiming, data cutoff, delist 처리
```

---

## 5. 시그널 생성 시점 vs 체결 시점

| 시점 | 신호 생성 | 체결 (SAME_BAR_CLOSE) | 체결 (NEXT_BAR_OPEN) |
|------|----------|------------------------|----------------------|
| Bar i | bar[i] 종료 시점 (close 확정 후) | bar[i].close | bar[i+1].open |
| 데이터 사용 | bars[0..i] | bar[i].close | bar[i+1].open |

**원칙**: 신호는 bar[i]의 close가 확정된 **이후**에만 생성. 즉, bar[i] 시점의 `getSignal(ctx)` 호출 시 사용 가능한 데이터는 bars[0..i]까지.

---

## 6. 데이터 컷오프

```java
BacktestRange range = BacktestRange.builder()
    .startIndex(0)
    .endIndex(bars.size() - 1)
    .trainEndIndex((int)(bars.size() * 0.7))  // 70% train
    .build();
```

- `startIndex` ~ `endIndex`: 백테스트 수행 구간
- `trainEndIndex`: in-sample 끝. test 구간 = trainEndIndex+1 ~ endIndex
- 날짜 기반: `startDate`, `endDate`, `trainEndDate` (bars가 날짜순 정렬 가정)

---

## 7. 상장폐지 종목 처리

```java
// BarMetadata
record BarMetadata(String symbol, boolean isDelisted, boolean isLastBar)

// SymbolBar
record SymbolBar(String symbol, Bar bar, BarMetadata metadata)

// 엔진 동작
// - bar가 isLastBar (상장폐지 마지막 봉)이면:
//   - 포지션 보유 시 해당 bar 종가로 강제 청산
//   - 이후 해당 symbol bar 없음
```

---

## 8. volumeFillLimitPct (거래량 한도)

`executeLongEntry` / `executeShortEntry`에서 `maxQty`를 다음으로 제한:

```
maxQty = min(자본 기반 수량, floor(bar.volume() * volumeFillLimitPct))
```

- `volumeFillLimitPct = 0.1` (10%): 봉 거래량의 10%까지만 체결
- `volumeFillLimitPct = 1.0`: 제한 없음 (legacy)

## 9. Train/Test 성과 분리

`BacktestRange`로 train/test 분할 시 `BacktestResult.trainTestMetrics()` 제공:

```java
BacktestRange range = BacktestRange.withTrainRatio(bars.size(), 0.7);
BacktestResult result = engine.run(strategy, bars, null, range, null);

result.trainTestMetrics().ifPresent(tt -> {
    System.out.println("Train 수익률: " + tt.train().totalReturnPct() + "%");
    System.out.println("Test 수익률: " + tt.test().totalReturnPct() + "%");
});
```

## 10. 사용 예

```java
// 보수적 설정 (편향 방지 강화)
BacktestConfig config = BacktestConfig.conservative();
BacktestEngine engine = new BacktestEngine(config);

// Train/Test 분할 (70% train, 30% test)
BacktestRange range = BacktestRange.withTrainRatio(bars.size(), 0.7);
BacktestResult result = engine.run(strategy, bars, indicatorService, range, null);

// 상장폐지 종목 포함
List<BarMetadata> metadata = new ArrayList<>();
for (int i = 0; i < bars.size(); i++) {
    metadata.add(i == bars.size() - 1
            ? BarMetadata.delisted("SYMBOL", bars.get(i).timestamp())
            : BarMetadata.of("SYMBOL"));
}
engine.run(strategy, bars, null, null, metadata);
```
