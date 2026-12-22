package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-20T06:00:00Z") // 15:00 KST
    private val nextReset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST

    /** 일일 한도 3시간, 예외 앱 maps로 첫 설정을 마친 상태. */
    private val setUp = Persisted(
        onboarded = true,
        limit = LimitState(hours(3), null),
        exemptChanges = listOf(ExemptChange(Instant.EPOCH, setOf("maps"))),
    )

    private val threeHours = LimitState(hours(3), null)
    private val fourHoursPending = LimitState(hours(3), PendingLimit(hours(4), nextReset))

    private class FakeStore(var saved: Persisted) : SettingsStore {
        override suspend fun load() = saved

        override suspend fun update(transform: (Persisted) -> Persisted) {
            saved = transform(saved)
        }
    }

    private fun hours(n: Long) = Duration.ofHours(n)

    private fun minutes(n: Long) = Duration.ofMinutes(n)

    private fun repository(store: SettingsStore) = SettingsRepository(store, { now }, { kst })

    private fun FakeStore.exemptAt(t: Instant) = ExemptTimeline(saved.exemptChanges).at(t)

    @Test
    fun `첫 설정의 값은 즉시 유효하다`() = runTest {
        val store = FakeStore(Persisted())
        repository(store).completeOnboarding(hours(3), setOf("maps"))
        assertTrue(store.saved.onboarded)
        assertEquals(LimitState(hours(3), null), store.saved.limit)
        assertEquals(setOf("maps"), store.exemptAt(Instant.EPOCH.plusSeconds(1)))
    }

    @Test
    fun `첫 설정을 다시 밟아도 바뀌지 않는다`() = runTest {
        val store = FakeStore(setUp)
        repository(store).completeOnboarding(hours(5), emptySet())
        assertEquals(setUp, store.saved)
    }

    @Test
    fun `첫 설정은 표시가 있고 일일 한도도 있어야 마친 것이다`() {
        assertTrue(setUp.onboardingCompleted())
        assertFalse(Persisted().onboardingCompleted())
        assertFalse(setUp.copy(onboarded = false).onboardingCompleted())
        assertFalse(setUp.copy(limit = null).onboardingCompleted())
    }

    @Test
    fun `일일 한도가 없으면 첫 설정을 마칠 수 있다`() = runTest {
        val store = FakeStore(setUp.copy(limit = null))
        repository(store).completeOnboarding(hours(3), setOf("maps"))
        assertEquals(setUp, store.saved)
    }

    /** 화면이 안내에 쓰는 [requested]의 분류가 [change]이고, 저장하면 [saved]가 되는지 확인한다. */
    private fun checkLimitChange(
        state: LimitState,
        requested: Duration,
        change: LimitChange,
        saved: LimitState,
        at: Instant = now,
    ) = runTest {
        val store = FakeStore(setUp.copy(limit = state))
        assertEquals(change, SettingsRepository.current(store.saved, at, kst)?.limitChange(requested)?.change)
        SettingsRepository(store, { at }, { kst }).changeLimit(requested)
        assertEquals(saved, store.saved.limit)
    }

    @Test
    fun `한도증가변경은 다음 사용일부터 적용된다`() {
        checkLimitChange(threeHours, hours(4), LimitChange.FROM_NEXT_DAY, saved = fourHoursPending)
        checkLimitChange(
            fourHoursPending,
            hours(5),
            LimitChange.FROM_NEXT_DAY,
            saved = LimitState(hours(3), PendingLimit(hours(5), nextReset)),
        )
    }

    @Test
    fun `한도감소변경은 즉시 적용되고 예약도 지운다`() {
        checkLimitChange(threeHours, hours(2), LimitChange.IMMEDIATE, saved = LimitState(hours(2), null))
        checkLimitChange(fourHoursPending, hours(2), LimitChange.IMMEDIATE, saved = LimitState(hours(2), null))
    }

    @Test
    fun `지금과 같고 예약이 있으면 예약만 지운다`() {
        checkLimitChange(fourHoursPending, hours(3), LimitChange.CANCEL_PENDING_ONLY, saved = threeHours)
    }

    @Test
    fun `이미 예약된 값과 같으면 변화가 없고 예약도 그대로다`() {
        checkLimitChange(fourHoursPending, hours(4), LimitChange.NONE, saved = fourHoursPending)
    }

    @Test
    fun `지금과 같고 예약이 없으면 변화가 없다`() {
        checkLimitChange(threeHours, hours(3), LimitChange.NONE, saved = threeHours)
    }

    @Test
    fun `적용 시각이 지난 예약은 지금 값으로 보고 분류한다`() {
        val fourHours = LimitState(hours(4), null)
        checkLimitChange(fourHoursPending, hours(4), LimitChange.NONE, saved = fourHours, at = nextReset)
        checkLimitChange(fourHoursPending, hours(3), LimitChange.IMMEDIATE, saved = threeHours, at = nextReset)
    }

    @Test
    fun `범위 밖의 일일 한도로 바꾸면 저장하지 않고 이유를 돌려준다`() = runTest {
        val store = FakeStore(setUp.copy(limit = fourHoursPending))
        assertEquals(LimitRejection.TOO_SHORT, repository(store).changeLimit(minutes(14)))
        assertEquals(LimitRejection.TOO_LONG, repository(store).changeLimit(minutes(1441)))
        assertEquals(setUp.copy(limit = fourHoursPending), store.saved)
    }

    @Test
    fun `범위의 양 끝은 저장한다`() = runTest {
        val store = FakeStore(setUp)
        assertNull(repository(store).changeLimit(minutes(15)))
        assertEquals(LimitState(minutes(15), null), store.saved.limit)
        assertNull(repository(store).changeLimit(hours(24)))
        assertEquals(LimitState(minutes(15), PendingLimit(hours(24), nextReset)), store.saved.limit)
    }

    @Test
    fun `범위 밖의 일일 한도로는 첫 설정을 마치지 않고 이유를 돌려준다`() = runTest {
        val store = FakeStore(Persisted())
        assertEquals(LimitRejection.TOO_SHORT, repository(store).completeOnboarding(minutes(14), setOf("maps")))
        assertEquals(LimitRejection.TOO_LONG, repository(store).completeOnboarding(minutes(1441), setOf("maps")))
        assertEquals(Persisted(), store.saved)
    }

    @Test
    fun `예약된 한도증가변경을 취소하면 지금 한도가 이어진다`() = runTest {
        val store = FakeStore(setUp.copy(limit = fourHoursPending))
        repository(store).cancelPendingLimit()
        assertEquals(LimitState(hours(3), null), store.saved.limit)
    }

    @Test
    fun `적용 시각이 지난 한도증가변경은 취소되지 않는다`() = runTest {
        val store = FakeStore(setUp.copy(limit = LimitState(hours(3), PendingLimit(hours(4), now))))
        repository(store).cancelPendingLimit()
        assertEquals(LimitState(hours(4), null), store.saved.limit)
    }

    @Test
    fun `예외추가변경은 다음 사용일부터 적용된다`() = runTest {
        val store = FakeStore(setUp)
        repository(store).addExempt("bank")
        assertEquals(setOf("maps"), store.exemptAt(now))
        assertEquals(setOf("maps", "bank"), store.exemptAt(nextReset))
    }

    @Test
    fun `예약된 예외추가변경을 취소하면 다음 사용일에도 적용되지 않는다`() = runTest {
        val store = FakeStore(setUp)
        val repository = repository(store)
        repository.addExempt("bank")
        repository.cancelPendingExempt("bank")
        assertEquals(setOf("maps"), store.exemptAt(nextReset))
    }

    @Test
    fun `예외제거변경은 즉시 적용되고 그전의 예외는 남는다`() = runTest {
        val store = FakeStore(setUp)
        repository(store).removeExempt("maps")
        assertEquals(emptySet<String>(), store.exemptAt(now))
        assertEquals(setOf("maps"), store.exemptAt(now.minusSeconds(1)))
    }

    @Test
    fun `제안값은 평균의 80퍼센트를 15분 단위로 내린 값이다`() {
        assertEquals(minutes(285), suggestedLimit(hours(6)))
    }

    @Test
    fun `제안값은 허용 범위를 벗어나지 않는다`() {
        assertEquals(minutes(15), suggestedLimit(minutes(10)))
        assertEquals(hours(24), suggestedLimit(hours(40)))
    }

    @Test
    fun `평균을 모르면 3시간을 제안한다`() {
        assertEquals(hours(3), suggestedLimit(null))
    }
}
