# 파이썬용 규칙 복사

전략 화면의 **"파이썬용 규칙 복사"** 버튼이 하는 일과, 옮기면서 드러난 문제들.

## 왜 있나

전략은 여기서 고르고 사용자가 파이썬 프로그램에 **손으로 다시 만든다.** 그 "다시 만든 것"이
같은지 확인하는 장치가 없었다. `RSI(14) < 30` 을 파이썬에 `RSI(14) < 70` 으로 잘못 적어도
여기 성적이 "자바 검증됨 · 수익률 35.2%" 로 붙어 자동매매 게이트를 통과했다.
임계값 하나가 뒤집히면 정반대 전략이다.

이제 규칙을 기계가 읽는 JSON 으로 내보내고, 파이썬이 자기 전략과 **대조해서 다르면 거부**한다.

## 쓰는 법

1. 전략 화면에서 전략 옆 **"파이썬용 규칙 복사"**
2. 파이썬 대시보드 → 전략 검증 탭 → **"자바 규칙 JSON"** 칸에 붙여넣기
3. **"규칙 대조됨"** 이 나오면 성공. "규칙이 다르다" 면 양쪽이 나란히 찍히므로 어디가 다른지 보인다

API 로도 받을 수 있다: `GET /api/strategies/user/{id}/python-rules`

## 무엇이 JSON 에 들어가고 무엇이 안 들어가나

| | 어디로 |
|---|---|
| 진입 규칙 | `entry` 묶음 |
| 청산 규칙 | `exit` 묶음 |
| **필터** | `entry` 묶음에 AND 로 합침 — 자바에서도 필터는 진입을 막는 조건이라 뜻이 같다 |
| **보호 청산** (손절·익절·트레일링·보유기간·ATR 계열) | JSON 에 **넣지 않고** 화면에 따로 표시. 파이썬에서는 규칙이 아니라 **티커 설정**이라, 넣으면 "모르는 지표"로 거부당한다 |
| 기업가치 조건(유니버스 선별) | JSON 에 없음. 봉마다 판정하는 규칙이 아니라 종목을 고르는 기준이라 안내문으로만 알린다 |

## 옮길 수 없으면 거부한다

조용히 빼지 않는다. 조용히 빠지면 파이썬 대조는 통과하는데 실제로는 다른 전략이 되고,
그게 이 기능이 막으려던 바로 그 상황이다. 거부하는 경우:

- **규칙이 OR 로 묶여 있다** — 파이썬 규칙 묶음은 전부 AND 다
- **진입/청산 규칙 그룹이 2개 이상** — 그룹 간이 OR 이다. 하나로 합쳐야 옮길 수 있다
- **파이썬에 없는 값** — 예: `highest` 기간 1(최소 2), MACD 의 fast ≥ slow
- **파이썬에 없는 연산자** — `FLIP`, `TOUCH_REBOUND` 등
- **모르는 규칙 id** — 앞으로 자바에만 규칙이 생기면 여기서 걸린다

---

## ★ 대조표와 자바 코드가 어긋나는 자리

`D:\USER\Quant\docs\JAVA_RULE_PARITY.md` 와 `tests/unit/test_java_parity.py` 의 CASES 를
따라 만들다가, **자바 `RuleEngine` 이 실제로 하는 것과 다른 곳**을 여럿 찾았다.

이 변환기는 **자바가 실제로 계산한 것**을 따른다. 자바가 실행하지 않은 조건을 내보내면
"대조됨"이 뜨면서 전략은 달라지기 때문이다. 그래서 아래 항목들은 대조표대로 파이썬에 적은
사용자에게 "규칙이 다르다"가 뜬다 — **그 경보가 맞다.** 파이썬 쪽 전략을 자바에 맞추거나,
대조표와 CASES 를 고쳐야 한다.

