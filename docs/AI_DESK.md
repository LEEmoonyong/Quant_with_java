# AI 데스크 — 헤지펀드 구조로 아이디어를 굴린다

리서치·리스크·PM 을 AI 에이전트로 두고, **최종 투자 결정은 사람(CIO)이 한다.**
승인된 아이디어는 집행기(파이썬)로 넘어가 자동매매 자격을 얻는다.

관련 결정: 집행기 쪽 `docs/DECISIONS.md` **D-022**. 집행기 연동 자체는 `PYTHON_EXECUTOR_BRIDGE.md`.

---

## 1. 결재선

```
 리서치(AI)  →  리스크(AI)  →  PM(AI)  →  ★CIO(사람)  →  집행기
   DRAFT       RISK_REVIEWED   PM_APPROVED   CIO_APPROVED    LIVE
     │              │              │             │            │
  아이디어를    백테스트를 돌려   현재 포트폴리오  최종 결정   프리셋 생성
   만든다      리스크 대비 수익률  와 맞는지 본다              (주문 아님)
```

각 단계는 **메모**(판정 + 주장 전문 + 스스로 밝힌 약점)를 남긴다. 화면은 결론만이 아니라
그 전문을 펼쳐 보여준다 — 요약만 보고 결재하면 단계가 넷이어도 실제로 검토한 사람은 없다.

---

## 2. ★ 안전장치는 프롬프트가 아니라 코드에 있다

**에이전트는 `CIO_APPROVED` 단계를 만들 수 없다.** 프롬프트로 부탁해서 막는 것이 아니라,
전이 판정이 "누가 하는가"를 함께 보기 때문에 불가능하다:

- `StageTransitions` 가 데스크에서 단계를 바꾸는 **유일한 판정자**다.
- `CIO_APPROVED` 와 `LIVE` 로 가는 전이는 `DeskActor.CIO` 만 할 수 있다.
- `CIO` 는 `isAgent()` 가 거짓인 **유일한** 주체다.
- `DeskService` 의 에이전트 메서드는 자기 역할(`RESEARCH`/`RISK`/`PM`)만 넘긴다.

그래서 모델이 무엇을 답하든 — "무조건 통과"만 답하도록 조작해도 —
`PM_APPROVED` 에서 멈춘다. `DeskServiceTest` 가 실제로 그런 에이전트를 넣고 확인한다.

부수적으로 지키는 것들:

| 규칙 | 어디서 |
|---|---|
| 에이전트에게 **도구를 주지 않는다** (우리가 넣은 컨텍스트만 본다) | `ClaudeAgentRunner` — `tools` 를 넘기지 않음 |
| 단계를 건너뛸 수 없다 | `StageTransitions.check` |
| 기각은 되돌아가지 않는다 | 같은 곳 (terminal 검사) |
| 손절 없는 아이디어는 결재선에 못 오른다 | `InvestmentIdea.validate` |
| 집행기가 못 읽는 규칙은 아이디어가 되지 못한다 | `DeskRules.requireExecutable` |
| **승인과 전송은 다른 버튼** | `/decide` 와 `/send` 가 다른 경로 |

---

## 3. 켜기

```powershell
$env:ANTHROPIC_API_KEY = "sk-ant-..."
```

키는 SDK 가 환경변수에서 **직접** 읽는다 — 설정 객체를 거치지 않는다. 키가 없으면
**데스크 기능만 꺼지고 앱은 그대로 뜬다**(백테스트하러 온 사람이 AI 키 때문에 앱을 못 켜는
상황을 만들지 않는다). 화면 상단이 그 사실을 먼저 알려 준다.

설정(`application.properties`):

```
desk.model=claude-opus-5
desk.max-tokens=16000
desk.enabled=true
```

---

## 4. 쓰는 법

1. **AI 데스크** 탭 → 방향을 적고(또는 비우고) **아이디어 만들기**.
   리서치가 종목·논지·진입/청산 규칙·비중·기간·손절까지 한 번에 만든다.
