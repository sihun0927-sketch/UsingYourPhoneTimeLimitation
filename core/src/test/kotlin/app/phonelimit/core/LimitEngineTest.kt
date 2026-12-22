package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitEngineTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val newYork = ZoneId.of("America/New_York")
    private var zone = kst
    private var roles =
        SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui"))

    private val today = LocalDate.of(2026, 12, 20)
    private val setUp = Persisted(
        onboarded = true,
        limit = LimitState(hours(3), null),
        exemptChanges = listOf(ExemptChange(Instant.EPOCH, setOf("maps"))),
    )
    private val source = FakeSource()

    /** 2026년 12월 [date]일의 KST 시각. */
    private fun t(time: String, date: Int = 20): Instant =
        LocalDateTime.parse("2026-12-${date}T$time").atZone(kst).toInstant()

    private fun hours(n: Long) = Duration.ofHours(n)
    private fun minutes(n: Long) = Duration.ofMinutes(n)

    private fun engine(store: SettingsStore) = LimitEngine(store, source, { roles }, { zone })

    private suspend fun LimitEngine.state(now: Instant): EngineState = checkNotNull(tick(now))

    /** [at]에 [from]을 떠나 [to]로 옮겨 간다. */
    private fun switch(from: String, to: String, at: Instant) {
        source.events += listOf(paused(at, from), resumed(at, to), stopped(at, from))
    }

    /** [from]에 화면을 켜 [pkg]를 쓰기 시작한다. */
    private fun open(pkg: String, from: Instant) {
        source.events += listOf(ScreenOn(from), KeyguardHidden(from), resumed(from, pkg))
    }

    private fun use(pkg: String, from: Instant, to: Instant) {
        open(pkg, from)
        source.events += ScreenOff(to)
    }

    @Test
    fun `첫 설정 전에는 판단을 내지 않는다`() = runTest {
        assertNull(engine(FakeStore(Persisted())).tick(t("12:00")))
        assertNull(engine(FakeStore(setUp.copy(onboarded = false))).tick(t("12:00")))
        assertNull(engine(FakeStore(setUp.copy(limit = null))).tick(t("12:00")))
    }

    @Test
    fun `한도 전에는 남은 시간을 알려 주고 차단하지 않는다`() = runTest {
        use("game", t("09:00"), t("11:00"))
        val expected = EngineState(
            day = UsageDay.at(t("11:00"), kst),
            usage = hours(2),
            limit = hours(3),
            remaining = hours(1),
            blocked = false,
            cover = false,
            pushOut = false,
            warningMinutes = null,
            measuring = true,
        )
        assertEquals(expected, engine(FakeStore(setUp)).tick(t("11:00")))
    }

    @Test
    fun `일일 한도에 도달하면 차단하고 덮는다`() = runTest {
        val store = FakeStore(setUp)
        open("game", t("09:00"))
        val state = engine(store).state(t("12:00"))
        assertTrue(state.blocked)
        assertTrue(state.cover)
        assertEquals(Duration.ZERO, state.remaining)
        assertNull(state.warningMinutes)
        assertEquals(t("04:00"), store.saved.lastBlockedDay)
    }

    @Test
    fun `차단 중 예외 앱은 덮지 않는다`() = runTest {
        open("game", t("09:00"))
        switch("game", "maps", t("12:01"))
        val state = engine(FakeStore(setUp)).state(t("12:02"))
        assertTrue(state.blocked)
        assertFalse(state.cover)
        assertEquals(minutes(181), state.usage)
        assertEquals(Duration.ZERO, state.remaining)
    }

    @Test
    fun `차단 중 홈 화면은 덮지 않는다`() = runTest {
        open("game", t("09:00"))
        switch("game", "launcher", t("12:01"))
        val state = engine(FakeStore(setUp)).state(t("12:02"))
        assertTrue(state.blocked)
        assertFalse(state.cover)
    }

    /** 차단된 뒤 [pkg] 위에 game을 PiP 화면으로 남긴다. */
    private fun leaveInPip(pkg: String, at: Instant) {
        source.events += listOf(paused(at, "game"), resumed(at, pkg))
    }

    @Test
    fun `차단 중 PiP 화면은 덮지 않고 일시정지된 지 3초부터 밀어낸다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        leaveInPip("maps", t("12:01:00"))
        assertFalse(engine.state(t("12:01:02")).pushOut)
        val state = engine.state(t("12:01:03"))
        assertTrue(state.pushOut)
        assertFalse(state.cover)
    }

    @Test
    fun `밀어낸 뒤에도 같은 화면이 보이면 10초마다 다시 밀어낸다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        leaveInPip("launcher", t("12:01:00"))
        val pushedAt = (1L..30L).filter { engine.state(t("12:01:00").plusSeconds(it)).pushOut }
        assertEquals(listOf(3L, 13L, 23L), pushedAt)
    }

    @Test
    fun `밀어낸 뒤 새로 생긴 PiP 화면은 앞의 간격을 기다리지 않고 밀어낸다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        leaveInPip("launcher", t("12:01:00"))
        assertTrue(engine.state(t("12:01:03")).pushOut)
        source.events += listOf(
            stopped(t("12:01:04"), "game"),
            resumed(t("12:01:05"), "game"),
            paused(t("12:01:06"), "game"),
        )
        assertFalse(engine.state(t("12:01:08")).pushOut)
        assertTrue(engine.state(t("12:01:09")).pushOut)
    }

    @Test
    fun `시계가 뒤로 가도 PiP 화면을 다시 밀어낸다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        leaveInPip("launcher", t("12:01:00"))
        assertTrue(engine.state(t("12:30:00")).pushOut)
        assertTrue(engine.state(t("12:10:00")).pushOut)
    }

    @Test
    fun `이어서 판단해도 엔진을 새로 만들어도 사용 시간과 차단 상태가 같다`() = runTest {
        val store = FakeStore(setUp)
        val first = engine(store)
        open("game", t("09:00"))
        first.tick(t("10:00"))
        switch("game", "maps", t("10:30"))
        switch("maps", "game", t("11:00"))
        assertEquals(hours(2), first.state(t("11:30")).usage)
        val before = first.state(t("12:40"))
        assertEquals(minutes(190), before.usage)
        assertTrue(before.blocked)
        assertEquals(before, engine(store).tick(t("12:40")))
    }

    @Test
    fun `사전 경고는 재시작 뒤에도 한 번만 낸다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        open("game", t("09:00"))
        assertNull(engine.state(t("11:29")).warningMinutes)
        assertEquals(30, engine.state(t("11:30")).warningMinutes)
        assertNull(engine.state(t("11:30:01")).warningMinutes)
        assertNull(engine(store).state(t("11:30:02")).warningMinutes)
        assertEquals(5, engine(store).state(t("11:55")).warningMinutes)
    }

    @Test
    fun `사용일이 바뀌면 0에서 시작하고 끝난 사용일을 기록한다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        use("game", t("09:00"), t("12:30"))
        open("game", t("23:30"))
        assertTrue(engine.state(t("23:40")).blocked)
        source.events += ScreenOff(t("23:50"))
        val state = engine.state(t("04:00", date = 21))
        assertEquals(Duration.ZERO, state.usage)
        assertFalse(state.blocked)
        assertEquals(DayRecord(today, minutes(230)), store.saved.history.last())
    }

    @Test
    fun `사용일이 바뀌면 사전 경고를 다시 낸다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        use("game", t("09:00"), t("11:30"))
        assertEquals(30, engine.state(t("11:30")).warningMinutes)
        engine.tick(t("04:00", date = 21))
        assertEquals(emptySet<Int>(), store.saved.firedWarnings)
        open("game", t("09:00", date = 21))
        assertEquals(30, engine.state(t("11:30", date = 21)).warningMinutes)
    }

    @Test
    fun `예약된 한도증가변경은 다음 사용일에 적용된다`() = runTest {
        val pending = LimitState(hours(3), PendingLimit(hours(4), t("04:00", date = 21)))
        val store = FakeStore(setUp.copy(limit = pending))
        val engine = engine(store)
        assertEquals(hours(3), engine.state(t("03:59", date = 21)).limit)
        assertEquals(hours(4), engine.state(t("04:00", date = 21)).limit)
        assertEquals(LimitState(hours(4), null), store.saved.limit)
    }

    @Test
    fun `예약된 예외추가변경은 다음 사용일에 적용된다`() = runTest {
        val changes = ExemptRules.add(setUp.exemptChanges, "bank", t("12:00"), kst)
        val engine = engine(FakeStore(setUp.copy(exemptChanges = changes)))
        open("bank", t("03:00", date = 21))
        assertEquals(minutes(30), engine.state(t("03:30", date = 21)).usage)
        assertEquals(Duration.ZERO, engine.state(t("05:00", date = 21)).usage)
    }

    @Test
    fun `꺼진 채 지난 사용일들의 기록을 채운다`() = runTest {
        val store = FakeStore(setUp)
        use("game", t("09:00", date = 17), t("10:00", date = 17))
        use("game", t("09:00", date = 18), t("11:00", date = 18))
        use("game", t("23:00", date = 19), t("05:00", date = 20))
        assertEquals(hours(1), engine(store).state(t("12:00")).usage)
        val history = store.saved.history.associate { it.key.dayOfMonth to it.usage }
        assertEquals((13..19).toList(), store.saved.history.map { it.key.dayOfMonth })
        assertEquals(listOf(hours(1), hours(2), hours(5)), listOf(17, 18, 19).map { history[it] })
    }

    @Test
    fun `기록은 최근 7 사용일만 남기고 이미 있는 기록은 바꾸지 않는다`() = runTest {
        val old = (10..19).map { DayRecord(LocalDate.of(2026, 12, it), minutes(it.toLong())) }
        val store = FakeStore(setUp.copy(history = old))
        engine(store).tick(t("12:00"))
        assertEquals(old.takeLast(7), store.saved.history)
    }

    @Test
    fun `예외제거변경 전에 쓴 시간은 끝난 사용일의 기록에도 넣지 않는다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        use("maps", t("09:00"), t("10:00"))
        store.update { it.copy(exemptChanges = ExemptRules.remove(it.exemptChanges, "maps", t("10:00"))) }
        use("maps", t("11:00"), t("11:20"))
        assertEquals(minutes(20), engine.state(t("12:00")).usage)

        // 전환하는 날에 읽지 못해 하루 늦게 채워도 같다.
        source.denied = true
        engine.tick(t("12:00", date = 21))
        source.denied = false
        engine.tick(t("12:00", date = 22))
        assertEquals(minutes(20), store.saved.history.single { it.key == today }.usage)
    }

    @Test
    fun `기록을 채우는 데 더는 필요 없는 예외 변경은 지운다`() = runTest {
        val changes = listOf(
            ExemptChange(Instant.EPOCH, setOf("maps")),
            ExemptChange(t("12:00", date = 11), setOf("maps", "bank")),
            ExemptChange(t("20:00", date = 12), emptySet()),
        )
        val store = FakeStore(setUp.copy(exemptChanges = changes))
        engine(store).tick(t("12:00"))
        assertEquals(changes.drop(1), store.saved.exemptChanges)
    }

    @Test
    fun `권한이 꺼지면 차단 상태를 유지하고 돌아오면 다시 덮는다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        engine.tick(t("12:00"))

        source.denied = true
        val denied = engine.state(t("12:10"))
        assertFalse(denied.measuring)
        assertTrue(denied.blocked)
        assertFalse(denied.cover)
        assertFalse(denied.pushOut)
        assertEquals(hours(3), denied.usage)
        assertEquals(Duration.ZERO, denied.remaining)

        source.denied = false
        val restored = engine.state(t("12:20"))
        assertTrue(restored.measuring)
        assertTrue(restored.blocked)
        assertTrue(restored.cover)
        assertEquals(minutes(200), restored.usage)
    }

    @Test
    fun `한도 전에 권한이 꺼지면 마지막으로 계산한 사용 시간을 쓴다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        engine.tick(t("10:00"))
        source.denied = true
        val state = engine.state(t("15:00"))
        assertFalse(state.measuring)
        assertFalse(state.blocked)
        assertEquals(hours(1), state.usage)
        assertEquals(hours(2), state.remaining)
    }

    @Test
    fun `권한이 꺼진 채 엔진을 새로 만들어도 차단 상태를 유지한다`() = runTest {
        source.denied = true
        val blocked = engine(FakeStore(setUp.copy(lastBlockedDay = t("04:00")))).state(t("12:00"))
        assertFalse(blocked.measuring)
        assertTrue(blocked.blocked)
        assertEquals(hours(3), blocked.usage)
        assertEquals(Duration.ZERO, blocked.remaining)
    }

    @Test
    fun `읽지 못한 채 엔진을 새로 만들면 사용 시간을 모르고 다시 읽으면 안다`() = runTest {
        source.denied = true
        val engine = engine(FakeStore(setUp.copy(lastBlockedDay = t("04:00", date = 19))))
        open("game", t("09:00"))
        val unknown = engine.state(t("10:00"))
        assertFalse(unknown.measuring)
        assertFalse(unknown.blocked)
        assertNull(unknown.usage)
        assertNull(unknown.remaining)

        source.denied = false
        val known = engine.state(t("10:30"))
        assertEquals(minutes(90), known.usage)
        assertEquals(minutes(90), known.remaining)
    }

    @Test
    fun `사용 시간을 모르는 동안에는 사전 경고를 내지 않고 알게 되면 낸다`() = runTest {
        source.denied = true
        val store = FakeStore(setUp.copy(limit = LimitState(minutes(30), null)))
        val engine = engine(store)
        open("game", t("09:00"))
        assertNull(engine.state(t("09:01")).warningMinutes)
        assertEquals(emptySet<Int>(), store.saved.firedWarnings)

        source.denied = false
        assertEquals(30, engine.state(t("09:02")).warningMinutes)
    }

    @Test
    fun `권한이 꺼진 채 사용일이 바뀌면 기록을 만들지 않고 전날 사용 시간을 넘기지 않는다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        open("game", t("09:00"))
        engine.tick(t("12:00"))
        source.denied = true
        val state = engine.state(t("04:00", date = 21))
        assertFalse(state.measuring)
        assertFalse(state.blocked)
        assertNull(state.usage)
        assertNull(state.remaining)
        assertTrue(store.saved.history.none { it.key == today })
    }

    @Test
    fun `예외제거변경은 다음 판단부터 반영된다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        open("maps", t("09:00"))
        assertEquals(Duration.ZERO, engine.state(t("10:00")).usage)
        store.update { it.copy(exemptChanges = ExemptRules.remove(it.exemptChanges, "maps", t("10:00"))) }
        assertEquals(minutes(20), engine.state(t("10:20")).usage)
    }

    @Test
    fun `역할이 바뀌면 다음 판단부터 반영되고 이미 시작된 차단은 풀리지 않는다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        assertTrue(engine.state(t("12:00")).cover)
        roles = roles.copy(alwaysExempt = setOf("game"))
        val state = engine.state(t("12:01"))
        assertEquals(Duration.ZERO, state.usage)
        assertTrue(state.blocked)
        assertFalse(state.cover)
    }

    @Test
    fun `차단 중 예외제거변경은 바로 덮고 예외추가변경은 예약만 된다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        open("game", t("09:00"))
        switch("game", "maps", t("12:01"))
        assertFalse(engine.state(t("12:02")).cover)
        store.update { it.copy(exemptChanges = ExemptRules.remove(it.exemptChanges, "maps", t("12:03"))) }
        assertTrue(engine.state(t("12:04")).cover)
        store.update { it.copy(exemptChanges = ExemptRules.add(it.exemptChanges, "maps", t("12:05"), kst)) }
        assertTrue(engine.state(t("12:06")).cover)
    }

    @Test
    fun `한도감소변경은 다음 판단부터 반영된다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        open("game", t("09:00"))
        assertFalse(engine.state(t("11:00")).blocked)
        store.update { it.copy(limit = LimitState(hours(1), null)) }
        val state = engine.state(t("11:01"))
        assertEquals(hours(1), state.limit)
        assertTrue(state.cover)
    }

    @Test
    fun `차단된 뒤 다시 계산한 사용 시간이 일일 한도보다 작아져도 남은 시간은 0이고 사전 경고를 내지 않는다`() = runTest {
        val engine = engine(FakeStore(setUp))
        use("web", t("08:00"), t("10:40"))
        open("game", t("10:40"))
        assertTrue(engine.state(t("11:00")).blocked)
        roles = roles.copy(alwaysExempt = setOf("game"))
        val state = engine.state(t("11:01"))
        assertEquals(minutes(160), state.usage)
        assertEquals(Duration.ZERO, state.remaining)
        assertTrue(state.blocked)
        assertNull(state.warningMinutes)
    }

    @Test
    fun `이어서 판단할 때는 마지막으로 읽은 뒤의 이벤트만 읽는다`() = runTest {
        val engine = engine(FakeStore(setUp))
        engine.tick(t("12:00"))
        source.requests.clear()
        engine.tick(t("12:01"))
        assertEquals(listOf(t("12:00") to t("12:01")), source.requests)
    }

    @Test
    fun `사용일을 바꾸는 사이에 화면이 바꾼 설정을 덮어쓰지 않는다`() = runTest {
        val store = FakeStore(setUp)
        val removed = ExemptRules.remove(setUp.exemptChanges, "maps", t("11:59"))
        store.beforeNextUpdate = { it.copy(limit = LimitState(hours(1), null), exemptChanges = removed) }
        assertEquals(hours(1), engine(store).state(t("12:00")).limit)
        assertEquals(removed, store.saved.exemptChanges)
    }

    @Test
    fun `예약을 적용하는 사이에 한 한도감소변경을 덮어쓰지 않는다`() = runTest {
        val pending = LimitState(hours(3), PendingLimit(hours(4), t("04:00", date = 21)))
        val store = FakeStore(setUp.copy(limit = pending))
        val engine = engine(store)
        zone = newYork
        engine.tick(t("03:59", date = 21))
        store.beforeNextUpdate = { it.copy(limit = LimitState(hours(1), null)) }
        engine.tick(t("04:00", date = 21))
        assertEquals(hours(1), engine.state(t("04:01", date = 21)).limit)
    }

    @Test
    fun `시계가 뒤로 가도 계속 측정한다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("09:00"))
        engine.tick(t("11:00"))
        val state = engine.state(t("10:00"))
        assertTrue(state.measuring)
        assertEquals(hours(1), state.usage)
        assertTrue(engine.state(t("10:00")).measuring)
    }

    @Test
    fun `시간대가 바뀌면 새 시간대의 사용일로 판단한다`() = runTest {
        val engine = engine(FakeStore(setUp))
        open("game", t("11:00"))
        engine.tick(t("12:00"))
        zone = newYork
        val state = engine.state(t("12:30"))
        assertEquals(LocalDate.of(2026, 12, 19), state.day.key)
        assertEquals(Instant.parse("2026-12-19T09:00:00Z"), state.day.start)
        assertEquals(minutes(90), state.usage)
    }

    @Test
    fun `시간대가 바뀌어 날짜가 같아도 새 사용일이면 차단을 이어 가지 않는다`() = runTest {
        val store = FakeStore(setUp)
        use("game", t("04:00"), t("08:00"))
        assertTrue(engine(store).state(t("08:00")).blocked)
        zone = newYork
        val state = engine(store).state(t("01:00", date = 21)) // 뉴욕 12-20 11:00
        assertEquals(today, state.day.key)
        assertEquals(Duration.ZERO, state.usage)
        assertFalse(state.blocked)
    }

    @Test
    fun `시간대가 바뀌어 날짜가 같아도 새 사용일이면 사전 경고를 다시 낸다`() = runTest {
        val store = FakeStore(setUp)
        use("game", t("05:00"), t("07:30"))
        assertEquals(30, engine(store).state(t("07:30")).warningMinutes)
        zone = newYork
        use("game", t("01:00", date = 21), t("03:30", date = 21))
        assertEquals(30, engine(store).state(t("03:30", date = 21)).warningMinutes)
    }

    @Test
    fun `시계가 앞으로 갔다 돌아오면 끝나지 않은 사용일의 기록을 버리고 끝난 뒤 다시 채운다`() = runTest {
        val store = FakeStore(setUp)
        val engine = engine(store)
        use("game", t("09:00"), t("10:00"))
        engine.tick(t("12:00", date = 25))
        engine.tick(t("12:00"))
        assertEquals((13..19).toList(), store.saved.history.map { it.key.dayOfMonth })
        use("game", t("13:00"), t("14:30"))
        engine.tick(t("04:00", date = 21))
        assertEquals(DayRecord(today, minutes(150)), store.saved.history.last())
    }

    @Test
    fun `읽지 못하는 동안에도 7 사용일보다 오래된 기록은 지운다`() = runTest {
        val old = (4..14).map { DayRecord(LocalDate.of(2026, 12, it), hours(1)) }
        val store = FakeStore(setUp.copy(history = old))
        source.denied = true
        engine(store).tick(t("12:00"))
        assertEquals(listOf(13, 14), store.saved.history.map { it.key.dayOfMonth })
    }

    @Test
    fun `시간대가 바뀌어 예약 시각이 사용일 도중에 와도 그때 한도를 적용한다`() = runTest {
        val pending = LimitState(hours(3), PendingLimit(hours(4), t("04:00", date = 21)))
        val store = FakeStore(setUp.copy(limit = pending))
        val engine = engine(store)
        zone = newYork
        assertEquals(hours(3), engine.state(t("03:59", date = 21)).limit)
        assertEquals(hours(4), engine.state(t("04:00", date = 21)).limit)
        assertEquals(LimitState(hours(4), null), store.saved.limit)
        assertEquals(hours(4), engine(store).state(t("04:01", date = 21)).limit)
    }

    @Test
    fun `사용일 도중에 한도증가변경이 적용되면 새 한도에 맞춰 사전 경고를 다시 낸다`() = runTest {
        val pending = LimitState(hours(3), PendingLimit(hours(4), t("04:00", date = 21)))
        val engine = engine(FakeStore(setUp.copy(limit = pending)))
        zone = newYork
        open("game", t("01:00", date = 21))
        assertEquals(30, engine.state(t("03:30", date = 21)).warningMinutes)
        assertEquals(5, engine.state(t("03:55", date = 21)).warningMinutes)
        assertNull(engine.state(t("04:00", date = 21)).warningMinutes)
        assertEquals(30, engine.state(t("04:30", date = 21)).warningMinutes)
        assertEquals(5, engine.state(t("04:55", date = 21)).warningMinutes)
    }
}

private class FakeStore(var saved: Persisted) : SettingsStore {
    /** 다음 저장 직전에 다른 곳에서 일어난 설정 변경. */
    var beforeNextUpdate: (Persisted) -> Persisted = { it }

    override suspend fun load(): Persisted = saved

    override suspend fun update(transform: (Persisted) -> Persisted) {
        val changed = beforeNextUpdate(saved)
        beforeNextUpdate = { it }
        saved = transform(changed)
    }
}

/** 안드로이드처럼 [from, to)의 이벤트를 돌려주고, 빈 구간이면 `null`을 돌려준다. */
private class FakeSource : EventSource {
    val events = mutableListOf<UsageEvent>()
    val requests = mutableListOf<Pair<Instant, Instant>>()
    var denied = false

    override fun events(from: Instant, to: Instant): List<UsageEvent>? {
        requests += from to to
        return if (denied || from >= to) null else events.filter { it.time >= from && it.time < to }
    }
}
