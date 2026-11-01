# Equity/Drawdown/Monthly Return 계산 수정 요약

## 1. 현재 문제 원인 분석

### 1.1 근본 원인: MarginAccount.getEquity 공식 오류

**기존 공식 (잘못됨):**
```java
equity = cash + Σ(unrealizedPnL)
// 롱: unrealizedPnL = (currentPrice - entryPrice) * quantity - borrowFee
// 숏: unrealizedPnL = (entryPrice - currentPrice) * quantity - borrowFee
```

**문제점:**
- 롱 포지션: `cash = initial - (qty*entry + fee)` 인데, `unrealizedPnL = (current - entry)*qty` 만 더함
- 올바른 equity = `cash + position_market_value` = `cash + qty*current`
- 기존: `cash + (current-entry)*qty` = `cash + qty*current - qty*entry`
- **차이:** `qty*entry` (포지션 원가)가 빠져 있어 **롱 보유 중 equity가 과소계산**됨
- 결과: 포지션 청산 시점에 갑자기 equity가 정상으로 돌아오며 **급등** (예: +500%) → 월별 수익률 -99.2%, +500% 등 비현실적 수치 발생

**숏 포지션:** `cash + (entry-current)*qty` 는 `qty*entry`를 한 번 더 더해 과다계산 가능성 있음. 통일을 위해 포지션 시장가치 기반으로 변경.

### 1.2 잘못된 계산 흐름

1. **체결** → `executeLongEntry`: cash -= cost, position 생성
2. **Equity 계산** → `margin.getEquity(posList, bar.close())`  
   - 기존: `cash + (close - entry)*qty` = 현금 + 미실현 손익만
   - 포지션 시장가치 `qty*close` 가 빠짐
3. **Equity curve** → 매 bar 종료 시 잘못된 equity 저장
4. **청산** → cash += netProceeds, position = null  
   - 이 시점에 equity = cash (정상)
   - 이전 bar까지 equity 과소 → 청산 bar에서 급등
5. **Monthly return** → `(equity[i+1] - equity[i]) / equity[i]`  
   - 분모가 과소해지면 수익률이 비정상적으로 커짐

---

## 2. 수정 설계

### 2.1 올바른 Equity 공식

```
equity = cash + Σ(position_market_value)

롱: position_market_value = quantity × currentPrice
숏: position_market_value = -quantity × currentPrice - borrowFeeAccrued
    (청산 비용 + 차입비를 반영한 부채)
```

### 2.2 수정된 MarginAccount.getEquity

- 롱: `equity += quantity * currentPrice`
- 숏: `equity -= quantity * currentPrice; equity -= borrowFeeAccrued`

---

## 3. 수정 파일 목록

| 파일 | 수정 내용 |
|------|-----------|
| `src/backtest/engine/margin/MarginAccount.java` | getEquity: cash + position market value 기반으로 변경 |
| `src/backtest/engine/PerformanceMetrics.java` | computeMonthlyReturns: prev≤0 스킵, 극단치 방어; calculateMaxDrawdown: peak=0 방어; periodReturns: prev≤0 스킵 |

---

## 4. Equity / Drawdown / Monthly Return 계산 기준

### A. Equity Curve
- 각 시점: `total equity = cash + open positions의 mark-to-market value`
- 롱: `market_value = qty × currentPrice`
- 숏: `market_value = -(qty × currentPrice) - borrowFee`
- 포지션 없으면: `equity = cash`

### B. Drawdown Curve
- `drawdown = (peak - equity) / peak × 100`
- `peak`: 해당 시점까지의 최고 equity (running peak)
- peak ≤ 0 등 비정상이면 해당 구간은 스킵

### C. Monthly Returns
- bar별 수익률: `ret = (equity[i+1] - equity[i]) / equity[i]`
- `prev = equity[i]` ≤ 1e-9 이면 스킵 (분모 0 근접 방지)
- 월별: 같은 월의 bar별 수익률을 compound → `(1+r1)*(1+r2)*... - 1`
- prev ≤ 1e-9 인 bar는 스킵 (분모 0 근접 시 과도한 수익률 방지)

### D. Return Series 일관성
- `periodReturns`, `computeMonthlyReturns`, `calculateMaxDrawdown` 모두 동일한 equity curve 기반
- equity 수정으로 전체가 일관되게 맞춰짐

---

## 5. 프론트 포맷팅

- `EquityChart`: `Math.max(initial * 0.001, v)` 로 표시용 최소값 적용 (차트 로그 스케일/0 방지)
- `DrawdownChart`: `computeDrawdownSeries`에서 peak 대비 하락률 계산, -100% clip
- `MonthlyReturnHeatmap`: 백엔드 `monthlyReturns` 값은 이미 % 단위 (예: 5.0 = 5%) → `formatMonthlyPct`에서 `pct.toFixed(1) + '%'` 로 표시. 중복 % 변환 없음.

---

## 6. 검증 방법

1. **단순 롱 1회**  
   - 초기 10000, 10주 100원 매수 → equity = 10000 - 1000 - fee + 10×close = 9000 - fee + 10×close  
   - close=100 일 때 ≈ 9990 (fee 반영)
2. **청산 후**  
   - equity = cash (포지션 없음), 이전 bar와 비교해 급등이 없어야 함
3. **월별 수익률**  
   - 극단값(-99%, +500% 등)이 사라지고, 해당 월의 실제 수익률에 가깝게 나와야 함
