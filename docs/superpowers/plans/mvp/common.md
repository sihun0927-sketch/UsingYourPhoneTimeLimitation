# 폰 사용 시간 제한 앱 MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 본인의 하루 폰 사용 시간이 일일 한도에 도달하면 사용일이 끝날 때까지 예외 앱과 홈 화면만 쓸 수 있게 차단하는 안드로이드 앱을 만든다.

**Architecture:** 판단 로직 전부를 안드로이드 API에 의존하지 않는 순수 Kotlin `core` 모듈에 두고 단위 테스트한다. `core`의 `LimitEngine`이 "사용 기록 이벤트 → 사용 시간 → 차단 여부"를 한 번의 `tick`으로 계산하고, 포그라운드 서비스는 1초마다 `tick`을 불러 결과대로 알림과 오버레이를 그리는 얇은 껍데기다. 사용 시간은 앱이 직접 누적하지 않고 항상 시스템 사용 기록 이벤트를 재생해 구하므로, 강제 종료나 재부팅 뒤에도 같은 값이 나온다.

**Tech Stack:** Kotlin, Jetpack Compose(Material 3), `UsageStatsManager`, `WindowManager` 오버레이, 포그라운드 서비스(`specialUse`), DataStore Preferences + kotlinx.serialization, JUnit 4 + kotlinx-coroutines-test, Gradle Kotlin DSL.

**Spec:** `docs/superpowers/specs/2026-12-20-phone-time-limit-mvp-design.md` (용어는 `GLOSSARY.md`)

## 읽는 법과 기준

계획에서는 이 파일과 자기 이슈의 파일(아래 "PR 묶음" 표)만 읽으면 그 이슈를 끝낼 수 있다. 다른 이슈의 Task가 만든 타입은 이슈별 파일의 `Consumes`가 가리키는 파일에서 그 시그니처만 찾아본다.

완료 조건의 기준은 이슈이고, 타입과 시그니처와 테스트 사례의 기준은 계획이며, 동작의 이유의 기준은 설계(위의 Spec)다. 예외가 하나 있다. 기기 확인 목록의 기준은 계획이고, 이슈는 그 결과가 기록되어 있는지만 묻는다.

## Global Constraints

- minSdk 33. targetSdk와 compileSdk는 실행 시점의 최신 안정 버전. AGP, Kotlin, Compose BOM도 최신 안정 버전을 쓰고 `gradle/libs.versions.toml`에 기록한다.
- Gradle 모듈은 둘이다. `core`는 안드로이드에 의존하지 않는 순수 Kotlin(JVM) 모듈이고, `app`은 `core`에 의존하는 안드로이드 모듈이다. 패키지는 `app.phonelimit`이고 `core` 모듈의 코드는 `app.phonelimit.core`에 둔다. 앱 표시 이름 `폰 사용 한도`.
- `core`의 안드로이드 의존은 모듈 경계가 강제한다. `core` 모듈에는 안드로이드 SDK가 없어서 `android.*`를 쓰면 빌드가 실패한다. 시간은 `java.time.Instant`, `Duration`, `ZoneId`, `LocalDate`를 쓴다.
- `core`는 안드로이드가 아닌 순수 Kotlin 라이브러리(kotlinx-coroutines, kotlinx-serialization)에는 의존할 수 있다. 저장값 타입(`Persisted`와 그 안의 타입)은 `core`에 두고 직렬화 표시도 `core`에서 한다. `data`에 저장용 타입을 따로 두지 않는다.
- 인터넷 권한은 테스트가 강제한다. 어느 빌드 변형이든 병합된 매니페스트에 `INTERNET` 권한이 있으면 아래 단위 테스트 명령이 실패한다. 라이브러리가 끌고 들어온 권한도 잡도록 소스 매니페스트가 아니라 병합 결과를 검사한다. 데이터는 폰 안에만 둔다.
- 코드 검토에서 판단할 규칙(숫자 상수의 위치, 패키지 이름을 코드에 고정하지 않기, 화면 문구의 언어와 용어)은 `CODING_STANDARDS.md`에 있다.
- 차단 화면에는 연장, 해제, 비상용 조작이 없다. 탈출구는 이 앱의 삭제 하나이고, 앱은 이것을 막는 기능을 넣지 않는다. 설정의 `강제 중지`와 "실행 중인 앱"의 `중지`는 기기 관리자로 막는다(`docs/adr/0003-device-admin-leaves-delete-as-only-exit.md`).
- 저장소 규칙은 `docs/agents/git-workflow.md`를 따른다. 아래 "PR 묶음"마다 이미 있는 이슈 하나에 브랜치 하나, PR 하나를 만들고, PR을 연 뒤 본인의 병합을 기다린다. 커밋 메시지는 `<type>: <한국어 요약>`.
- 단위 테스트 명령: `./gradlew :core:test :app:testDebugUnitTest`. 빌드 명령: `./gradlew :app:assembleDebug`. 기기 설치: `./gradlew :app:installDebug`.

