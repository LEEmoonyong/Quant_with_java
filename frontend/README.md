# 백테스트 프론트엔드

React + Vite + TypeScript 기반 백테스트 UI.

## 실행

```bash
# 의존성 설치
npm install

# 개발 서버 (Vite proxy로 백엔드 8080 연결)
npm run dev
```

백엔드(Spring Boot)를 `http://localhost:8080`에서 실행한 상태에서 `http://localhost:5173`으로 접속.

## 빌드

```bash
npm run build
```

`dist/` 산출물을 `src/main/resources/static/`에 복사하면 Spring Boot가 정적 파일로 서빙.

```bash
# Windows
xcopy /E /Y frontend\dist\* src\main\resources\static\

# macOS/Linux
cp -r frontend/dist/* src/main/resources/static/
```

## 기능

- **전략 목록**: GET /api/strategies
- **단일 백테스트**: 동기/비동기, Job + SSE 진행률
- **전략 비교**: 동기/비동기, 작업 큐
- **Job 모니터**: jobId로 상태/결과/실패 로그 조회
