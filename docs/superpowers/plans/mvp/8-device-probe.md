# 이슈 #8: 기기 확인

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 6A: 기기 확인 (PR 2)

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
  - `alwaysExempt` = 기본 전화 앱(`TelecomManager.defaultDialerPackage`) + `android.telecom.InCallService`를 구현한 시스템 앱 중 통화 화면이 있다고 선언한 것(메타데이터 `android.telecom.IN_CALL_SERVICE_UI`가 `true`)과 uid가 `Process.BLUETOOTH_UID`인 것 + `Settings.ACTION_SETTINGS`를 처리하는 앱 + 긴급 통화 화면을 처리하는 앱(`com.android.emergency` 인텐트 대상이 있으면).
  - `home` = `CATEGORY_HOME` 인텐트의 기본 대상.
  - `uncounted` = 자기 패키지 + `com.android.systemui` + 패키지 설치/삭제(`ACTION_INSTALL_PACKAGE`, `ACTION_DELETE` 대상) + 권한 창(`android.content.pm.action.REQUEST_PERMISSIONS` 대상. `permissionControllerPackageName`은 공개 SDK에 없다) + 알람 울림 화면을 가진 기본 시계 앱(`AlarmClock.ACTION_SHOW_ALARMS` 대상).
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
- [ ] **Step 5:** `./gradlew :app:installDebug` 뒤 본인 폰에서 아래 목록을 항목마다 적힌 몫대로 확인하고(공통 파일의 [기기 확인의 몫](common.md#기기-확인의-몫)) 각 항목의 결과를 `docs/device-checklist.md`에 적는다.

  1. **[에이전트]** 제한된 설정(스펙 9절): adb로 설치한 상태에서 사용 정보 접근과 다른 앱 위에 표시를 설정에서 켤 수 있다. 막혀 있으면 푸는 방법을 적는다(Task 8의 권한 안내에 쓴다).
     - 통과: 설정 화면에서 스위치를 켠 뒤 디버그 화면에 두 권한이 켜짐으로 보인다. `appops set`으로 켠 것은 통과가 아니다(설정에서 켤 수 있는지를 보는 항목이다).
  2. **[에이전트]** 역할: `역할 보기`에서 전화 앱, 통화 중 화면, One UI 홈, 설정이 맞는 집합에 들어 있다. 빠진 역할이 있으면 알아내는 방법을 고친다(패키지 이름을 고정하지 않는다).
     - 통과: `역할 보기`의 `alwaysExempt`에 기본 전화 앱, 통화 중 화면, 설정의 패키지가, `home`에 One UI 홈의 패키지가 보인다. 맞는 패키지는 `telecom get-default-dialer`, `cmd package query-services -a android.telecom.InCallService`, `cmd package resolve-activity`(설정과 홈 인텐트)의 출력과 견준다.
  3. **[사람]** 이벤트: 앱 두 개를 오가고, 화면을 껐다 켜고, 잠금을 푼 뒤 `최근 이벤트`에 `AppResumed`/`AppPaused`, `ScreenOn`/`ScreenOff`, `KeyguardShown`/`KeyguardHidden`이 실제 순서대로 보인다. 오지 않는 종류가 있으면 적는다.
  4. **[에이전트]** 오버레이: `오버레이 시험` 뒤 다른 앱으로 가면 그 위가 덮이고 터치가 아래 앱에 전달되지 않는다. 걷힌 뒤에는 정상으로 돌아온다.
     - 통과: 다른 앱이 앞에 있을 때 "덮임"이 보이고, 아래 앱의 버튼 자리를 탭해도 걷힌 뒤 그 앱의 화면이 탭하기 전과 같다. 걷힌 뒤 같은 자리를 탭하면 버튼이 반응한다.
  5. **[사람]** 오버레이가 떠 있는 동안 다른 폰으로 전화를 걸어 수신 화면이 어떻게 보이는지 적는다(Task 7의 참고 자료다. 통과/실패 항목이 아니다).

- [ ] **Step 6:** 1~4 중 고칠 수 없는 실패가 있으면 이슈 #8의 완료 조건대로 멈추고 보고한다. 접근 방법을 다시 정해야 한다.
- [ ] **Step 7:** 커밋 `feat: 사용 기록과 시스템 역할 어댑터, 기기 확인 화면 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.