## PR 묶음

| PR | 이슈 | 브랜치 | Task | 계획 파일 |
|---|---|---|---|---|
| 1 | #7 | `chore/7-android-scaffold` | 1 | [`7-android-scaffold.md`](7-android-scaffold.md) |
| 2 | #8 | `feat/8-device-probe` | 6A | [`8-device-probe.md`](8-device-probe.md) |
| 3 | #9 | `feat/9-usage-rules` | 2, 3, 4 | [`9-usage-rules.md`](9-usage-rules.md) |
| 4 | #10 | `feat/10-limit-engine` | 5 | [`10-limit-engine.md`](10-limit-engine.md) |
| 5 | #11 | `feat/11-service-blocking` | 6B, 7 | [`11-service-blocking.md`](11-service-blocking.md) |
| 6 | #12 | `feat/12-setup-settings` | 8 | [`12-setup-settings.md`](12-setup-settings.md) |
| 7 | #13 | `feat/13-home-screen` | 9 | [`13-home-screen.md`](13-home-screen.md) |

실행 순서는 이 표의 PR 번호 순서다. Task 번호 순서와 다르다(Task 6A가 Task 2보다 먼저다). PR마다 병합 조건에 더할 것은 그 이슈의 완료 조건이다.

각 PR은 앞 PR이 `main`에 병합된 뒤 최신 `origin/main`에서 브랜치를 만든다. PR마다 Orca worktree 하나를 만들어 그 안에서 작업하고(`orca worktree create`, 사용법은 `orca skills get orca-cli`), PR이 병합되면 그 worktree와 브랜치를 지운다. 기기 확인에서 폰을 다룰 때는 `orca-emulator-android` 스킬을 쓴다.

PR 2를 앞에 둔 이유: "이 폰에서 사용 기록을 읽고 다른 앱을 덮을 수 있는가"가 이 계획의 가장 큰 불확실성이다. 판단 로직을 만들기 전에 확인한다.

## 기기 확인의 몫

