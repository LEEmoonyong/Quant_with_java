# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 프로젝트 개요

Java(Spring Boot) + React 주식 백테스팅 엔진. 백엔드와 프론트엔드가 **하나의 실행 JAR**로 묶여
`java -jar run/quant-with-java.jar` 한 줄로 웹 UI와 API가 함께 뜬다. 한국투자증권(KIS) 실계좌
연동 기능도 포함한다.

## 명령어

```bash
# 백엔드 컴파일 (빠른 확인)
./mvnw -o compile -q

# 전체 테스트 (80개)
./mvnw -o test

# 단일 테스트 클래스
./mvnw -o test -Dtest=BacktestEngineTest

# 단일 테스트 메서드
./mvnw -o test -Dtest=BacktestEngineTest#메서드명

# JAR 빌드 → target/java-backtest-1.0.0.jar
./mvnw -o package

# 프론트엔드 (frontend/ 디렉터리에서)
npx tsc --noEmit      # 타입체크 — 린터가 따로 없으므로 이것이 검증 수단
npx vite build        # → frontend/dist
npm run dev           # 개발 서버 :5173, /api는 :8080으로 프록시
```

`-o`(오프라인)를 붙이면 Maven이 매번 원격 저장소를 확인하지 않아 빠르다.

### 변경 사항을 배포본에 반영하기

프론트를 고쳤다면 **반드시 `vite build`를 먼저** 해야 한다. Maven은
`skip.frontend=true`(기본값)일 때 이미 빌드된 `frontend/dist`를 그대로 JAR에 넣는다.

```bash
cd frontend && npx vite build && cd ..
./mvnw -o package
cp target/java-backtest-1.0.0.jar run/quant-with-java.jar
```

`run/quant-with-java.jar`가 배포본이다. `target/`의 JAR을 여기로 복사하지 않으면
실행 중인 앱에 변경이 반영되지 않는다.

## 아키텍처

### 비표준 Maven 레이아웃

`pom.xml`에서 `<sourceDirectory>src</sourceDirectory>`로 지정되어 있다.
소스는 `src/backtest/...`(= `src/main/java` 아님), 테스트는 `src/test/java/backtest/...`에 있고,
`maven-compiler-plugin`이 메인 컴파일에서 `src/test/**`를 제외한다.

### 백엔드 계층

```
backtest.engine       백테스트 엔진 (순수 도메인, Spring 의존 없음)
  ├─ rule             EntryRule / ExitRule / Filter 인터페이스와 구현
  ├─ indicator        지표 계산 + 캐시
  ├─ risk, sizing     리스크 룰, 포지션 사이징
  ├─ bias             LookAheadGuard 등 편향 방지
  └─ data             Timeframe, ValuationLookup, FundamentalSeries
backtest.builder      UserStrategyDefinition → Strategy 변환 (StrategyBuilder)
backtest.api          REST 컨트롤러 + 서비스
backtest.service      시장/재무 데이터 로딩 계층
backtest.trading      실매매 (주문 제안·승인, KIS 연동)
```

**의존성 방향 규칙**: `backtest.trading`은 `backtest.engine`을 import하지 않는다.
백테스트는 "주문이 항상 체결된다"고 가정하지만 실매매는 거부·부분체결·지연이 있어
섞으면 위험하다. 두 세계를 잇는 유일한 지점은 `api.service.StrategyProposalService`다.

### 전략이 만들어지는 흐름

```
프론트 위저드 → UserStrategyRequestDto → UserStrategyDefinition (JSON 저장)
                                              ↓ StrategyBuilder.fromDefinition()
                                         ComposedStrategy (EntryRule + ExitRule + Filter)
                                              ↓ BacktestEngine.run()
                                         BacktestResult
```

`RuleEngine`(api.service)이 `RuleDefinition`의 `indicator` 문자열을 실제 Rule 객체로 매핑한다.
지표를 추가하려면 **백엔드 `RuleEngine`과 프론트 `config/indicatorSchema.ts` 양쪽**을 고쳐야 한다.

### TA-Lib 호환 지표 (`TALIB:` 접두어)

