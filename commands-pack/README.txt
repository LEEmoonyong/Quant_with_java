Java Backtest — 주요 명령어 모음
================================

이 폴더는 프로젝트 실행·빌드·테스트에 쓰는 명령어와 스크립트를 모아 둔 것입니다.
압축을 푼 뒤, Java_backtest 프로젝트 루트(pom.xml 위치)에서 사용하세요.

파일 구성
---------
  COMMANDS.md              — 전체 명령어 참조 (Windows / macOS / Linux)
  run-backend-windows.cmd  — 백엔드 실행 (Windows 더블클릭 또는 CMD)
  run-backend-windows.ps1  — 백엔드 실행 (PowerShell)
  run-frontend-windows.cmd — 프론트 dev 서버 (Windows)
  run-backend-unix.sh      — 백엔드 실행 (macOS / Linux)
  run-frontend-unix.sh     — 프론트 dev 서버 (macOS / Linux)
  build-static-windows.cmd — 프론트 빌드 후 Spring static 복사 (Windows)
  build-static-unix.sh     — 프론트 빌드 후 Spring static 복사 (Unix)
  test-windows.cmd         — Maven 테스트 (Windows)
  test-unix.sh             — Maven 테스트 (Unix)
  verify-env.ps1           — Java / Node 버전 확인 (Windows)
  verify-env.sh            — Java / Node 버전 확인 (Unix)

빠른 실행 순서
--------------
  1. 프로젝트 루트에서 verify-env 로 환경 확인
  2. run-backend-* 로 백엔드 시작 (포트 8080)
  3. 새 터미널에서 run-frontend-* (포트 5173)
  4. 브라우저 http://localhost:5173

스크립트 사용법 (Windows)
-------------------------
  commands-pack 폴더를 프로젝트 안에 두었다면, 프로젝트 루트에서:
    commands-pack\run-backend-windows.cmd

  또는 commands-pack을 프로젝트 루트에 복사한 뒤:
    run-backend-windows.cmd

  .cmd / .ps1은 프로젝트 루트(pom.xml 있는 폴더)를 기준으로 동작합니다.

스크립트 사용법 (macOS / Linux)
-------------------------------
  chmod +x commands-pack/*.sh
  ./commands-pack/run-backend-unix.sh

요구사항: Java 17+, Node.js 18+, 인터넷(최초 Maven/npm 다운로드)
