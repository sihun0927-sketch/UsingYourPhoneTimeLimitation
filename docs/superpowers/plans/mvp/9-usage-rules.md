# 이슈 #9: 사용 시간 계산과 규칙

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 2: 상수, 사용일, 분류 (PR 3 시작)

**Files:**
- Create: `core/Config.kt`, `core/UsageDay.kt`, `core/AppClassifier.kt`, `core/ExemptTimeline.kt`
- Test: `core/UsageDayTest.kt`, `core/AppClassifierTest.kt`, `core/ExemptTimelineTest.kt`

**Interfaces:**
- Consumes: [`8-device-probe.md`](8-device-probe.md)의 `UsageEvent` 계열과 `SystemRoles`.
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

## Task 3: 사용 시간 계산 (PR 3)

**Files:**
- Create: `core/UsageReplayer.kt`
- Test: `core/UsageReplayerTest.kt`

**Interfaces:**
- Consumes: 이 파일 Task 2의 `UsageDay`, `AppClassifier`, `ExemptTimeline`. [`8-device-probe.md`](8-device-probe.md)의 `UsageEvent`.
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

## Task 4: 설정 변경 규칙과 차단 규칙 (PR 3 끝)

**Files:**
- Create: `core/LimitRules.kt`, `core/ExemptRules.kt`, `core/BlockRules.kt`
- Test: `core/LimitRulesTest.kt`, `core/ExemptRulesTest.kt`, `core/BlockRulesTest.kt`

**Interfaces:**
- Consumes: 이 파일 Task 2의 `UsageDay`, `ExemptChange`, `ExemptTimeline`, `AppClassifier`, `Config`.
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
