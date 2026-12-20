# 폰 사용 시간 제한 앱 MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 본인의 하루 폰 사용 시간이 일일 한도에 도달하면 사용일이 끝날 때까지 예외 앱과 홈 화면만 쓸 수 있게 차단하는 안드로이드 앱을 만든다.

**Architecture:** 판단 로직 전부를 안드로이드 API에 의존하지 않는 순수 Kotlin `core` 모듈에 두고 단위 테스트한다. `core`의 `LimitEngine`이 "사용 기록 이벤트 → 사용 시간 → 차단 여부"를 한 번의 `tick`으로 계산하고, 포그라운드 서비스는 1초마다 `tick`을 불러 결과대로 알림과 오버레이를 그리는 얇은 껍데기다. 사용 시간은 앱이 직접 누적하지 않고 항상 시스템 사용 기록 이벤트를 재생해 구하므로, 강제 종료나 재부팅 뒤에도 같은 값이 나온다.

**Tech Stack:** Kotlin, Jetpack Compose(Material 3), `UsageStatsManager`, `WindowManager` 오버레이, 포그라운드 서비스(`specialUse`), DataStore Preferences + kotlinx.serialization, JUnit 4 + kotlinx-coroutines-test, Gradle Kotlin DSL.

**Spec:** `docs/superpowers/specs/2026-12-20-phone-time-limit-mvp-design.md` (용어는 `GLOSSARY.md`)

## Global Constraints

- minSdk 33. targetSdk와 compileSdk는 실행 시점의 최신 안정 버전. AGP, Kotlin, Compose BOM도 최신 안정 버전을 쓰고 `gradle/libs.versions.toml`에 기록한다.
- Gradle 모듈은 둘이다. `core`는 안드로이드에 의존하지 않는 순수 Kotlin(JVM) 모듈이고, `app`은 `core`에 의존하는 안드로이드 모듈이다. 패키지는 `app.phonelimit`이고 `core` 모듈의 코드는 `app.phonelimit.core`에 둔다. 앱 표시 이름 `폰 사용 한도`.
- `core`의 안드로이드 의존은 모듈 경계가 강제한다. `core` 모듈에는 안드로이드 SDK가 없어서 `android.*`를 쓰면 빌드가 실패한다. 시간은 `java.time.Instant`, `Duration`, `ZoneId`, `LocalDate`를 쓴다.
- `core`는 안드로이드가 아닌 순수 Kotlin 라이브러리(kotlinx-coroutines, kotlinx-serialization)에는 의존할 수 있다. 저장값 타입(`Persisted`와 그 안의 타입)은 `core`에 두고 직렬화 표시도 `core`에서 한다. `data`에 저장용 타입을 따로 두지 않는다.
- 인터넷 권한은 테스트가 강제한다. 어느 빌드 변형이든 병합된 매니페스트에 `INTERNET` 권한이 있으면 아래 단위 테스트 명령이 실패한다. 라이브러리가 끌고 들어온 권한도 잡도록 소스 매니페스트가 아니라 병합 결과를 검사한다. 데이터는 폰 안에만 둔다.
- 코드 검토에서 판단할 규칙(숫자 상수의 위치, 패키지 이름을 코드에 고정하지 않기, 화면 문구의 언어와 용어)은 `CODING_STANDARDS.md`에 있다.
- 차단 화면에는 연장, 해제, 비상용 조작이 없다. 앱은 자신의 삭제나 강제 종료를 막는 기능을 넣지 않는다.
- 저장소 규칙은 `docs/agents/git-workflow.md`를 따른다. 아래 "PR 묶음"마다 이슈 하나, 브랜치 하나, PR 하나를 만들고, PR을 연 뒤 본인의 병합을 기다린다. 커밋 메시지는 `<type>: <한국어 요약>`.
- 단위 테스트 명령: `./gradlew :core:test :app:testDebugUnitTest`. 빌드 명령: `./gradlew :app:assembleDebug`. 기기 설치: `./gradlew :app:installDebug`.

## PR 묶음

| PR | 브랜치(번호는 만든 이슈 번호) | Task | 병합 조건에 더할 것 |
|---|---|---|---|
| 1 | `chore/<n>-android-scaffold` | 1 | 빈 앱이 본인 폰에 설치되어 열린다 |
| 2 | `feat/<n>-device-probe` | 6A | Task 6A의 기기 확인 결과 |
| 3 | `feat/<n>-usage-rules` | 2, 3, 4 | 단위 테스트 통과 |
| 4 | `feat/<n>-limit-engine` | 5 | 단위 테스트 통과 |
| 5 | `feat/<n>-service-blocking` | 6B, 7 | Task 7의 기기 확인 목록 결과 |
| 6 | `feat/<n>-setup-settings` | 8 | 단위 테스트 통과, 첫 설정을 본인 폰에서 끝까지 한 번 밟은 결과 |
| 7 | `feat/<n>-home-screen` | 9 | Task 9의 기기 확인 목록 결과 |

실행 순서는 이 표의 PR 번호 순서다. 아래 Task 절의 번호 순서와 다르다(Task 6A가 Task 2보다 먼저다).

각 PR은 앞 PR이 `main`에 병합된 뒤 최신 `origin/main`에서 브랜치를 만든다. PR마다 Orca worktree 하나를 만들어 그 안에서 작업하고(`orca worktree create`, 사용법은 `orca skills get orca-cli`), PR이 병합되면 그 worktree와 브랜치를 지운다.

PR 2를 앞에 둔 이유: "이 폰에서 사용 기록을 읽고 다른 앱을 덮을 수 있는가"가 이 계획의 가장 큰 불확실성이다. 판단 로직을 만들기 전에 확인한다.

## Review Focus

스펙이 암시하지만 스펙의 문장만으로는 테스트가 생기지 않는 경우다. 각 줄의 테스트는 괄호 안 Task에 넣었다.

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

아래 Task 절의 줄인 경로는 이렇게 읽는다. `core/X.kt`는 `core` 모듈의 소스(`core/src/main/kotlin/app/phonelimit/core/X.kt`)이고, `core/XTest.kt`는 `core` 모듈의 테스트(`core/src/test/kotlin/app/phonelimit/core/XTest.kt`)다. `data/`, `service/`, `ui/`로 시작하는 경로는 `app` 모듈의 `app/src/main/java/app/phonelimit/` 아래다.

---

### Task 1: 빌드 환경과 빈 앱 (PR 1)

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `.gitignore`, `core/build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/app/phonelimit/ui/MainActivity.kt`, `app/src/main/res/values/strings.xml`, `docs/device-checklist.md`, 병합된 매니페스트 검사(Gradle 검사 작업이든 단위 테스트든 구현자가 고른다)
- Modify: `CLAUDE.md` (빌드, 테스트, 설치 명령 세 줄을 독립된 `## 명령` 절로 추가)

**Interfaces:**
- Produces: 위 Global Constraints의 Gradle 명령 세 개가 동작하는 두 모듈(`core`, `app`) 프로젝트와, Global Constraints의 두 장치(모듈 경계, 병합된 매니페스트 검사). `MainActivity`는 Compose로 앱 이름만 표시한다.