기기 확인 항목과 그 밖에 폰을 쓰는 단계(#7의 Step 8, #12의 Step 5)에는 저마다 `[에이전트]` 또는 `[사람]`이 적혀 있다. 한 항목 안에서 몫이 갈리면 `[에이전트: … / 사람: …]`처럼 나눠 적는다. 에이전트 몫은 에이전트가 연결된 폰을 `orca-emulator-android` 스킬로 다뤄 확인하고, 항목에 딸린 `통과:`의 관찰이 보이면 통과로 친다. 사람 몫은 본인에게 아래 조작을 요청하고, 본 것을 듣고 에이전트가 결과를 적는다.

- 에이전트는 잠금 해제 PIN을 입력하지 않는다. 확인 도중 폰이 잠기면 본인에게 풀어 달라고 한다. 화면을 끄는 확인은 에이전트 몫 가운데 마지막에 한다.
- 에이전트 확인은 아직 실제 폰에서 시험된 적이 없다. 해 보고 안 되는 항목은 이유를 적고 `[사람]`으로 바꿔 아래 표로 옮긴다.

`통과:`에서 되풀이되는 관찰은 이렇게 본다. `dumpsys` 같은 명령은 `orca emulator exec --command "<명령>"`으로 실행한다.

- "덮임": `dumpsys window windows`에 `app.phonelimit`의 `APPLICATION_OVERLAY` 창이 화면에 보이는 상태로 있다.
- "앞에 있는 앱": `dumpsys activity activities`의 `topResumedActivity`.
- 알림 목록: `dumpsys notification --noredact`의 출력.
- 화면의 글자와 요소: `orca emulator ax`의 접근성 트리.

사람 몫은 다음이 전부다. 같은 묶음은 폰을 든 김에 함께 한다.

| 묶음 | 항목 | 사람이 하는 조작 |
|---|---|---|
| 폰 연결 | [`7-android-scaffold.md`](7-android-scaffold.md) Step 8의 앞부분 | USB 디버깅을 켜고 PC에 연결한다. 그 뒤의 연결 확인, 설치, 기종 기록은 에이전트 몫이다 |
| 잠금 해제 | [`8-device-probe.md`](8-device-probe.md) 3번 | 앱 두 개를 오가고 화면을 껐다 켠 뒤 잠금을 풀고 `최근 이벤트`를 본다. 폰의 잠금에 PIN이 없으면 에이전트 몫으로 옮겨도 된다 |
| 전화 걸기 | [`8-device-probe.md`](8-device-probe.md) 5번 | `오버레이 시험`의 오버레이가 떠 있는 10초 안에 다른 폰으로 전화를 건다 |
| 전화 걸기 | [`11-service-blocking.md`](11-service-blocking.md) 5번 | 차단 중에 다른 폰으로 전화를 걸어 받고, 통화 중 화면까지 본다 |
| 전화 걸기 | [`13-home-screen.md`](13-home-screen.md) 12번 중 5번 | 최종 빌드에서 위와 같이 한다 |
| 재부팅 | [`11-service-blocking.md`](11-service-blocking.md) 11번 | 차단 중에 재부팅하고 잠금을 푼 뒤, 앱을 열지 않고 상시 알림과 차단을 본다 |
| 재부팅 | [`13-home-screen.md`](13-home-screen.md) 12번 중 11번 | 최종 빌드에서 위와 같이 한다 |
| 재부팅 | [`11-service-blocking.md`](11-service-blocking.md) 17번 | 시계가 이틀 앞으로 옮겨진 채 재부팅하고 잠금을 푼다. 시계를 옮기고 되돌리는 것과 관찰은 에이전트 몫이다 |
| 하룻밤 | [`11-service-blocking.md`](11-service-blocking.md) 14번 | 절전 설정을 기본값으로 둔 채 하룻밤 두고, 아침에 상시 알림이 있는지 본다 |
| 다음 날 | [`13-home-screen.md`](13-home-screen.md) 10번 | 전날 변경을 예약해 둔 채, 다음 날 4시 이후에 첫 화면과 설정 화면을 본다 |

## Review Focus

스펙이 암시하지만 스펙의 문장만으로는 테스트가 생기지 않는 경우다. 각 줄의 테스트는 괄호 안 Task에 넣었다(Task가 있는 파일은 "PR 묶음" 표에 있다).

1. **이벤트가 빠지거나 순서가 뒤집힌다.** 안드로이드는 새 앱의 resume을 이전 앱의 pause보다 먼저 내보내기도 하고, 화면이 꺼질 때 pause가 없기도 하다. 화면이 꺼진 동안 사용 시간이 늘어나면 안 되고, 늦게 온 pause가 현재 앱을 지우면 안 된다. (Task 3)
2. **시계가 뒤로 가거나 시간대, 서머타임이 바뀐다.** `now`가 마지막 이벤트보다 앞서도 예외 없이 0 이상의 값을 돌려주고, 사용일은 새 시간대의 4시 기준으로 다시 잡힌다. (Task 2, 3)
3. **사용 정보 접근 권한이 실행 중에 꺼진다.** 이벤트를 못 읽는 것을 "사용 시간 0"으로 읽어 그날의 차단 상태를 지우면 안 된다. 현재 앱을 알 수 없어 덮지는 못하지만, 차단 상태는 유지해 권한이 돌아오는 즉시 다시 덮고, 그동안 권한 안내를 띄운다. (Task 5)
4. **초기화 시각을 서비스가 꺼진 채로 지난다.** 폰이 며칠 꺼져 있었어도 지난 사용일들의 기록이 채워지고, 예약된 한도증가변경과 예외추가변경이 적용되며, 사전 경고 발송 기록이 초기화된다. (Task 5)
5. **기본 전화 앱, 홈 앱이 바뀌거나 예외 앱이 삭제된다.** 역할은 서비스 시작과 패키지 변경 때마다 다시 알아내고, 설치되지 않은 패키지가 예외 집합에 남아 있어도 문제없이 동작한다. (Task 2의 분류 테스트, Task 7의 재확인 규칙)

---

## 파일 구조

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml, gradlew(.bat), .gitignore

core/build.gradle.kts       순수 Kotlin(JVM) 모듈. 안드로이드 플러그인도 안드로이드 의존도 없다
core/src/main/kotlin/app/phonelimit/core/
  Config.kt            상수 한곳
  UsageDay.kt          사용일 경계
  UsageEvent.kt        사용 기록 이벤트 모델, EventSource 포트
  SystemRoles.kt       전화, 홈, 시스템 패키지 집합
  AppClassifier.kt     무엇을 세고 무엇을 막는가(스펙 6.4 표)
  ExemptTimeline.kt    시각별 예외 앱 집합
  UsageReplayer.kt     이벤트 재생 → 사용 시간
  LimitRules.kt        한도증가변경 / 한도감소변경
  ExemptRules.kt       예외추가변경 / 예외제거변경
  BlockRules.kt        차단 여부, 덮을지 여부, 사전 경고
  LimitEngine.kt       tick 한 번의 전체 판단 + 포트(EventSource, SettingsStore)
core/src/test/kotlin/app/phonelimit/core/   core 단위 테스트(파일별 *Test.kt)

app/build.gradle.kts        안드로이드 모듈. core 모듈에 의존한다
app/src/main/AndroidManifest.xml
app/src/main/java/app/phonelimit/
  data/UsageEventSource.kt  UsageStatsManager → UsageEvent (UsageEventMapping 포함)
  data/DataStoreSettings.kt SettingsStore 구현
  data/PersistedJson.kt     저장값 ↔ JSON
  data/SystemRolesResolver.kt 전화/홈/설정/시스템 패키지 알아내기
  data/InstalledApps.kt     예외 앱 고르기용 앱 목록
  data/SettingsRepository.kt 화면이 쓰는 설정 변경 창구
  service/LimitService.kt   포그라운드 서비스, 1초 tick
  service/BlockOverlay.kt   차단 화면
  service/Notifications.kt  상시 알림, 사전 경고, 권한 안내
  service/BootReceiver.kt   재부팅 후 재시작
  service/Permissions.kt    권한 상태 확인과 설정 화면 인텐트
  ui/MainActivity.kt, ui/AppViewModel.kt
  ui/OnboardingScreen.kt, ui/HomeScreen.kt, ui/SettingsScreen.kt
app/src/test/java/app/phonelimit/data/   app 단위 테스트
병합된 매니페스트 검사          위치와 방식은 Task 1에서 정한다

docs/device-checklist.md    기기에서만 확인되는 항목과 결과 기록
```

이슈별 파일의 줄인 경로는 이렇게 읽는다. `core/X.kt`는 `core` 모듈의 소스(`core/src/main/kotlin/app/phonelimit/core/X.kt`)이고, `core/XTest.kt`는 `core` 모듈의 테스트(`core/src/test/kotlin/app/phonelimit/core/XTest.kt`)다. `data/`, `service/`, `ui/`로 시작하는 경로는 `app` 모듈의 `app/src/main/java/app/phonelimit/` 아래다.