`indicator`가 `TALIB:`로 시작하면 `backtest.engine.talib.Ta`(TA-Lib 호환 160함수)로 간다.
이쪽은 **함수를 추가할 일이 없다** — 파이썬 TA-Lib 전체가 이미 들어와 있고, 목록·UI·문서는
`tools/talib/*.py`가 TA-Lib 자체에서 뽑아 생성한다. 손으로 목록을 고치지 말 것.

접두어 없는 기존 이름(`RSI`, `CCI` 등)은 **예전 계산식 그대로**다. 값이 TA-Lib과 다른 것이
여럿 있으니 섞어 쓰면 안 된다. 차이 목록과 사용법은 `docs/TALIB_COMPATIBILITY.md` 참고.

Rule은 **선택 사항**이다. 없으면 `AlwaysEntryRule`/`NeverExitRule`이 적용되어
"조건 없이 매수 후 보유"가 된다.

### 시장 데이터 — Provider 플러그인

`MarketDataProvider` 구현체를 `MarketDataService`가 `priority()` 오름차순으로 시도한다.
앞 provider가 빈 결과를 주면 다음으로 폴백한다.

| Provider | priority | 비고 |
|---|---|---|
| `KisMarketDataProvider` | 5 | 해외주식 **일봉만**. 앱키 미설정 시 자동 비활성 |
| `ExternalApiMarketDataProvider` | 10 | Yahoo(기본) / Alpha Vantage. 분봉은 여기로 폴백 |
| `SampleMarketDataProvider` | 900 | 합성 데이터. `market.data.allow-synthetic-fallback=false`면 미사용 |

KIS는 **초당 호출 제한**이 있어 `KisOverseasPriceClient`가 페이지 간 간격(600ms)과
`EGW00201` 백오프 재시도를 넣어두었다. 100건씩 나눠 받으므로 몇 년치 조회는 수 초 걸린다.

KIS `MODP=0`(원주가)이 Yahoo `close`와, `MODP=1`이 `adjclose`와 일치한다.
두 provider의 시세가 어긋나지 않도록 **`MODP=0`으로 맞춰져 있다**.

### 기업가치(PER) — 시간에 따라 변하는 지표

PER은 `주가 ÷ EPS(TTM)`로 **봉마다 계산**되므로 진입/청산 타이밍 조건으로 쓸 수 있다.
`FundamentalDataService`(FMP API)가 EPS 시계열을 가져오고, `FundamentalSeries`가
공시 지연 45일을 적용해 **look-ahead bias를 차단**한다.

TTM 규칙: **분기 4개의 합**이 원칙이고, 분기가 모자란 과거 구간은 **연간 EPS를 그대로** 쓴다.
연간 EPS는 그 자체가 이미 1년치라 더하면 안 된다 — 분기와 섞어 4개를 더하면 실제의 4배가 되고,
PER이 1/4로 나와 고평가 구간이 저평가로 읽힌다. 그래서 `FmpFundamentalsClient`는 분기와 연간을
`EpsHistory` 로 **분리해서** 돌려준다. 한 목록으로 합치지 말 것.

FMP 무료 플랜은 요청당 최근 5분기까지만 주고, 일부 종목(DELL 등)은 402로 막힌다.
데이터가 없으면 지표가 `null`이 되어 조건이 **미충족 처리**된다(진입하지 않음).

### AI 데스크 (`backtest.desk`)

리서치·리스크·PM 을 Claude 에이전트로 두고 **최종 투자 결정은 사람(CIO)이 한다**.
`ANTHROPIC_API_KEY` 가 없으면 데스크만 꺼지고 앱은 그대로 뜬다.

**★ 손대기 전에 알아야 하는 한 가지:** 에이전트는 `CIO_APPROVED` 단계를 만들 수 없다.
프롬프트로 막는 것이 아니라 `StageTransitions` 가 "누가 하는가"를 함께 보기 때문이다 —
`DeskService` 의 에이전트 메서드가 `DeskActor.CIO` 를 넘기지 않는 한 성립한다.
그 한 줄을 어기면 나머지 안전장치가 전부 의미를 잃는다. 설계는 `docs/AI_DESK.md`,
근거는 집행기 쪽 `docs/DECISIONS.md` D-022.