- [ ] **Step 1:** 이슈를 만들고(`gh issue create`, 제목 `안드로이드 빌드 환경과 빈 앱`) 그 번호로 브랜치를 만든다.
- [ ] **Step 2:** JDK를 설치한다: `winget install EclipseAdoptium.Temurin.21.JDK`. 선택한 AGP가 다른 JDK를 요구하면 그 버전을 따른다. 확인: `java -version`이 버전을 출력한다.
- [ ] **Step 3:** Android SDK 명령줄 도구를 `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest`에 풀고, 사용자 환경 변수 `ANDROID_HOME`을 `%LOCALAPPDATA%\Android\Sdk`로 설정한다. `sdkmanager`로 `platform-tools`, 최신 안정 `platforms;android-<N>`, 대응하는 `build-tools`를 설치하고 라이선스를 수락한다. 확인: `adb version`이 출력된다.
- [ ] **Step 4:** 프로젝트를 만든다. Gradle 배포판을 한 번 내려받아 `gradle wrapper`로 래퍼를 생성하고, 이후에는 `./gradlew`만 쓴다. `settings.gradle.kts`에 `core`와 `app` 두 모듈을 넣는다. `core/build.gradle.kts`는 Kotlin JVM 플러그인만 쓰는 모듈이고 kotlinx-coroutines, kotlinx-serialization, JUnit 4, kotlinx-coroutines-test를 넣는다. `app/build.gradle.kts`에 `core` 모듈 의존, `namespace = "app.phonelimit"`, `minSdk = 33`, Compose, JUnit 4, kotlinx-coroutines-test, DataStore Preferences, kotlinx-serialization-json을 넣는다.
- [ ] **Step 5:** 병합된 매니페스트 검사를 만든다. 어느 빌드 변형이든 병합된 매니페스트에 `INTERNET` 권한이 있으면 단위 테스트 명령이 실패해야 한다.
- [ ] **Step 6:** `.gitignore`에 `local.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`, `.idea/`, `*.apk`를 넣는다.
- [ ] **Step 7:** `./gradlew :app:assembleDebug`와 `./gradlew :core:test :app:testDebugUnitTest`를 실행한다. Expected: 둘 다 `BUILD SUCCESSFUL`.
- [ ] **Step 8:** 두 장치가 실제로 막는지 한 번씩 확인하고, 확인에 쓴 변경은 되돌린다. 본 출력을 PR 본문에 적는다.
  1. `core` 모듈에 `android.content.Context`를 import하는 임시 파일을 두고 빌드한다. Expected: 컴파일 실패.
  2. `app/src/main/AndroidManifest.xml`에 `INTERNET` 권한을 임시로 넣고 단위 테스트 명령을 실행한다. Expected: 검사 실패.
- [ ] **Step 9:** 본인에게 폰의 USB 디버깅을 켜고 연결해 달라고 요청한 뒤 `adb devices`로 기기를 확인하고 `./gradlew :app:installDebug`를 실행한다. Expected: 폰에서 `폰 사용 한도` 앱이 열린다. `adb shell getprop ro.build.version.release`와 `ro.product.model`의 출력을 `docs/device-checklist.md` 첫머리에 기록한다.
- [ ] **Step 10:** 커밋(`chore: 안드로이드 프로젝트와 빌드 환경 추가`)하고 PR을 연 뒤 멈춘다.

---

### Task 6A: 기기 확인 (PR 2)

접근 방법 A가 본인의 삼성 폰에서 통하는지를, 판단 로직을 만들기 전에 확인한다.

**Files:**
- Create: `core/UsageEvent.kt`, `core/SystemRoles.kt`, `data/UsageEventSource.kt`, `data/SystemRolesResolver.kt`, `service/Permissions.kt`
- Modify: `app/src/main/AndroidManifest.xml`, `ui/MainActivity.kt`(임시 디버그 화면), `docs/device-checklist.md`
- Test: `app/src/test/java/app/phonelimit/data/UsageEventMappingTest.kt`

**Interfaces:**
- Produces:

```kotlin
// core/UsageEvent.kt
sealed interface UsageEvent { val time: Instant }
data class AppResumed(override val time: Instant, val pkg: String) : UsageEvent
data class AppPaused(override val time: Instant, val pkg: String) : UsageEvent
data class ScreenOn(override val time: Instant) : UsageEvent
data class ScreenOff(override val time: Instant) : UsageEvent
data class KeyguardShown(override val time: Instant) : UsageEvent
data class KeyguardHidden(override val time: Instant) : UsageEvent
data class DeviceShutdown(override val time: Instant) : UsageEvent
interface EventSource { fun events(from: Instant, to: Instant): List<UsageEvent>? }   // null = 권한이 없어 읽지 못함

// core/SystemRoles.kt
data class SystemRoles(val alwaysExempt: Set<String>, val home: Set<String>, val uncounted: Set<String>)

// data, service
object UsageEventMapping { fun map(type: Int, timeMs: Long, pkg: String?): UsageEvent? }
class UsageEventSource(context: Context) : EventSource {
    fun approxDailyAverage(days: Int): Duration?     // 스펙 6.3의 근사값. 권한이 없으면 null
}
class SystemRolesResolver(context: Context) { fun resolve(): SystemRoles }
object Permissions {
    fun hasUsageAccess(c: Context): Boolean
    fun canOverlay(c: Context): Boolean
    fun canNotify(c: Context): Boolean
    fun ignoresBatteryOptimizations(c: Context): Boolean
    fun usageAccessIntent(c: Context): Intent; fun overlayIntent(c: Context): Intent; fun batteryIntent(c: Context): Intent
}
```

정해 둔 것:
- 이벤트 대응(`UsageEventMapping.map`): `ACTIVITY_RESUMED`(1)→`AppResumed`, `ACTIVITY_PAUSED`(2)→`AppPaused`, `SCREEN_INTERACTIVE`(15)→`ScreenOn`, `SCREEN_NON_INTERACTIVE`(16)→`ScreenOff`, `KEYGUARD_SHOWN`(17)→`KeyguardShown`, `KEYGUARD_HIDDEN`(18)→`KeyguardHidden`, `DEVICE_SHUTDOWN`(26)→`DeviceShutdown`. 나머지와, 앱 이벤트인데 `pkg`가 `null`인 것은 `null`이다.
- `UsageEventSource.events`는 `hasUsageAccess`가 거짓이면 `null`을 돌려준다.
- `approxDailyAverage`: `queryUsageStats(INTERVAL_DAILY, now - days일, now)`의 `totalTimeInForeground` 합을 `days`로 나눈다.
- `SystemRolesResolver.resolve`:
  - `alwaysExempt` = 기본 전화 앱(`TelecomManager.defaultDialerPackage`) + `android.telecom.InCallService`를 구현한 시스템 앱 + `Settings.ACTION_SETTINGS`를 처리하는 앱 + 긴급 통화 화면을 처리하는 앱(`com.android.emergency` 인텐트 대상이 있으면).
  - `home` = `CATEGORY_HOME` 인텐트의 기본 대상.
  - `uncounted` = 자기 패키지 + `com.android.systemui` + 패키지 설치/삭제(`ACTION_INSTALL_PACKAGE`, `ACTION_DELETE` 대상) + 권한 창(`PackageManager.permissionControllerPackageName`) + 알람 울림 화면을 가진 기본 시계 앱(`AlarmClock.ACTION_SHOW_ALARMS` 대상).
