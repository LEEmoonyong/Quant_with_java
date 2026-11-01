# 백테스트 대시보드 설계

## 1. 프로젝트 구조

```
frontend/
├── public/
│   └── index.html
├── src/
│   ├── App.jsx
│   ├── main.jsx
│   ├── api/
│   │   └── backtestApi.js          # API 클라이언트
│   ├── pages/
│   │   ├── StrategyConfigPage.jsx  # 전략 설정
│   │   ├── StrategyComparePage.jsx # 전략 비교
│   │   └── BacktestResultPage.jsx  # 결과 대시보드
│   ├── components/
│   │   ├── charts/
│   │   │   ├── EquityCurveChart.jsx
│   │   │   ├── ReturnComparisonChart.jsx
│   │   │   └── MddChart.jsx
│   │   ├── forms/
│   │   │   ├── StrategyForm.jsx
│   │   │   ├── BarDataUploader.jsx
│   │   │   └── BacktestConfigForm.jsx
│   │   └── layout/
│   │       ├── NavBar.jsx
│   │       └── Layout.jsx
│   ├── hooks/
│   │   └── useBacktest.js
│   └── utils/
│       └── formatters.js
├── package.json
└── vite.config.js
```

---

## 2. 페이지별 역할

| 페이지 | 경로 | 역할 |
|--------|------|------|
| **Strategy 설정** | `/strategy` | 전략 타입/파라미터, OHLCV 데이터 업로드, 단일 백테스트 실행 |
| **Strategy 비교** | `/compare` | 여러 전략 선택, 동시 백테스트 실행, 결과 테이블/차트 비교 |
| **Backtest 결과** | `/result` | 자산곡선, 수익률 비교, MDD 차트 등 상세 결과 시각화 |

---

## 3. 차트 구성

| 차트 | 용도 | 데이터 |
|------|------|--------|
| **EquityCurveChart** | 자산 추이 | equityCurve[] (시점별 자산) |
| **ReturnComparisonChart** | 전략별 수익률 비교 | strategyName, totalReturn (막대/라벨) |
| **MddChart** | 최대 낙폭 비교 | strategyName, maxDrawdown (막대) |

---

## 4. 라우팅 흐름

```
/                 → Strategy 설정 (메인)
/strategy         → 전략 설정 + 단일 백테스트
/compare          → 전략 비교 (멀티)
/result           → 결과 대시보드 (전역 상태 또는 URL state로 전달)
```

---

## 5. API 연동

- `GET  /api/strategies`        → 전략 목록
- `POST /api/backtest`          → 단일 백테스트
- `POST /api/backtest/compare`  → 전략 비교

---

## 6. 상태 관리

- React Context 또는 Zustand로 `bars`, `backtestResult`, `compareResults` 보관
- 또는 React Router의 `location.state`로 결과 페이지에 전달
