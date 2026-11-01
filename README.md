# Quant with java

자바로 구현한 **주식 백테스팅(과거 데이터 기반 모의매매) 엔진**입니다.
사용자가 지표 기반 매매 규칙과 기업가치 조건으로 전략을 정의하면, 과거 시장 데이터에 적용하여
성과 지표와 자산곡선을 계산하고, 전략 비교·최적화·자산배분 모델·시그널 스캐닝·포트폴리오 추적까지
한 화면(웹 UI)에서 수행할 수 있습니다.

> 백엔드(Spring Boot)와 프론트엔드(React)가 **하나의 실행 JAR**로 묶여 있어,
> `java -jar` 명령 한 줄로 웹 UI와 API가 함께 뜹니다.

---

## 빠른 실행

### 필요한 것
- **JDK 17 이상** (필수)
- **인터넷 연결** (시세 데이터를 외부 API에서 실시간 조회)
- Node.js는 **필요 없음** — 프론트엔드가 이미 JAR에 포함됨

### 실행
```bash
# Windows : run\run.cmd 더블클릭 또는
java -jar run/quant-with-java.jar

# macOS / Linux
sh run/run.sh
```
실행 후 브라우저에서 **http://localhost:8080** 접속. (종료: 터미널에서 Ctrl + C)

자세한 안내는 [docs/실행방법.md](docs/실행방법.md) 참고

---

## 주요 기능
- **전략 빌더** — 진입/청산/필터 규칙 + 기업가치(PER·PBR·ROE 등) 조건을 그룹(AND/OR)으로 조합
- **단일 백테스트** — 수익률·MDD·샤프지수 등 지표, 자산곡선·드로다운·캔들 차트, 거래 로그
- **분석 도구** — MAE/MFE, 몬테카를로 강건성, 계절성, 벤치마크(S&P500) 비교, PDF 리포트
- **전략 비교** — 다중 전략 오버레이, 위험·수익 산점도, 상관관계 히트맵
- **파라미터 최적화 / 워크포워드** — 격자·랜덤 탐색, 과최적화(Deflated Sharpe) 진단
- **포트폴리오 모델** — 주식/채권/대체/현금 자산배분 + 리밸런싱 시뮬레이션, 모델 비교
- **시그널 스캐너** — 시그널 규칙을 종목들에 적용해 최근 거래일 매수 신호 종목 탐색(증시·섹터 선택)
- **포트폴리오 추적** — 보유 자산 기록, 통화 환산, 평가액 자산곡선
- **실매매 연동** — 한국투자증권 계좌 잔고 조회, 주문 제안·승인 (자동 전송 없이 사람이 직접 승인)

---

## 기술 스택
- **백엔드**: Java 17, Spring Boot 3.2 (REST API), Maven, JUnit 5, Jackson
- **프론트엔드**: React 18, TypeScript, Vite, Recharts
- **시세 데이터**: 한국투자증권(KIS) Open API — 해외주식 일봉, 앱키 설정 시
  / Yahoo Finance API — 기본값 및 폴백
- **기업가치 데이터**: Financial Modeling Prep(FMP) — EPS 시계열 (PER = 주가 ÷ EPS로 봉마다 계산)

---

## 프로젝트 구조
```
Quant_with_java/
├─ run/                     ← 실행 파일 (배포용)
│   ├─ quant-with-java.jar      단일 실행 JAR (백엔드+프론트 포함)
│   ├─ run.cmd                  Windows 실행 스크립트
│   └─ run.sh                   macOS/Linux 실행 스크립트
├─ src/                     백엔드 소스 (backtest.* 패키지)
│   └─ main/resources/application.properties   서버 설정(포트·데이터 공급자)
├─ frontend/                프론트엔드 소스 (React + TypeScript)
│   └─ src/                    페이지·컴포넌트
├─ docs/                    설계 문서 + API.md, ARCHITECTURE.md, 실행방법.md
├─ commands-pack/           빌드/실행 편의 스크립트 모음
├─ pom.xml                  Maven 빌드 설정 (프론트 번들 포함)
└─ mvnw, mvnw.cmd           Maven Wrapper
```

---

## 소스에서 빌드
```bash
# 이미 빌드된 프론트(frontend/dist)를 그대로 JAR에 포함 (기본, Node 불필요)
mvnw package                       # → target/java-backtest-1.0.0.jar

# 프론트엔드까지 새로 빌드 (Node 자동 설치, 인터넷 필요)
mvnw package -Dskip.frontend=false
```
빌드된 `target/java-backtest-1.0.0.jar` 를 `run/quant-with-java.jar` 로 덮어쓰면 배포본이 갱신됩니다.

### 개발 모드 (프론트 핫리로드)
```bash
mvnw spring-boot:run                       # 백엔드 :8080
cd frontend && npm install && npm run dev  # 프론트 :3000 (/api는 8080으로 프록시)
```

---

## 문서
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — 전체 아키텍처
- [docs/API.md](docs/API.md) — REST API 명세
- [docs/LIVE_TRADING_DESIGN.md](docs/LIVE_TRADING_DESIGN.md) — 실매매 연동 설계 (승인 기반 주문)
- [docs/](docs/) — 엔진·전략·리스크·최적화 등 세부 설계 문서

---

## 참고
- 시세는 외부 API에서 가져오므로 **인터넷이 없으면** 백테스트/스캔 결과 데이터가 비어 있을 수 있습니다.
- API 키(KIS·FMP)는 **선택 사항**입니다. 설정하지 않아도 Yahoo Finance로 동작하며,
  설정 방법은 [docs/실행방법.md](docs/실행방법.md)의 "API 키 설정"을 참고하세요.
- 저장한 전략/시그널은 실행 위치 기준 `strategies/`, `signals/` 폴더에 JSON으로 저장되며, 모델·포트폴리오·비교는 브라우저 로컬에 저장됩니다.
- 투자 판단의 참고용이며, 과거 성과가 미래 수익을 보장하지 않습니다.