2. **리스크 팀에 넘기기** — 서버가 그 규칙으로 **백테스트를 돌려** 성적과 함께 리스크에게 준다.
3. **PM 에게 넘기기** — PM 은 집행기에서 **현재 포트폴리오**를 읽어 적합성을 본다.
4. **★ 내 결재** — 각 팀의 주장 전문과 약점을 읽고 승인/반려. 사유를 남긴다.
5. **집행기로 보내기** — 프리셋이 만들어지고 자동매매 자격이 생긴다. **주문은 나가지 않는다.**
   실제로 돌리는 것은 집행기 화면에서 한 번 더 누른다.

---

## 5. 아이디어는 곧 전략이다

리서치가 아이디어를 만들 때 **같은 id 로 `UserStrategyDefinition` 도 저장**한다. 그래서

- 리스크가 실제로 백테스트할 수 있고,
- 마지막에 `ExecutionPushService` 가 그 전략을 그대로 집행기로 보낼 수 있다.

아이디어와 실행되는 것이 갈리지 않게 하려는 것이다 — 갈리면 "왜 이렇게 매매됐나"에
아무도 답할 수 없다.

---

## 6. 각 역할이 보는 것

| 역할 | 받는 컨텍스트 | 낸 것 |
|---|---|---|
| 리서치 | 사람의 방향 + 오늘 날짜 + **엔진이 아는 지표 목록** | 실행 가능한 아이디어 |
| 리스크 | 아이디어 + **백테스트 성적**(수익률·낙폭·승률·샤프·체결 수·봉 수) | 판정 + 최대 허용 비중 + 리스크 점수 |
| PM | 아이디어 + 리스크의 판정 + **집행기의 포트폴리오·돌고 있는 그룹** | 판정 + 권고 비중 |

리서치는 목록에 없는 지표를 쓸 수 없다. 지어내면 `DeskRules` 가 아이디어를 거부한다 —
실행할 수 없는 것을 결재선에 올리지 않는다.

**백테스트가 실패하면** 그 사실이 그대로 리스크에게 전달된다. 성적 없이 통과시킬지는
리스크가 판단하고, 대개 `HOLD`(보류)가 나온다. **보류는 단계를 올리지 않는다.**

---

## 7. 코드 지도

| 파일 | 역할 |
|---|---|
| `src/backtest/desk/IdeaStage.java` · `DeskActor.java` | 단계와 주체 |
| `src/backtest/desk/StageTransitions.java` | ★ 결재선 판정 — 안전장치의 본체 |
| `src/backtest/desk/InvestmentIdea.java` · `DeskMemo.java` | 아이디어와 검토 기록 |
| `src/backtest/desk/IdeaStore.java` | `ideas/*.json` |
| `src/backtest/desk/ClaudeAgentRunner.java` | Claude 호출 + 구조화 출력 |
| `src/backtest/desk/DeskPrompts.java` · `DeskSchemas.java` · `DeskRules.java` | 역할별 프롬프트·스키마·규칙 변환 |
| `src/backtest/desk/DeskService.java` | 오케스트레이션 (★ CIO 를 넘기는 곳은 한 군데) |
| `src/backtest/desk/DeskController.java` | `/api/desk/**` |
| `frontend/src/pages/DeskPage.tsx` | 데스크 화면 |
| `src/test/java/backtest/desk/StageTransitionsTest.java` | ★ 도면 안 되는 것이 안 되는지 |

---

## 8. 아직 없는 것

- **뉴스 수집.** 리서치는 지금 시세·재무만 본다. 뉴스는 다음 단계다.
- **자동 진행.** 각 단계를 사람이 눌러서 넘긴다. 전 구간 자동은 일부러 안 만들었다 —
  먼저 각 팀이 실제로 쓸모 있는 판단을 하는지 봐야 한다.
- **전략별 전담 팀**(롱숏·퀀트·글로벌 매크로). 지금은 PM 이 하나다.
- **사후 성과 귀속.** 어떤 아이디어가 얼마를 벌었는지 되짚는 기능.
