# 이슈 #10: 차단 판단 엔진

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 5: 엔진 (PR 4)

**Files:**
- Create: `core/LimitEngine.kt`
- Test: `core/LimitEngineTest.kt` (메모리 가짜 `FakeStore`, `FakeSource`를 테스트 파일 안에 둔다)

**Interfaces:**
- Consumes: [`9-usage-rules.md`](9-usage-rules.md)의 `Config`, `UsageDay`, `AppClassifier`, `ExemptChange`, `ExemptTimeline`, `UsageReplayer`, `UsageSnapshot`, `PendingLimit`, `LimitState`, `LimitRules`, `ExemptRules`, `WarningDue`, `BlockRules`. [`8-device-probe.md`](8-device-probe.md)의 `EventSource`, `UsageEvent` 계열, `SystemRoles`.
- Produces:

```kotlin
data class DayRecord(val key: LocalDate, val usage: Duration)
data class Persisted(
    val onboarded: Boolean = false,
    val limit: LimitState? = null,
    val exemptChanges: List<ExemptChange> = emptyList(),
    val history: List<DayRecord> = emptyList(),
    val firedWarnings: Set<Int> = emptySet(),
    val firedDay: Instant? = null,        // 사용일의 시작 시각
    val lastBlockedDay: Instant? = null,  // 사용일의 시작 시각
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

`firedDay`와 `lastBlockedDay`는 날짜가 아니라 사용일의 시작 시각이다. 시간대가 바뀌면 다른 사용일의 날짜가 같을 수 있다.

`tick`의 순서:
1. `store.load()`. 첫 설정 전이면 `null`.
2. `day = UsageDay.at(now, zone())`. 엔진이 들고 있던 사용일과 다르거나 처음이면 "사용일 전환"을 한다: `firedDay != day.start`이면 `firedWarnings`를 비우고, 기록 채우기(아래)를 하고, 지난 `HISTORY_DAYS`개 사용일 중 가장 오래된 것의 `start - STATE_LOOKBACK`을 기준으로 `ExemptRules.prune`을 적용한 뒤 저장한다. 이어서 사용일 전환과 무관하게 `tick`마다 `LimitRules.resolve`를 적용한다. 값이 바뀌면 `firedWarnings`를 비우고 함께 저장한다.
3. 재생기가 없거나, 사용일/예외 변경 목록/roles가 재생기를 만들 때와 다르거나, `now`가 마지막으로 읽은 시각보다 늦지 않으면(시계가 뒤로 감) 새로 만들고 `source.events(day.start - STATE_LOOKBACK, now)`를 넣는다. 아니면 마지막으로 읽은 시각 이후의 이벤트만 넣는다.
4. `source.events`가 `null`이면 `measuring = false`이고 `cover = false`다(현재 앱을 알 수 없다). `blocked`는 `lastBlockedDay == day.start`로 정하고, `usage`는 이 엔진이 이 사용일에 마지막으로 계산한 값을 쓰되 그런 값이 없으면 `blocked`일 때 `limit`, 아니면 `Duration.ZERO`다.
5. 측정 중의 `blocked`은 `BlockRules.isBlocked`이거나 `lastBlockedDay == day.start`이다. 다시 계산한 `usage`가 `limit`보다 작아져도 그 사용일의 차단은 풀리지 않는다. `blocked`이 참이 되면 `lastBlockedDay = day.start`를 저장한다. `cover`는 `BlockRules.shouldCover`로, 경고는 `BlockRules.dueWarning`으로 구하고 `fired`가 바뀌면 저장한다. `blocked`이면 경고는 `null`이다.
6. `remaining = max(limit - usage, 0)`.

기록 채우기: `day` 이전의 `HISTORY_DAYS`개 사용일 중 `history`에 없는 날마다, 그날의 이벤트(`start - STATE_LOOKBACK`부터 `end`까지)를 새 재생기로 재생해 `DayRecord`를 추가한다. `source.events`가 `null`인 날은 건너뛴다. `history`는 지난 `HISTORY_DAYS`개 사용일에 드는 날짜의 기록만 남긴다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.** `runTest`를 쓴다. `FakeSource`는 이벤트 목록을 들고 구간으로 걸러 돌려주며, `denied = true`면 `null`을 돌려준다. 기본 저장값은 `onboarded = true`, `limit = LimitState(3h, null)`, `exemptChanges = [(EPOCH, {maps})]`.

```kotlin
// 첫 설정 전에는 null: Persisted() 로 tick → null
// 한도 전: 09:00~11:00 game 사용, tick(11:00) → usage 2h, remaining 1h, blocked false, cover false, measuring true
// 한도 도달: 09:00~ game 계속 사용, tick(12:00) → blocked true, cover true, remaining 0; store.lastBlockedDay == day.start
// 차단 중 예외 앱: 위에 Resumed(12:01, maps) 추가, tick(12:02) → blocked true, cover false, usage는 3h1m
// 차단 중 홈 화면: Resumed(12:01, launcher), tick(12:02) → blocked true, cover false
// 재시작 복구(스펙 5.7): 같은 store와 source로 새 LimitEngine을 만들어 tick(12:02) → 앞 엔진과 같은 usage, blocked true
// 사전 경고는 한 번만: tick(usage 2h30m 시점) → warningMinutes 30; 다음 tick(1초 뒤) → null; 새 엔진으로 tick해도 null
// 사용일 전환: tick(12-20 23:00) 뒤 tick(12-21 04:00) → usage 0, blocked false; store.history에 DayRecord(12-20, 그날 usage); firedWarnings 비어 있음
// 예약된 한도증가변경 적용: limit = LimitState(3h, PendingLimit(4h, 12-21 04:00)), tick(12-21 04:00) → limit 4h; store.limit == LimitState(4h, null)
// 꺼진 채 여러 날이 지남(Review Focus 4): 12-17, 12-18, 12-19에 이벤트가 있고 store.history가 비어 있을 때 tick(12-20 12:00) → history에 세 날의 기록이 있고 12-13 이전 날짜는 없음
// 권한이 꺼짐(Review Focus 3): 차단된 뒤 source.denied = true, tick → measuring false, blocked true, cover false, usage == limit, remaining 0
// 권한이 돌아옴: 이어서 source.denied = false, game이 현재 앱인 채 tick → measuring true, blocked true, cover true
// 권한이 꺼진 채 새 엔진: lastBlockedDay == day.start 인 store, denied source → blocked true, measuring false
// 권한이 꺼진 날은 기록을 만들지 않는다: denied 상태로 사용일 전환 → history에 그날이 없음
// 예외제거변경이 재생기에 반영된다: tick 후 store에 ExemptRules.remove(maps) 적용, maps 사용 이벤트 추가, tick → 제거 이후의 maps 시간이 usage에 더해짐
// 시간대 변경(Review Focus 2): zone을 KST에서 America/New_York으로 바꾼 뒤 tick → day가 새 시간대 기준이고 예외 없음
// 시간대가 바뀌어 날짜가 같은 새 사용일: 이전 차단이 이어지지 않고 사전 경고를 다시 낸다
// 시간대가 바뀌어 예약 시각이 사용일 도중에 옴: 그 시각의 tick부터 새 한도이고, 새 한도에 맞춰 사전 경고를 다시 낸다
// 시계가 뒤로 감: tick(11:00) 뒤 tick(10:00) → measuring true, usage는 10:00까지의 값
// 시계가 앞으로 갔다 돌아옴: 끝나지 않은 사용일의 기록을 버리고, 그날이 끝난 뒤 다시 채운다
// 예외제거변경 전에 쓴 시간은 끝난 사용일의 기록에도 들어가지 않는다
// 차단된 뒤 roles가 바뀌어 usage가 limit보다 작아짐 → blocked true
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** `LimitEngine`을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest`. Expected: 전체 PASS.
- [ ] **Step 5:** 커밋 `feat: 한 번의 tick으로 차단을 판단하는 엔진 추가`. PR을 열고 멈춘다.