- Manifest 권한: `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `QUERY_ALL_PACKAGES`.
- 임시 디버그 화면: 권한 세 개의 상태와 열기 버튼, `역할 보기`(`resolve()` 결과), `최근 이벤트`(지난 10분의 `UsageEvent` 목록), `오버레이 시험`(5초 뒤 전체 화면 불투명 오버레이를 10초간 띄웠다가 걷는다. 시험용 코드는 `MainActivity.kt` 안에만 둔다).

- [ ] **Step 1: 실패하는 테스트를 쓴다.**

```kotlin
// UsageEventMappingTest — t = 1_766_200_000_000L
// map(1, t, "a") == AppResumed(Instant.ofEpochMilli(t), "a"); map(2, t, "a") == AppPaused(...)
// map(15, t, null) == ScreenOn(...); map(16, t, null) == ScreenOff(...)
// map(17, t, null) == KeyguardShown(...); map(18, t, null) == KeyguardHidden(...); map(26, t, null) == DeviceShutdown(...)
// map(7, t, "a") == null (USER_INTERACTION); map(1, t, null) == null
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** 파일들과 Manifest, 임시 디버그 화면을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 5:** `./gradlew :app:installDebug` 뒤 본인 폰에서 확인하고 각 항목의 결과를 `docs/device-checklist.md`에 적는다.

  1. 제한된 설정(스펙 9절): adb로 설치한 상태에서 사용 정보 접근과 다른 앱 위에 표시를 설정에서 켤 수 있다. 막혀 있으면 푸는 방법을 적는다(Task 8의 권한 안내에 쓴다).
  2. 역할: `역할 보기`에서 전화 앱, 통화 중 화면, One UI 홈, 설정이 맞는 집합에 들어 있다. 빠진 역할이 있으면 알아내는 방법을 고친다(패키지 이름을 고정하지 않는다).
  3. 이벤트: 앱 두 개를 오가고, 화면을 껐다 켜고, 잠금을 푼 뒤 `최근 이벤트`에 `AppResumed`/`AppPaused`, `ScreenOn`/`ScreenOff`, `KeyguardShown`/`KeyguardHidden`이 실제 순서대로 보인다. 오지 않는 종류가 있으면 적는다.
  4. 오버레이: `오버레이 시험` 뒤 다른 앱으로 가면 그 위가 덮이고 터치가 아래 앱에 전달되지 않는다. 걷힌 뒤에는 정상으로 돌아온다.
  5. 오버레이가 떠 있는 동안 다른 폰으로 전화를 걸어 수신 화면이 어떻게 보이는지 적는다(Task 7의 참고 자료다. 통과/실패 항목이 아니다).

- [ ] **Step 6:** 1~4 중 고칠 수 없는 실패가 있으면 여기서 멈추고 본인에게 보고한다. 접근 방법을 다시 정해야 한다.
- [ ] **Step 7:** 커밋 `feat: 사용 기록과 시스템 역할 어댑터, 기기 확인 화면 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.

---

### Task 2: 상수, 사용일, 분류 (PR 3 시작)

**Files:**
- Create: `core/Config.kt`, `core/UsageDay.kt`, `core/AppClassifier.kt`, `core/ExemptTimeline.kt`
- Test: `core/UsageDayTest.kt`, `core/AppClassifierTest.kt`, `core/ExemptTimelineTest.kt`

**Interfaces:**
- Consumes: Task 6A의 `UsageEvent` 계열과 `SystemRoles`.
- Produces:

```kotlin
object Config {
    const val RESET_HOUR = 4
    val WARNING_MINUTES = listOf(30, 5)
    const val SUGGESTION_RATIO = 0.8
    const val HISTORY_DAYS = 7
    const val POLL_INTERVAL_MS = 1000L
    const val LIMIT_STEP_MINUTES = 15
    val MIN_LIMIT: Duration = Duration.ofMinutes(15)
    val MAX_LIMIT: Duration = Duration.ofHours(24)
    val STATE_LOOKBACK: Duration = Duration.ofHours(12)
}

data class UsageDay(val start: Instant, val end: Instant, val key: LocalDate) {
    fun next(zone: ZoneId): UsageDay
    fun previous(zone: ZoneId): UsageDay
    companion object { fun at(now: Instant, zone: ZoneId): UsageDay }
}

class AppClassifier(roles: SystemRoles) {
    fun counts(pkg: String, exempt: Set<String>): Boolean
    fun blocks(pkg: String, exempt: Set<String>): Boolean
}

data class ExemptChange(val effectiveFrom: Instant, val exempt: Set<String>)
class ExemptTimeline(val changes: List<ExemptChange>) {
    fun at(t: Instant): Set<String>
    fun changeTimesIn(from: Instant, to: Instant): List<Instant>
}
```

`UsageDay.key`는 `start`의 현지 날짜다. `start`는 그 날짜의 현지 4시, `end`는 다음 날짜의 현지 4시다(서머타임이 있으면 길이가 24시간이 아닐 수 있다). `ExemptTimeline.at`은 `effectiveFrom <= t`인 변경 중 가장 늦은 것의 집합이고, 없으면 빈 집합이다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** `KST = ZoneId.of("Asia/Seoul")`.

```kotlin
// UsageDayTest
@Test fun `4시 직전은 전날의 사용일`() {
    val d = UsageDay.at(Instant.parse("2026-12-20T18:59:00Z"), KST)        // 12-21 03:59 KST
    assertEquals(Instant.parse("2026-12-19T19:00:00Z"), d.start)          // 12-20 04:00 KST
    assertEquals(Instant.parse("2026-12-20T19:00:00Z"), d.end)
    assertEquals(LocalDate.of(2026, 12, 20), d.key)
}
@Test fun `정확히 4시는 새 사용일`() {
    assertEquals(LocalDate.of(2026, 12, 21), UsageDay.at(Instant.parse("2026-12-20T19:00:00Z"), KST).key)
}
@Test fun `next와 previous는 이어진다`() {
    val d = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), KST)
    assertEquals(d.end, d.next(KST).start); assertEquals(d.start, d.previous(KST).end)
}
@Test fun `시간대가 바뀌면 새 시간대의 4시가 경계다`() {
    val d = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), ZoneId.of("America/New_York")) // 12-19 22:00 EST
    assertEquals(Instant.parse("2026-12-19T09:00:00Z"), d.start)
}
@Test fun `서머타임 전환일도 예외 없이 현지 4시에서 4시까지다`() {
    val ny = ZoneId.of("America/New_York")
    val d = UsageDay.at(Instant.parse("2026-03-08T15:00:00Z"), ny)
    assertEquals(4, d.start.atZone(ny).hour); assertEquals(4, d.end.atZone(ny).hour)
}

