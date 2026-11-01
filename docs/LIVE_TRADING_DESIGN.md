# 실매매 연동 설계 (KIS 해외주식)

## 왜 백테스트와 분리하는가

백테스트 엔진은 가상의 `MarginAccount`를 굴리며, 주문은 반드시 체결된다고 가정한다.
실매매는 전혀 다른 실패 모드를 갖는다.

| | 백테스트 | 실매매 |
|---|---|---|
| 주문 체결 | 항상 성공 | 거부·부분체결·지연 가능 |
| 잔고 | 엔진 내부 계산 | 증권사가 진실의 원천 |
| 되돌리기 | 자유 | 불가능 (실제 돈) |
| 실패 비용 | 없음 | 금전 손실 |

따라서 `backtest.trading` 패키지는 백테스트 엔진(`backtest.engine`)에 **의존하지 않는다**.
전략 신호는 `OrderProposal`이라는 값 객체로만 전달된다.

## 핵심 안전장치

### 1. 자동 주문 실행 없음 — 2단계 승인
전략이 신호를 내도 **주문이 자동으로 나가지 않는다.**

```
전략 신호 → OrderProposal 생성(PENDING) → 사용자가 UI에서 확인·승인 → 그때 전송
```

`OrderProposal`은 승인 전까지 아무 부수효과가 없다. 승인은 사람이 한 번에 하나씩 한다.

### 2. 모의투자 기본값
`kis.trading.env` 기본값은 `mock`이다. 실전 계좌로 주문하려면 `real`로 **명시적으로** 바꿔야 하고,
그때는 기동 로그에 경고가 남는다.

### 3. 킬 스위치
`kis.trading.enabled=false`(기본값)면 주문 전송 경로 자체가 비활성화된다.
켜지 않으면 승인 버튼을 눌러도 전송되지 않는다.

### 4. 주문 제한
- `kis.trading.max-order-amount`: 1회 주문 금액 상한 (기본 1,000,000원 상당)
- 상한 초과 제안은 승인 자체가 거부된다.

### 5. 자격증명은 환경변수로만
계좌번호·앱키·시크릿은 코드나 `application.properties`에 평문으로 두지 않는다.
`KIS_ACCOUNT_NO`, `KIS_APP_KEY`, `KIS_APP_SECRET` 환경변수로 주입한다.

## 구성 요소

```
backtest.trading
├─ OrderProposal          주문 제안 (승인 전 상태를 가진 값 객체)
├─ OrderSide              BUY / SELL
├─ ProposalStatus         PENDING / APPROVED / REJECTED / SUBMITTED / FAILED
├─ OrderProposalService   제안 생성·조회·승인·거부 (인메모리)
└─ KisTradingClient       실제 주문 전송 + 잔고 조회 (승인된 제안만 처리)
```

## API 매핑 (해외주식)

| 기능 | 경로 | tr_id (모의) | tr_id (실전) |
|---|---|---|---|
| 매수 | `/uapi/overseas-stock/v1/trading/order` | `VTTT1002U` | `TTTT1002U` |
| 매도 | `/uapi/overseas-stock/v1/trading/order` | `VTTT1001U` | `TTTT1006U` |
| 잔고 | `/uapi/overseas-stock/v1/trading/inquire-balance` | `VTTS3012R` | `TTTS3012R` |

주문 바디 주요 필드: `CANO`(계좌 앞 8자리), `ACNT_PRDT_CD`(뒤 2자리), `OVRS_EXCG_CD`(거래소),
`PDNO`(종목코드), `ORD_QTY`(수량), `OVRS_ORD_UNPR`(단가, 시장가는 "0"), `ORD_DVSN`(주문구분),
`SLL_TYPE`(매수 `""`, 매도 `"00"`), `ORD_SVR_DVSN_CD`("0").

## 흐름

```
1. GET  /api/trading/status          설정·활성화 상태 확인
2. GET  /api/trading/balance         현재 잔고 (읽기 전용, 안전)
3. POST /api/trading/proposals       주문 제안 생성 (전송 안 함)
4. GET  /api/trading/proposals       대기 중인 제안 목록
5. POST /api/trading/proposals/{id}/approve   사용자 승인 → 실제 전송
6. POST /api/trading/proposals/{id}/reject    거부
```

## 전략 신호 → 제안 자동 생성

`StrategyProposalService`(backtest.api.service)가 저장된 전략을 최근 시세에 적용해
매수 신호가 난 종목만 제안으로 만든다.

```
POST /api/trading/proposals/from-strategy
{ "strategyId": "...", "symbols": ["AAPL","MSFT"], "quantity": 2, "exchange": "NASD" }
```

- 최근 400일 시세를 불러와 마지막 봉에서 전략을 평가한다.
- 기업가치 규칙(PER 등)도 평가되도록 `ValuationLookup`을 함께 주입한다.
- 신호가 `BUY`인 종목만 제안이 생성되며, 지정가는 마지막 종가를 쓴다.
- 신호가 없으면 제안을 만들지 않고 이유를 응답에 남긴다.
- **여기서도 주문은 전송되지 않는다.** 생성된 제안은 PENDING이며 승인이 필요하다.

### 의존성 방향
이 서비스만 엔진(`backtest.engine`)과 실매매(`backtest.trading`) 양쪽에 의존한다.
`backtest.trading` 패키지는 여전히 엔진을 모른다 — 분리 원칙 유지.

## 향후 과제
- 체결 내역 동기화 및 포지션 대사(reconciliation)
- 주문 실패 시 재시도 정책
- 제안 자동 생성 스케줄러 (정기 실행 — 승인은 여전히 수동)
- 보유 포지션을 반영한 매도 신호 제안 (현재는 신규 매수만)