| 자바 규칙 | 대조표 | 자바 `RuleEngine` 실제 | 영향 |
|---|---|---|---|
| `RSI` / `RSI_OVERSOLD_REVERSAL` | `rsi(14) < 30` | `requireRebound` 기본 참 → `rsi cross_above 30` **AND** `rsi < 70` | 큼. "30 아래"와 "30 위로 되올라옴"은 사는 자리가 다르다 |
| `BREAKOUT` (`useCloseOnly` 기본 참) | `close > highest(20)` | 거기에 **`highest(20) >= highest(21)`** 도 본다 (저항선이 낮아지지 않았을 것) | 중간. 빠뜨리면 파이썬이 더 자주 산다 |
| `breakoutConfirmPct` | `mult = 1 + pct/100` | `mult = 1 + pct`, 비교도 `>=` | 큼. 0.5 를 넣으면 자바는 1.5배(50%)를 요구한다 |
| `RSI_OVERBOUGHT_EXIT` / `RSI_OVERBOUGHT` | `rsi > 70` | `rsi >= 70` | 작음 (경계에서만) |
| `RSI_DROPS_BELOW` | `rsi < 30` | `rsi cross_below threshold` (기본 50) | 큼 |
| `STOCH_OVERBOUGHT_CROSS` | `stoch.k cross_below 80` | `STOCH_K_MINUS_D cross_below 0` = **`stoch.k cross_below stoch.d`** | 큼 |
| `PRICE_CLOSES_BELOW_SMA` / `PRICE_BELOW_SMA_EXIT` | `close cross_below sma` | `close < sma` | 중간 |
| `PRICE_CLOSES_BELOW_EMA` | `close cross_below ema` | `close < ema` | 중간 |
| `CCI_DROPS_BELOW_100` / `CCI_DROPS_BELOW_ZERO` | `cross_below` | `<` | 중간 |
| `BOLLINGER_MEAN_REVERSION_EXIT` | (진입과 묶여) `cross_above` | `close cross_below bbands.middle` | 큼 (방향이 반대) |

### 자바 쪽 결함으로 보이는 것 — 값을 바꾸지 않고 그대로 내보냈다

- **`ATR_EXPANSION_BREAKOUT` 의 `atrPeriod` 가 무시된다.** 화면은 `atrPeriod` 를 보내는데
  `IndicatorValueHelper` 의 `ATR_RATIO` 는 `period` 를 읽는다(기본 14). 그래서 사용자가
  ATR 기간을 20으로 바꿔도 자바는 14로 계산한다. 내보내기도 **14** 로 적는다 — 자바가
  그 값으로 백테스트했기 때문이다. 고치려면 자바 쪽을 먼저 고치고 백테스트를 다시 돌려야 한다.
- **`breakoutConfirmPct` 가 퍼센트가 아니다.** 화면 라벨은 "확인%" 인데 계산은
  `resistance * (1 + pct)` 다. 기본값이 0 이라 대부분의 전략은 영향이 없다.

### 값은 같은 이름이어도 다를 수 있다

이 변환기는 **어떤 조건인지**를 옮긴다. **지표 값 자체가 같은지**는 다른 문제다.

- `adx` — 자바 기본 ADX 는 Wilder 평활이 아니라 EMA 평활이다 (`docs/TALIB_COMPATIBILITY.md` 참고)
- `atr` — 자바 기본 ATR 은 TR 의 단순 평균이다
- `stoch.d` — 자바는 %D 를 EMA 로, 파이썬(TA-Lib)은 SMA 로 구한다
- 자바 스토캐스틱은 `slowk` 개념이 없어 `dPeriod` 를 `slowk`·`slowd` 에 함께 넣었다

값까지 맞추려면 자바에서 `TALIB:` 접두어 지표를 쓰는 편이 안전하다 — 그쪽은
`TaLibParityTest` 가 파이썬과 1e-9 로 일치하는 것을 검증한다.

---

## 검증

`PythonRuleExporterTest` 가 38개 항목을 본다. 특히 명령서가 짚은 네 가지:

- `CCI_CROSSES_ABOVE_100` 의 기준값이 **-100** 인지
- `offset`/`mult` 이 `args` **밖**에 있는지
- 보호 청산이 JSON 에 **안 들어가는지**
- 차이 지표(`CLOSE_MINUS_SMA` 등)가 두 피연산자 비교로 펴지는지

그리고 실제로 **파이썬 파서에 먹여 봤다.** 대표 전략(진입 23조건 + 청산 7조건)을 내보내
`qus.core.strategy.rules.parse_rules` 에 넣으면 전부 통과한다.

```
entry: rsi(period=14) cross_above 30
entry: sma(period=5) cross_above sma(period=20)
entry: macd.line(fast=12,signal=9,slow=26) cross_above macd.signal(...)
entry: CCI(timeperiod=14) cross_above -100
entry: OBV > OBV[-5]
entry: atr(period=14) > atr(period=14)[-10]×1.5
entry: volume >= avg_volume(period=20)×1.5
entry: double_bottom(...) > 0
entry: CDLDOJI > 0
entry: per < 15
exit : close < lowest(period=20)
...
```