// AppClassifierTest — roles = SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui"))
// 스펙 6.4 표를 그대로 단언한다: (pkg, exempt, counts, blocks)
// ("game", {}, true, true) ("maps", {"maps"}, false, false) ("dialer", {}, false, false)
// ("launcher", {}, true, false) ("self", {}, false, false) ("systemui", {}, false, false)
// ("gone", {"gone"}, false, false)  // 설치되지 않은 패키지가 예외에 있어도 동작

// ExemptTimelineTest
// changes = [(EPOCH, {a}), (12:00, {a, b})] → at(11:59) == {a}, at(12:00) == {a, b}
// ExemptTimeline(emptyList()).at(any) == emptySet()
// changeTimesIn(11:00, 13:00) == [12:00]; changeTimesIn(12:00, 13:00) == [] (시작 시각은 제외, 끝 시각은 포함)
```

- [ ] **Step 2:** `./gradlew :core:test`. Expected: 컴파일 실패(미정의 기호).
- [ ] **Step 3:** 네 파일을 위 시그니처대로 구현한다.
- [ ] **Step 4:** `./gradlew :core:test`. Expected: PASS.
- [ ] **Step 5:** 커밋 `feat: 사용일, 앱 분류, 예외 앱 타임라인 추가`.

---

### Task 3: 사용 시간 계산 (PR 3)

**Files:**
- Create: `core/UsageReplayer.kt`
- Test: `core/UsageReplayerTest.kt`

**Interfaces:**
- Consumes: Task 2의 `UsageDay`, `UsageEvent`, `AppClassifier`, `ExemptTimeline`.
- Produces:

```kotlin
data class UsageSnapshot(val usage: Duration, val foreground: String?)
class UsageReplayer(day: UsageDay, exempt: ExemptTimeline, classifier: AppClassifier) {
    fun feed(events: List<UsageEvent>)          // 시간 오름차순. 이미 받은 마지막 이벤트보다 이른 것은 버린다.
    fun snapshot(now: Instant): UsageSnapshot   // [day.start, min(now, day.end)] 구간의 사용 시간
}
```

규칙(스펙 5.1, 6.3, 6.4):
- 세는 조건은 "화면 켜짐 AND 잠금화면 아님 AND 현재 앱이 있음 AND `classifier.counts(현재 앱, exempt.at(그 시각))`"이다.
- 초기 상태는 화면 꺼짐, 현재 앱 없음이다. `day.start` 이전 이벤트는 상태만 바꾸고 시간은 세지 않는다.
- `AppResumed`는 현재 앱을 바꾼다. `AppPaused(pkg)`는 `pkg`가 현재 앱일 때만 현재 앱을 없앤다.
- `ScreenOff`, `DeviceShutdown`은 화면 꺼짐으로 만들고 현재 앱을 없앤다. `KeyguardShown`/`KeyguardHidden`은 잠금화면 상태를 바꾼다. `ScreenOn`은 화면만 켠다(잠금화면 상태는 그대로).
- 구간 중간에 `exempt.changeTimesIn`의 시각이 있으면 그 시각에서 구간을 나눠 각각 판단한다.
- `snapshot.foreground`는 화면이 켜져 있고 잠금화면이 아닐 때의 현재 앱이고, 아니면 `null`이다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** 공통: `day = UsageDay.at(2026-12-20 12:00 KST)`, roles는 Task 2의 테스트와 같고, 시각은 KST 표기다. `on(t)`는 `ScreenOn(t)` 뒤에 `KeyguardHidden(t)`를 넣는 테스트 도우미다.

```kotlin
// 이름 → 입력 → 기대 usage
// 앱 두 개를 이어 쓴다: on(09:00), Resumed(09:00,a), Resumed(09:10,b), Paused(09:10,a), ScreenOff(09:30); snapshot(10:00) → 30분
// 예외 앱은 세지 않는다: 위와 같고 exempt = {b} → 10분
// 홈 화면은 센다: on(09:00), Resumed(09:00,launcher), ScreenOff(09:10) → 10분
// 이 앱 자신은 세지 않는다: on(09:00), Resumed(09:00,self), ScreenOff(09:10) → 0분
// 잠금화면은 세지 않는다: on(09:00), Resumed(09:00,a), KeyguardShown(09:05), ScreenOff(09:20) → 5분
// 화면을 켜기만 하고 잠금을 안 풀면 세지 않는다: KeyguardShown(08:00), ScreenOn(09:00), ScreenOff(09:10) → 0분
// 쓰는 중에는 now까지 센다: on(09:00), Resumed(09:00,a); snapshot(09:20) → 20분, foreground == "a"
// 사용일 시작 전 상태를 이어받는다: on(03:50), Resumed(03:50,a); snapshot(04:10) → 10분
// 사용일 끝에서 자른다: on(다음날 03:50), Resumed(다음날 03:50,a); snapshot(다음날 04:30) → 10분
// pause 없이 화면이 꺼져도 멈춘다: on(09:00), Resumed(09:00,a), ScreenOff(09:10); snapshot(11:00) → 10분, foreground == null
// 종료 이벤트로 멈춘다: on(09:00), Resumed(09:00,a), DeviceShutdown(09:10); snapshot(11:00) → 10분
// 늦게 온 pause는 현재 앱을 지우지 않는다: on(09:00), Resumed(09:00,a), Resumed(09:10,b), Paused(09:10,a); snapshot(09:20) → 20분, foreground == "b"
// 예외제거변경은 소급하지 않는다: exempt = [(EPOCH,{b}), (12:00,{})], on(11:00), Resumed(11:00,b), ScreenOff(13:00) → 60분
// 시계가 뒤로 가도 예외가 없다: on(09:00), Resumed(09:00,a); snapshot(08:00) → 예외 없이 Duration.ZERO
// 이미 받은 이벤트보다 이른 이벤트는 버린다: feed([... ScreenOff(09:30)]) 뒤 feed([Resumed(09:00,a)]); snapshot(10:00)은 첫 feed의 결과와 같다
// 나눠서 넣어도 같다: 첫 사례의 이벤트를 두 번의 feed로 나눠 넣어도 30분
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** `UsageReplayer`를 구현한다. 누적 시간, 현재 상태, 마지막 처리 시각을 필드로 두고, `feed`가 이벤트마다 "마지막 처리 시각부터 이벤트 시각까지"를 위 조건으로 누적한 뒤 상태를 바꾼다. `snapshot`은 상태를 바꾸지 않고 마지막 처리 시각부터 `now`까지를 더해 돌려준다.
- [ ] **Step 4:** 테스트 실행. Expected: PASS.
- [ ] **Step 5:** 커밋 `feat: 사용 기록 이벤트로 사용 시간 계산`.

---

### Task 4: 설정 변경 규칙과 차단 규칙 (PR 3 끝)

**Files:**
- Create: `core/LimitRules.kt`, `core/ExemptRules.kt`, `core/BlockRules.kt`
- Test: `core/LimitRulesTest.kt`, `core/ExemptRulesTest.kt`, `core/BlockRulesTest.kt`