### ★ 실매매 경로는 내려갔다 — 주문 집행은 파이썬 집행기가 한다

`kis.trading.retired`(기본 `true`)가 **전송을 막는다.** 제안 생성·조회·거부는 그대로 돈다.
같은 KIS 계좌에 주문을 낼 수 있는 시스템이 둘이면 서로의 포지션을 모른 채 움직이기
때문이다 — 각자의 안전장치는 그 상황을 못 막는다. 코드는 지우지 않았다.

전략은 여기서 고르고, **집행** 탭에서 파이썬 집행기(`D:/USER/Quant`)로 보낸 뒤,
자동매매 시작은 집행기 화면에서 사람이 한다. 설계·사용법은
`docs/PYTHON_EXECUTOR_BRIDGE.md`, 근거는 집행기 쪽 `docs/DECISIONS.md` D-021.

아래 안전장치들은 `retired=false` 로 되돌렸을 때의 이야기다.

### (내려가기 전) 실매매 — 절대 자동 전송하지 않음

주문은 `제안(PENDING) → 사용자 승인 → 전송` 2단계다. 안전장치가 겹겹이 있다:

| 설정 | 기본값 | 역할 |
|---|---|---|
| `kis.trading.env` | `mock` | `real`로 명시해야 실전 서버 |
| `kis.trading.enabled` | `false` | 승인해도 전송 차단 |
| `kis.trading.max-order-amount` | 1000000 | 초과 시 승인 거부 |

이 값들은 `${KIS_TRADING_ENV:mock}` 형태로 **환경변수에서 읽는다**. 파일 기본값을 안전한 쪽에
두어, 설정 없이 배포본을 실행하면 실주문이 나갈 수 없다. 이 설계를 무너뜨리지 말 것.

`AutoTradeRegistry`의 종목별 ON/OFF는 "자동매매 대상 표시"일 뿐 **자동 전송을 켜지 않는다**.

### 프론트엔드

- 라우팅: `App.tsx`. 새 라우트를 추가하면 **백엔드 `SpaForwardController`의 경로 목록에도
  추가**해야 한다. 하드코딩된 목록이라 빠뜨리면 직접 접속 시 500이 난다.
- API 호출은 전부 `src/api.ts`의 `api` 객체를 통한다.
- 차트는 `lightweight-charts`, 통계 그래프는 `recharts`.
- 차트 지표 계산은 `utils/indicators.ts`(프론트 자체 계산 — 백엔드 IndicatorService와 별개).
- 린터가 없으므로 `npx tsc --noEmit`이 유일한 정적 검증이다.

### 데이터 저장

전략·시그널은 DB 없이 **실행 위치 기준 상대경로**에 JSON으로 저장된다
(`strategies/user/*.json`, `signals/*.json`). 그래서 `run/`에서 실행하면 `run/strategies/`가
생기고, 프로젝트 루트에서 `spring-boot:run` 하면 루트에 생긴다. 개발 중 만든 테스트
전략이 배포본에 섞이지 않도록 주의.

## 자격증명

앱키·계좌번호는 코드나 `application.properties`에 평문으로 넣지 않는다.
`${KIS_APP_KEY:}` 처럼 환경변수 참조만 두고, 실제 값은 사용자 환경변수로 관리한다
(`KIS_APP_KEY`, `KIS_APP_SECRET`, `KIS_ACCOUNT_NO`, `FMP_API_KEY`).
제출용 zip을 만들 때 이 값들이 섞여 들어가지 않아야 한다.

## 참고 문서

`docs/`에 설계 문서 36개가 있다. 특히:
- `ARCHITECTURE.md` — 엔진 클래스 관계도와 실행 흐름
- `PYTHON_EXECUTOR_BRIDGE.md` — **집행기 연동. 집행 탭을 건드리기 전에 반드시**
- `AI_DESK.md` — **AI 데스크(backtest.desk)를 건드리기 전에 반드시.** 결재선과 안전장치
- `LIVE_TRADING_DESIGN.md` — 실매매 안전장치 설계 근거 (경로는 내려갔다)
- `BACKTEST_BIAS_PREVENTION.md` — look-ahead 방지 원칙
- `실행방법.md` — 실행·API 키 설정 방법
