# Java Backtest — 주요 명령어 모음

> 모든 명령은 **프로젝트 루트**(`pom.xml`이 있는 폴더)를 기준으로 합니다.  
> 프론트 명령은 **`frontend/`** 하위에서 실행합니다.

---

## 1. 환경 확인

```bash
java -version    # 17 이상
node -v          # 18 이상
npm -v
```

Windows: `verify-env.ps1`  
macOS/Linux: `./verify-env.sh`

---

## 2. 프로젝트 받기

```bash
git clone <저장소-URL> Java_backtest
cd Java_backtest
```

---

## 3. 백엔드 실행 (Spring Boot, 포트 8080)

### Windows

```powershell
.\mvnw.cmd spring-boot:run
```

### macOS / Linux

```bash
chmod +x mvnw
./mvnw spring-boot:run
```

### Maven 설치됨 (공통)

```bash
mvn spring-boot:run
```

### API 동작 확인

```bash
curl http://localhost:8080/api/strategies
```

---

## 4. 프론트엔드 실행 (Vite, 포트 5173)

**새 터미널** — 백엔드 실행 후:

```bash
cd frontend
npm install
npm run dev
```

브라우저: http://localhost:5173

---

## 5. 컴파일만 (백엔드)

### Windows

```powershell
.\mvnw.cmd compile -DskipTests
```

### macOS / Linux

```bash
./mvnw compile -DskipTests
```

---

## 6. 테스트

### Windows — 전체

```powershell
.\mvnw.cmd test
```

### Windows — 특정 클래스

```powershell
.\mvnw.cmd test -Dtest=BacktestEngineTest
```

### macOS / Linux — 전체

```bash
./mvnw test
```

### macOS / Linux — 특정 클래스

```bash
./mvnw test -Dtest=BacktestEngineTest
```

### Maven 직접 사용

```bash
mvn test
mvn test -Dtest=BacktestEngineTest
```

---

## 7. 프론트 빌드

```bash
cd frontend
npm install
npm run build
npm run preview   # 빌드 결과 미리보기 (선택)
```

---

## 8. Spring Boot 단일 서버로 UI 제공 (선택)

`frontend`에서 빌드 후 static 복사:

### Windows

```powershell
cd frontend
npm run build
xcopy /E /Y dist\* ..\src\main\resources\static\
cd ..
.\mvnw.cmd spring-boot:run
```

→ http://localhost:8080

### macOS / Linux

```bash
cd frontend
npm run build
cp -r dist/* ../src/main/resources/static/
cd ..
./mvnw spring-boot:run
```

---

## 9. 프론트 TypeScript 검사 (선택)

```bash
cd frontend
npx tsc --noEmit
```

---

## 10. 실행 순서 요약

| 순서 | 명령 | 위치 |
|------|------|------|
| 1 | `mvnw` … `spring-boot:run` | 프로젝트 루트 |
| 2 | `npm install` → `npm run dev` | `frontend/` |
| 3 | 브라우저 접속 | http://localhost:5173 |

---

## 11. 주요 URL

| 용도 | URL |
|------|-----|
| 프론트 (개발) | http://localhost:5173 |
| 백엔드 API | http://localhost:8080/api |
| 전략 목록 API | http://localhost:8080/api/strategies |
| UI만 Spring으로 | http://localhost:8080 (static 빌드 후) |

---

## 12. 설정 파일

`src/main/resources/application.properties`

```properties
server.port=8080
market.data.provider.type=yahoo
market.data.allow-synthetic-fallback=false
market.data.cache-ttl-minutes=30
```

Alpha Vantage:

```properties
market.data.provider.type=alphavantage
market.data.provider.api-key=YOUR_KEY
```