**Interfaces:**
- Consumes: `UsageDay`, `ExemptChange`, `ExemptTimeline`, `AppClassifier`, `Config`.
- Produces:

```kotlin
data class PendingLimit(val value: Duration, val effectiveFrom: Instant)
data class LimitState(val current: Duration, val pending: PendingLimit?)
object LimitRules {
    fun change(state: LimitState, requested: Duration, now: Instant, zone: ZoneId): LimitState
    fun resolve(state: LimitState, now: Instant): LimitState
    fun cancelPending(state: LimitState): LimitState
}
object ExemptRules {
    fun add(changes: List<ExemptChange>, pkg: String, now: Instant, zone: ZoneId): List<ExemptChange>
    fun remove(changes: List<ExemptChange>, pkg: String, now: Instant): List<ExemptChange>
    fun cancelPendingAdd(changes: List<ExemptChange>, pkg: String, now: Instant): List<ExemptChange>
    fun pendingAdds(changes: List<ExemptChange>, now: Instant): Set<String>
    fun prune(changes: List<ExemptChange>, before: Instant): List<ExemptChange>
}
data class WarningDue(val thresholdMinutes: Int, val fired: Set<Int>)
object BlockRules {
    fun isBlocked(usage: Duration, limit: Duration): Boolean
    fun shouldCover(blocked: Boolean, foreground: String?, exempt: Set<String>, classifier: AppClassifier): Boolean
    fun dueWarning(remaining: Duration, fired: Set<Int>): WarningDue?
}
```

규칙:
- `LimitRules.change`: `requested`를 `[MIN_LIMIT, MAX_LIMIT]`로 맞춘다. `current`보다 작으면 한도감소변경이다: `current = requested`, `pending = null`. 크면 한도증가변경이다: `pending = (requested, UsageDay.at(now, zone).end)`. 같으면 `pending = null`.
- `LimitRules.resolve`: `pending`이 있고 `now >= effectiveFrom`이면 `current`로 올리고 `pending`을 지운다.
- `ExemptRules.add`(예외추가변경): `UsageDay.at(now, zone).end`를 `effectiveFrom`으로 하는 변경을 만들거나 고쳐서 그 시각의 집합에 `pkg`를 더한다.
- `ExemptRules.remove`(예외제거변경): `effectiveFrom = now`인 변경을 추가해 지금 집합에서 `pkg`를 빼고, `now`보다 뒤의 모든 변경에서도 `pkg`를 뺀다.
- `ExemptRules.cancelPendingAdd`: `now`보다 뒤의 변경에서만 `pkg`를 뺀다. `pendingAdds`는 "뒤의 변경에는 있고 지금 집합에는 없는" 패키지다.
- `ExemptRules.prune`: `before` 시각에 유효한 변경 하나와 그 뒤의 변경만 남긴다.
- `BlockRules.isBlocked`: `usage >= limit`.
- `BlockRules.shouldCover`: `blocked`이고 `foreground`가 `null`이 아니며 `classifier.blocks(foreground, exempt)`일 때 참.
- `BlockRules.dueWarning`: `remaining`이 0보다 크고 `Config.WARNING_MINUTES` 중 `remaining` 이상인 값이 있을 때, 그중 가장 작은 값이 `fired`에 없으면 그 값을 돌려주고 `fired`에는 `remaining` 이상인 값을 모두 넣는다. 그 외에는 `null`.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** `now = 2026-12-20 15:00 KST`, `nextReset = 2026-12-21 04:00 KST`.

