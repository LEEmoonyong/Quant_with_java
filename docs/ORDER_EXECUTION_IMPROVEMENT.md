# 주문 체결 모델 실전 개선 설계

## 1. 현재 구조 분석

### 1.1 체결 흐름
- **BacktestEngine**: 시장가만 지원. 진입/청산 시 `fillPrice`(시가 또는 종가)에 고정비율 슬리피지 적용
- **Order**: BUY/SELL + price, executedPrice, fee. 실행 유형(MARKET/LIMIT 등) 정보 없음
- **OrderExecutor**: EventDrivenBacktestEngine에서 사용. 동일하게 시장가 + 고정 슬리피지

### 1.2 현재 문제점

| 문제 | 설명 |
|------|------|
| **주문 유형 단일** | 시장가만 지원. LIMIT, STOP, STOP_LIMIT 미구현 |
| **SL/TP 동시 터치** | 같은 봉에서 low≤SL, high≥TP 동시 충족 시 우선순위가 `exitSl ? ... : ...`로 SL 우선. 문서화/설정 없음 |
| **갭 미반영** | 전일 종가 대비 갭 발생 시 stop은 정확한 SL/TP가로 체결한다고 가정. 실전에서는 시초가에 더 불리하게 체결될 수 있음 |
| **거래량 한도 단순** | `min(qtyByCash, volume * volumeFillLimitPct)` 단순 비율. 참여율(participation), 부분 체결 미모델링 |
| **슬리피지 고정** | 종목/유동성 무관 단일 비율. `SlippageModel` 인터페이스 존재하나 엔진에서 미사용 |

---

## 2. 개선 설계

### 2.1 주문 유형 확장

기존 `Order`는 **체결 완료 결과**로 유지. **체결 전 주문 요청**을 표현하는 `OrderRequest` 추가.

```
OrderRequest (신규)
├── executionType: MARKET | LIMIT | STOP | STOP_LIMIT
├── direction: BUY | SELL
├── quantity
├── limitPrice   (LIMIT, STOP_LIMIT용)
├── stopPrice    (STOP, STOP_LIMIT용)
└── sourceSignal (StrategySignal 참조)
```

- **MARKET**: 기존과 동일. fillPrice에 즉시 체결
- **LIMIT**: 가격 도달 시에만 체결. OHLCV 기준: limitPrice가 bar의 high/low 구간에 포함되면 체결
- **STOP**: stopPrice 터치 시 시장가로 전환. 체결가는 stopPrice 또는 (갭 시) open
- **STOP_LIMIT**: stopPrice 터치 시 limitPrice 조건 주문으로 전환

**기존 호환**: StrategySignal → OrderSpec → Order 흐름 유지. 기본은 MARKET. OrderSpec에 executionType, limitPrice, stopPrice 옵션 추가.

### 2.2 SL/TP 동시 터치 우선순위

`SlTpPriority` enum 추가:

| 값 | 의미 | 적용 |
|----|------|------|
| STOP_FIRST | 손절 우선 (현재 동작) | exitSl \|\| exitTp 분기에서 SL 우선 |
| TAKE_PROFIT_FIRST | 익절 우선 | TP 우선 평가 |
| OPEN_PROXIMITY | 시가 근접도 기준 | bar.open이 SL/TP 중 어느 쪽에 더 가까운지로 판단 |

OHLCV만 있을 때 intra-bar 시퀀스를 알 수 없으므로, **정책 선택**으로 처리.

### 2.3 갭 시 Stop 체결가

`StopGapHandling` enum:

| 값 | 의미 |
|----|------|
| EXACT_PRICE | 기존 동작. SL/TP가에 정확히 체결 |
| OPEN_OR_WORSE | 갭으로 인해 불리한 방향이면 시초가 체결 |

**롱 손절**: bar.open < stopLossPrice 이면 갭 하락 → 체결가 = bar.open  
**숏 손절**: bar.open > stopLossPrice 이면 갭 상승 → 체결가 = bar.open  
**익절**: 유리한 방향이므로 EXACT_PRICE 유지 또는 선택적 적용

### 2.4 거래량 기반 체결 한도

`VolumeFillModel` 인터페이스:

```java
public interface VolumeFillModel {
    /**
     * @param bar          체결 봉
     * @param requestedQty 요청 수량
     * @param config       volumeFillLimitPct 등 설정
     * @return 실제 체결 가능 수량
     */
    double fillableQuantity(Bar bar, double requestedQty, FillLimitConfig config);
}
```

- **SimpleVolumeFill** (기존): `min(requestedQty, volume * volumeFillLimitPct)`
- **ParticipationRateFill**: `volume * participationRate` 상한. participationRate를 봉별/유동성별로 조정 가능

### 2.5 유동성별 슬리피지

`SlippageModel`은 이미 존재. 엔진에서 사용하도록 연동.

- **SlippageContext** (신규): symbol, bar.volume(), avgVolume 등 선택적 정보
- **LiquidityTierSlippage** (신규): 거래량 구간별 슬리피지 비율 적용
- BacktestConfig / BiasPreventionConfig에 `SlippageModel` 주입. 기본값은 `FixedRateSlippage(config.slippageRate())`

---

## 3. 수정/추가 파일 목록

| 파일 | 작업 |
|------|------|
| `execution/OrderExecutionType.java` | 기존 유지 (이미 있음) |
| `execution/SlTpPriority.java` | 신규 |
| `execution/StopGapHandling.java` | 신규 |
| `execution/VolumeFillModel.java` | 신규 |
| `execution/SimpleVolumeFill.java` | 신규 |
| `execution/SlippageContext.java` | 신규 |
| `execution/LiquidityTierSlippage.java` | 신규 |
| `order/OrderRequest.java` | 신규 |
| `order/OrderSpec.java` | executionType, limitPrice, stopPrice 필드 추가 |
| `engine/BacktestConfig.java` | executionConfig (SlTpPriority, StopGapHandling, SlippageModel, VolumeFillModel) 추가 |
| `engine/bias/BiasPreventionConfig.java` | 또는 ExecutionConfig 분리 |
| `engine/BacktestEngine.java` | SlTpPriority, StopGapHandling, SlippageModel, VolumeFillModel 적용 |
| `engine/OrderExecutor.java` | 동일 로직 반영 |

---

## 4. 구현 우선순위

1. ✅ SlTpPriority, StopGapHandling (로직 반영 완료)
2. ✅ Stop 갭 처리 (executeExit 경로에서 가격 결정)
3. ✅ SlippageModel 연동 (FixedRateSlippage, LiquidityTierSlippage)
4. ✅ VolumeFillModel (SimpleVolumeFill, 확장 가능 구조)
5. ⏳ OrderRequest/OrderSpec 확장 및 LIMIT/STOP/STOP_LIMIT (2차 예정)

---

## 5. 주의해야 할 한계

| 한계 | 설명 |
|------|------|
| **OHLCV 제약** | Tick 데이터가 없어 intra-bar 시퀀스 모름. SL/TP 동시 터치 시 우선순위는 정책(설정값)으로 결정 |
| **갭 판단** | OPEN_OR_WORSE는 bar.open이 stop 가격을 지났는지로 판단. 전일 종가 대비 갭 여부는 사용하지 않음 |
| **유동성 슬리피지** | LiquidityTierSlippage는 bar.volume()만 사용. 종목별 평균 거래량·시가총액 등은 미반영 |
| **VolumeFillModel** | SimpleVolumeFill만 구현. 참여율(participation rate) 기반 모델은 향후 확장 |
| **역호환성** | executionConfig=null이면 ExecutionConfig.legacy(slippageRate) 사용. 기존 동작 유지 |
