# 이슈 #12: 첫 설정과 설정 화면

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 8: 첫 설정과 설정 화면 (PR 6)

**Files:**
- Create: `data/InstalledApps.kt`, `data/SettingsRepository.kt`, `ui/AppViewModel.kt`, `ui/OnboardingScreen.kt`, `ui/SettingsScreen.kt`
- Modify: `ui/MainActivity.kt`(임시 디버그 화면 제거, 화면 전환)
- Test: `app/src/test/java/app/phonelimit/data/SettingsRepositoryTest.kt`

**Interfaces:**
- Consumes: [`10-limit-engine.md`](10-limit-engine.md)의 `SettingsStore`, `Persisted`. [`9-usage-rules.md`](9-usage-rules.md)의 `Config`, `UsageDay`, `PendingLimit`, `LimitState`, `LimitRules`, `ExemptChange`, `ExemptTimeline`, `ExemptRules`. [`8-device-probe.md`](8-device-probe.md)의 `SystemRoles`, `SystemRolesResolver`, `Permissions`, `UsageEventSource.approxDailyAverage`. [`11-service-blocking.md`](11-service-blocking.md)의 `DataStoreSettings`, `LimitService`.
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
- [ ] **Step 5:** **[에이전트]** `./gradlew :app:installDebug` 뒤 앱 데이터를 지우고 이슈 #12의 완료 조건에 있는 본인 폰 확인을 한다. 결과를 `docs/device-checklist.md`에 적는다.
  - 통과: 권한, 예외 앱 고르기, 일일 한도 정하기 화면을 차례로 지나 첫 설정을 마치면 `dumpsys activity services app.phonelimit`에 `LimitService`가 `isForeground=true`로 있고, 알림 목록에 `남은 사용 시간 H시간 M분`(이미 한도를 넘겼으면 `차단 중 · HH:MM에 풀립니다`)이 있다. 몫과 알림 목록을 보는 방법은 공통 파일의 [기기 확인의 몫](common.md#기기-확인의-몫)을 따른다.
- [ ] **Step 6:** 커밋 `feat: 첫 설정과 설정 화면 추가`. PR을 열고 멈춘다.