```kotlin
// LimitRulesTest
// 한도증가변경은 다음 사용일부터: change(LimitState(3h, null), 4h, now, KST) == LimitState(3h, PendingLimit(4h, nextReset))
// 초기화 시각에 적용된다: resolve(위 결과, nextReset) == LimitState(4h, null); resolve(위 결과, nextReset - 1초)는 그대로
// 한도감소변경은 즉시: change(LimitState(3h, null), 2h, now, KST) == LimitState(2h, null)
// 예약이 있어도 줄이면 예약이 사라진다: change(LimitState(3h, PendingLimit(4h, nextReset)), 2h, now, KST) == LimitState(2h, null)
// 현재 값으로 되돌리면 예약 취소: change(LimitState(3h, PendingLimit(4h, nextReset)), 3h, now, KST) == LimitState(3h, null)
// 범위를 벗어난 값은 맞춘다: change(LimitState(3h, null), 1분, now, KST).current == 15분; change(LimitState(3h, null), 30h, now, KST).pending!!.value == 24h

// ExemptRulesTest — base = [ExemptChange(EPOCH, {a})]
// 예외추가변경은 다음 사용일부터: t = ExemptTimeline(add(base, "b", now, KST)); t.at(now) == {a}; t.at(nextReset) == {a, b}
// pendingAdds(add(base, "b", now, KST), now) == {b}
// 같은 날 두 번 추가해도 변경은 하나: add(add(base, "b", ...), "c", ...) 의 nextReset 집합 == {a, b, c}, 변경 개수 2
// 예외제거변경은 즉시: ExemptTimeline(remove(base, "a", now)).at(now) == {}; .at(now - 1초) == {a}
// 제거는 예약된 추가에도 반영된다: remove(add(base, "b", now, KST), "a", now) 의 nextReset 집합 == {b}
// 예약 취소: cancelPendingAdd(add(base, "b", now, KST), "b", now) 의 nextReset 집합 == {a}
// prune: prune([(EPOCH,{a}), (T1,{a,b}), (T2,{b})], T1 + 1시간) == [(T1,{a,b}), (T2,{b})]

// BlockRulesTest
// isBlocked(3h, 3h) == true; isBlocked(2h59m59s, 3h) == false
// shouldCover(true, "game", {}, c) == true; shouldCover(true, "launcher", {}, c) == false; shouldCover(true, "maps", {"maps"}, c) == false
// shouldCover(true, "dialer", {}, c) == false; shouldCover(true, null, {}, c) == false; shouldCover(false, "game", {}, c) == false
// dueWarning(31분, {}) == null
// dueWarning(30분, {}) == WarningDue(30, {30}); dueWarning(29분, {30}) == null
// dueWarning(5분, {30}) == WarningDue(5, {30, 5}); dueWarning(4분, {30, 5}) == null
// 건너뛰기(스펙 6.7): dueWarning(3분, {}) == WarningDue(5, {30, 5})
// dueWarning(Duration.ZERO, {}) == null; dueWarning(-1분, {}) == null
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** 세 파일을 구현한다.
- [ ] **Step 4:** 테스트 실행. Expected: PASS.
- [ ] **Step 5:** 커밋 `feat: 설정 변경 규칙과 차단 규칙 추가`. PR을 열고 멈춘다.

---

### Task 5: 엔진 (PR 4)

**Files:**
- Create: `core/LimitEngine.kt`
- Test: `core/LimitEngineTest.kt` (메모리 가짜 `FakeStore`, `FakeSource`를 테스트 파일 안에 둔다)

**Interfaces:**
- Consumes: Task 2~4 전부와 Task 6A의 `EventSource`.
- Produces:

```kotlin
data class DayRecord(val key: LocalDate, val usage: Duration)
data class Persisted(
    val onboarded: Boolean = false,
    val limit: LimitState? = null,
    val exemptChanges: List<ExemptChange> = emptyList(),
    val history: List<DayRecord> = emptyList(),
    val firedWarnings: Set<Int> = emptySet(),
    val firedDay: LocalDate? = null,
    val lastBlockedDay: LocalDate? = null,
)
interface SettingsStore {
    suspend fun load(): Persisted
    suspend fun update(transform: (Persisted) -> Persisted)
}
data class EngineState(
    val day: UsageDay, val usage: Duration, val limit: Duration, val remaining: Duration,
    val blocked: Boolean, val cover: Boolean, val warningMinutes: Int?, val measuring: Boolean,
)
class LimitEngine(store: SettingsStore, source: EventSource, roles: () -> SystemRoles, zone: () -> ZoneId) {
    suspend fun tick(now: Instant): EngineState?   // 첫 설정 전(onboarded == false 또는 limit == null)이면 null
}
```

`tick`의 순서:
1. `store.load()`. 첫 설정 전이면 `null`.
2. `day = UsageDay.at(now, zone())`. 엔진이 들고 있던 사용일과 다르거나 처음이면 "사용일 전환"을 한다: `LimitRules.resolve`를 적용하고, `firedDay != day.key`이면 `firedWarnings`를 비우고, `ExemptRules.prune(changes, day.start - STATE_LOOKBACK)`을 적용하고, 기록 채우기(아래)를 한 뒤 저장한다.
3. 재생기가 없거나, 사용일/예외 변경 목록/roles가 재생기를 만들 때와 다르면 새로 만들고 `source.events(day.start - STATE_LOOKBACK, now)`를 넣는다. 아니면 마지막으로 읽은 시각 이후의 이벤트만 넣는다.
4. `source.events`가 `null`이면 `measuring = false`이고 `cover = false`다(현재 앱을 알 수 없다). `blocked`는 `lastBlockedDay == day.key`로 정하고, `usage`는 이 엔진이 마지막으로 계산한 값을 쓰되 그런 값이 없으면 `blocked`일 때 `limit`, 아니면 `Duration.ZERO`다.
5. `blocked`이 참이 되면 `lastBlockedDay = day.key`를 저장한다. `cover`는 `BlockRules.shouldCover`로, 경고는 `BlockRules.dueWarning`으로 구하고 `fired`가 바뀌면 저장한다. `blocked`이면 경고는 `null`이다.
6. `remaining = max(limit - usage, 0)`.

기록 채우기: `day` 이전의 `HISTORY_DAYS`개 사용일 중 `history`에 없는 날마다, 그날의 이벤트(`start - STATE_LOOKBACK`부터 `end`까지)를 새 재생기로 재생해 `DayRecord`를 추가한다. `source.events`가 `null`인 날은 건너뛴다. `history`는 최근 `HISTORY_DAYS`개만 남긴다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** `runTest`를 쓴다. `FakeSource`는 이벤트 목록을 들고 구간으로 걸러 돌려주며, `denied = true`면 `null`을 돌려준다. 기본 저장값은 `onboarded = true`, `limit = LimitState(3h, null)`, `exemptChanges = [(EPOCH, {maps})]`.

```kotlin
// 첫 설정 전에는 null: Persisted() 로 tick → null
// 한도 전: 09:00~11:00 game 사용, tick(11:00) → usage 2h, remaining 1h, blocked false, cover false, measuring true
// 한도 도달: 09:00~ game 계속 사용, tick(12:00) → blocked true, cover true, remaining 0; store.lastBlockedDay == day.key
// 차단 중 예외 앱: 위에 Resumed(12:01, maps) 추가, tick(12:02) → blocked true, cover false, usage는 3h1m
// 차단 중 홈 화면: Resumed(12:01, launcher), tick(12:02) → blocked true, cover false
// 재시작 복구(스펙 5.7): 같은 store와 source로 새 LimitEngine을 만들어 tick(12:02) → 앞 엔진과 같은 usage, blocked true
// 사전 경고는 한 번만: tick(usage 2h30m 시점) → warningMinutes 30; 다음 tick(1초 뒤) → null; 새 엔진으로 tick해도 null
// 사용일 전환: tick(12-20 23:00) 뒤 tick(12-21 04:00) → usage 0, blocked false; store.history에 DayRecord(12-20, 그날 usage); firedWarnings 비어 있음
// 예약된 한도증가변경 적용: limit = LimitState(3h, PendingLimit(4h, 12-21 04:00)), tick(12-21 04:00) → limit 4h; store.limit == LimitState(4h, null)
// 꺼진 채 여러 날이 지남(Review Focus 4): 12-17, 12-18, 12-19에 이벤트가 있고 store.history가 비어 있을 때 tick(12-20 12:00) → history에 세 날의 기록이 있고 12-13 이전 날짜는 없음
// 권한이 꺼짐(Review Focus 3): 차단된 뒤 source.denied = true, tick → measuring false, blocked true, cover false, usage == limit, remaining 0
// 권한이 돌아옴: 이어서 source.denied = false, game이 현재 앱인 채 tick → measuring true, blocked true, cover true
// 권한이 꺼진 채 새 엔진: lastBlockedDay == day.key 인 store, denied source → blocked true, measuring false
// 권한이 꺼진 날은 기록을 만들지 않는다: denied 상태로 사용일 전환 → history에 그날이 없음
// 예외제거변경이 재생기에 반영된다: tick 후 store에 ExemptRules.remove(maps) 적용, maps 사용 이벤트 추가, tick → 제거 이후의 maps 시간이 usage에 더해짐
// 시간대 변경(Review Focus 2): zone을 KST에서 America/New_York으로 바꾼 뒤 tick → day가 새 시간대 기준이고 예외 없음
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** `LimitEngine`을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest`. Expected: 전체 PASS.
- [ ] **Step 5:** 커밋 `feat: 한 번의 tick으로 차단을 판단하는 엔진 추가`. PR을 열고 멈춘다.

---

### Task 6B: 저장소 어댑터 (PR 5 시작)

**Files:**
- Create: `data/DataStoreSettings.kt`, `data/PersistedJson.kt`
- Modify: `Persisted`와 그 안의 타입(`LimitState`, `PendingLimit`, `ExemptChange`, `DayRecord`)이 있는 `core` 파일(직렬화 표시 추가)
- Test: `app/src/test/java/app/phonelimit/data/PersistedJsonTest.kt`

**Interfaces:**
- Consumes: Task 5의 `SettingsStore`, `Persisted`.
- Produces:

```kotlin
class DataStoreSettings(context: Context) : SettingsStore { val flow: Flow<Persisted> }
object PersistedJson { fun encode(p: Persisted): String; fun decode(s: String?): Persisted }
```

정해 둔 것:
- `Persisted`는 JSON 문자열 하나로 DataStore의 키 하나에 저장한다. `decode(null)`과 해석할 수 없는 문자열은 `Persisted()`를 돌려준다.
- 직렬화 표시는 `core`의 타입에 직접 붙인다(Global Constraints). 필드와 시그니처는 바꾸지 않는다. `java.time` 타입을 JSON으로 옮기는 방법은 구현자가 정하되 `core`가 안드로이드에 의존하지 않게 한다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.**

```kotlin
// PersistedJsonTest
// 왕복: 모든 필드를 채운 Persisted(예약된 한도, 변경 2개, 기록 2개, fired {30}, firedDay, lastBlockedDay) → decode(encode(p)) == p
// decode(null) == Persisted(); decode("깨진 문자열") == Persisted()
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** 두 파일을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 5:** 커밋 `feat: 설정 저장소 어댑터 추가`.

---

### Task 7: 서비스, 알림, 차단 화면 (PR 5 끝)

**Files:**
- Create: `service/LimitService.kt`, `service/BlockOverlay.kt`, `service/Notifications.kt`, `service/BootReceiver.kt`
- Modify: `docs/device-checklist.md`, `app/src/main/AndroidManifest.xml`, `ui/MainActivity.kt`(Task 6A의 임시 디버그 화면에서 `오버레이 시험`을 빼고 "한도 1분으로 시작" 버튼과 현재 `EngineState` 표시를 더한다)

**Interfaces:**
- Consumes: `LimitEngine`, `EngineState`, Task 6A와 6B의 전부.
- Produces:

```kotlin
class LimitService : Service() {
    companion object {
        val state: StateFlow<EngineState?>
        fun start(context: Context)
    }
}
class BlockOverlay(context: Context) { fun show(resetAt: Instant); fun hide() }
object Notifications {
    const val ONGOING_ID = 1
    fun ensureChannels(c: Context)
    fun ongoing(c: Context, s: EngineState?): Notification
    fun warn(c: Context, remaining: Duration)
    fun permissionNeeded(c: Context)
}
```

정해 둔 것:
- 서비스는 `foregroundServiceType="specialUse"`이고 `START_STICKY`다. Manifest에 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 값으로 `screen time self-limit`를 넣는다.
- 화면이 켜져 있는 동안만 `Config.POLL_INTERVAL_MS`마다 `engine.tick(Instant.now())`를 부른다. `ACTION_SCREEN_OFF`에서 반복을 멈추고 오버레이를 걷으며, `ACTION_SCREEN_ON`과 `ACTION_USER_PRESENT`에서 다시 시작한다.
- roles는 서비스 시작과 `ACTION_PACKAGE_ADDED`/`REMOVED`/`CHANGED` 수신 때 다시 알아낸다.
- `tick` 결과 처리: `cover`이면 `overlay.show(day.end)`, 아니면 `hide()`. `warningMinutes`가 있으면 `Notifications.warn(remaining)`. `measuring`이 거짓이거나 `Permissions.canOverlay`가 거짓이면 `permissionNeeded`. 상시 알림은 분 단위 표시가 바뀔 때만 갱신한다.
- 오버레이는 `TYPE_APPLICATION_OVERLAY`, 전체 화면, 불투명 배경의 일반 `View`(Compose 아님)다. 터치를 아래 앱에 넘기지 않는다. 내용: `오늘의 사용 시간을 모두 썼습니다`, `HH:MM에 다시 쓸 수 있습니다`(초기화 시각), `홈으로` 버튼(`CATEGORY_HOME` 인텐트 실행). 그 외 조작은 없다.
- 알림 문구: 상시 `남은 사용 시간 H시간 M분`, 차단 중 `차단 중 · HH:MM에 풀립니다`, 사전 경고 `사용 시간이 M분 남았습니다`(M은 실제 남은 분), 권한 `측정이 멈췄습니다. 눌러서 권한을 다시 켜 주세요`(누르면 앱이 열린다).
- 채널: 상시는 `IMPORTANCE_LOW`, 사전 경고와 권한 안내는 `IMPORTANCE_HIGH`.
- `BootReceiver`는 `BOOT_COMPLETED`에서 저장값의 `onboarded`가 참이면 `LimitService.start`를 부른다.

- [ ] **Step 1:** 네 파일, Manifest, 임시 디버그 화면을 구현한다.
- [ ] **Step 2:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 3:** `./gradlew :app:installDebug` 뒤 본인 폰에서 아래 목록을 하나씩 확인하고, 각 항목의 결과(통과/실패와 본 것)를 `docs/device-checklist.md`에 적는다. 실패한 항목은 고친 뒤 다시 확인한다.

  1. 권한 세 개를 켜고 한도 1분으로 시작하면 상시 알림에 남은 시간이 보인다.
  2. 일반 앱을 1분 쓰면 그 앱 위에 차단 화면이 뜬다(지연 2초 이내).
  3. 차단 화면에서 터치가 아래 앱에 전달되지 않는다. `홈으로`를 누르면 홈 화면이 보인다.
  4. 차단 중 홈 화면, 설정, 전화 앱은 열린다. 다른 일반 앱은 다시 덮인다.
  5. 차단 중 다른 폰으로 전화를 걸면 수신 화면이 가려지지 않고 받을 수 있으며, 통화 중 화면도 가려지지 않는다.
  6. 차단 중 음악이나 영상의 소리는 덮인 뒤에도 계속 난다.
  7. 차단 중 덮인 앱의 알림을 누르면 앱이 열렸다가 다시 덮인다.
  8. 화면 분할로 일반 앱 두 개를 띄우면 덮인다.
  9. 최근 앱 목록에서 이 앱을 밀어 없애도 서비스가 살아 있거나 곧 되살아난다.
  10. 설정에서 이 앱을 강제 종료하면 차단이 풀린다. 앱을 다시 열면 같은 사용 시간으로 차단이 돌아온다.
  11. 폰을 재부팅하면 앱을 열지 않아도 상시 알림이 다시 나타나고 차단이 유지된다.
  12. 사용 정보 접근을 끄면 권한 안내 알림이 뜬다. 다시 켜면 측정이 이어진다.
  13. 화면을 끄고 10분 둔 뒤에도 사용 시간이 늘지 않는다.
  14. 삼성의 절전(사용하지 않는 앱 절전)을 기본값으로 둔 채 하룻밤 뒤에도 서비스가 살아 있는지 본다. 죽었다면 필요한 절전 예외 설정을 적는다(Task 8의 안내 문구에 쓴다).

- [ ] **Step 4:** 커밋 `feat: 차단 서비스, 알림, 차단 화면 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.

---

### Task 8: 첫 설정과 설정 화면 (PR 6)

**Files:**
- Create: `data/InstalledApps.kt`, `data/SettingsRepository.kt`, `ui/AppViewModel.kt`, `ui/OnboardingScreen.kt`, `ui/SettingsScreen.kt`
- Modify: `ui/MainActivity.kt`(임시 디버그 화면 제거, 화면 전환)
- Test: `app/src/test/java/app/phonelimit/data/SettingsRepositoryTest.kt`

**Interfaces:**
- Consumes: `SettingsStore`, `LimitRules`, `ExemptRules`, `SystemRoles`, `Permissions`, `UsageEventSource.approxDailyAverage`.
- Produces:

```kotlin
data class AppInfo(val pkg: String, val label: String)
class InstalledApps(context: Context) { fun launchable(excluding: Set<String>): List<AppInfo> }   // 이름순

class SettingsRepository(store: SettingsStore, clock: () -> Instant, zone: () -> ZoneId) {
    suspend fun completeOnboarding(limit: Duration, exempt: Set<String>)
    suspend fun changeLimit(requested: Duration)
    suspend fun cancelPendingLimit()
    suspend fun addExempt(pkg: String)
    suspend fun removeExempt(pkg: String)
    suspend fun cancelPendingExempt(pkg: String)
}
fun suggestedLimit(average: Duration?): Duration
```

정해 둔 것:
- `completeOnboarding`은 `LimitState(limit, null)`과 `[ExemptChange(Instant.EPOCH, exempt)]`를 저장하고 `onboarded = true`로 만든다. 첫 설정의 값은 즉시 유효하다. 이미 `onboarded`이면 아무것도 하지 않는다.
- `suggestedLimit`: 평균 × `SUGGESTION_RATIO`를 `LIMIT_STEP_MINUTES` 단위로 내림하고 `[MIN_LIMIT, MAX_LIMIT]`로 맞춘다. 평균이 `null`이면 3시간.
- 첫 설정의 순서: ① 권한(사용 정보 접근, 다른 앱 위에 표시, 알림은 필수라서 모두 켜져야 다음으로 간다. 배터리 최적화 제외는 권하되 건너뛸 수 있다. Task 6A, 7의 기기 확인에서 적어 둔 안내를 여기에 넣는다) → ② 예외 앱 고르기 → ③ 일일 한도 정하기 → 서비스 시작.
- ②의 안내 문구: `차단 중에는 여기서 고른 앱만 쓸 수 있습니다. 연장은 없고, 나중에 추가한 앱은 다음 날부터 적용됩니다. 메신저, 인증 앱, 지도, 은행 앱이 필요한지 확인하세요.` 전화와 설정은 `항상 예외`로 표시하고 끌 수 없다.
- ③은 `지난 7일 하루 평균 약 H시간 M분`과 제안값을 보여주고 15분 단위로 조절한다.
- 설정 화면: 일일 한도 조절(예약이 있으면 `내일 04:00부터 H시간 M분` 표시와 `예약 취소`), 예외 앱 목록(예약된 추가에는 `다음 사용일부터`와 `취소`), 앱 추가. 초기화 시각과 사전 경고 시점은 화면에 없다.
- 한도를 늘리거나 예외 앱을 추가할 때 `다음 사용일(HH:MM)부터 적용됩니다`를 그 자리에서 보여준다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** `FakeStore`, 고정 시각 `2026-12-20 15:00 KST`.

```kotlin
// completeOnboarding(3h, {maps}) → store: onboarded true, limit == LimitState(3h, null), ExemptTimeline(exemptChanges).at(EPOCH + 1초) == {maps}
// 이미 onboarded인 store에 completeOnboarding(5h, {}) → 바뀌지 않음(반목표: 첫 설정을 다시 밟아 한도를 올릴 수 없다)
// changeLimit(4h) → pending(4h, 12-21 04:00 KST), current 3h
// changeLimit(2h) → current 2h, pending null
// addExempt("bank") → 지금 집합에 없음, 12-21 04:00 집합에 있음; cancelPendingExempt("bank") → 12-21 04:00 집합에도 없음
// removeExempt("maps") → 지금 집합에 없음
// suggestedLimit(6h) == 4h45m (6h × 0.8 = 4h48m을 15분 단위로 내림)
// suggestedLimit(10분) == 15분; suggestedLimit(null) == 3h
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** 파일들을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 5:** `./gradlew :app:installDebug` 뒤 본인 폰에서 앱 데이터를 지우고 첫 설정을 끝까지 한 번 밟아 서비스가 시작되는지 본다. 결과를 `docs/device-checklist.md`에 적는다.
- [ ] **Step 6:** 커밋 `feat: 첫 설정과 설정 화면 추가`. PR을 열고 멈춘다.

---

### Task 9: 첫 화면과 마무리 (PR 7)

**Files:**
- Create: `ui/HomeScreen.kt`
- Modify: `ui/MainActivity.kt`, `ui/AppViewModel.kt`, `docs/device-checklist.md`, `README.md`(설치 방법과 탈출구 설명)

**Interfaces:**
- Consumes: `LimitService.state`, `DataStoreSettings.flow`(기록), `Permissions`.

정해 둔 것:
- 첫 화면: 오늘 사용일의 `사용 시간 H시간 M분`과 `남은 시간 H시간 M분`을 크게, 차단 중이면 `차단 중 · HH:MM에 풀립니다`. 아래에 지난 7 사용일의 막대(날짜 라벨, 일일 한도 선). 기록이 없는 날은 빈 칸으로 둔다.
- 필수 권한이 꺼져 있으면 첫 화면 맨 위에 `측정이 멈췄습니다` 띠와 권한 열기 버튼을 보여준다.
- 앱을 열 때 `onboarded`이면 `LimitService.start`를 부른다(강제 종료 뒤 복귀 경로).
- `README.md`에 설치 명령, 필요한 권한, "급할 때는 앱을 강제 종료하거나 삭제한다"를 적는다.

- [ ] **Step 1:** 구현한다.
- [ ] **Step 2:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 3:** 앱 데이터를 지우고(`adb shell pm clear app.phonelimit`) 새로 설치한 것처럼 본인 폰에서 확인해 `docs/device-checklist.md`에 결과를 적는다.

  1. 첫 설정에서 권한 세 개를 켜기 전에는 다음으로 넘어갈 수 없다.
  2. 예외 앱 화면에 전화와 설정이 `항상 예외`로 보이고 끌 수 없다.
  3. 일일 한도 화면에 지난 7일 평균과 그 80% 제안값이 보인다.
  4. 첫 설정을 마치면 설치 전에 쓴 시간도 오늘 사용 시간에 들어 있다.
  5. 설정에서 한도를 늘리면 `예약`으로 보이고 오늘의 남은 시간은 그대로다. `예약 취소`가 된다.
  6. 한도를 줄이면 남은 시간이 즉시 줄어든다.
  7. 예외 앱을 추가하면 `다음 사용일부터`로 보이고 차단 중에는 그 앱이 여전히 덮인다.
  8. 예외 앱을 빼면 즉시 그 앱 사용이 세어지고, 빼기 전에 쓴 시간은 더해지지 않는다.
  9. 남은 시간이 30분, 5분일 때 알림이 한 번씩 온다.
  10. 다음 날 4시 이후 사용 시간이 0에서 시작하고, 어제의 막대가 생기며, 예약한 변경이 적용되어 있다.
  11. 앱을 삭제할 수 있다(설정 > 앱 > 삭제가 막히지 않는다).
  12. Task 7 목록의 2, 5, 10, 11번을 최종 빌드로 다시 확인한다.

- [ ] **Step 4:** 커밋 `feat: 첫 화면과 7일 기록 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.
- [ ] **Step 5:** PR 4가 병합되면 본인에게 실사용 검증 일수(스펙 5.9)를 정해 달라고 요청한다.
