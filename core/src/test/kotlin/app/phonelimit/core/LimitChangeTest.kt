package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** 화면이 안내에 쓰는 분류와, 그 요청을 실제로 저장한 결과. */
class LimitChangeTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-20T06:00:00Z") // 12-20 15:00 KST
    private val nextReset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST

    private fun hours(n: Long) = Duration.ofHours(n)

    private val threeHours = LimitState(hours(3), null)
    private val fourHoursPending = LimitState(hours(3), PendingLimit(hours(4), nextReset))

    private class FakeStore(var saved: Persisted) : SettingsStore {
        override suspend fun load() = saved

        override suspend fun update(transform: (Persisted) -> Persisted) {
            saved = transform(saved)
        }
    }

    /** [requested]의 분류가 [change]이고, 저장하면 [saved]가 되는지 확인한다. */
    private fun check(
        state: LimitState,
        requested: Duration,
        change: LimitChange,
        saved: LimitState,
        at: Instant = now,
    ) = runTest {
        val store = FakeStore(Persisted(onboarded = true, limit = state))
        assertEquals(change, SettingsRepository.current(store.saved, at, kst)?.limitChange(requested))
        SettingsRepository(store, { at }, { kst }).changeLimit(requested)
        assertEquals(saved, store.saved.limit)
    }

    @Test
    fun `한도증가변경은 다음 사용일부터 적용된다`() {
        check(threeHours, hours(4), LimitChange.FROM_NEXT_DAY, saved = fourHoursPending)
        check(
            fourHoursPending,
            hours(5),
            LimitChange.FROM_NEXT_DAY,
            saved = LimitState(hours(3), PendingLimit(hours(5), nextReset)),
        )
    }

    @Test
    fun `한도감소변경은 즉시 적용되고 예약도 지운다`() {
        check(threeHours, hours(2), LimitChange.IMMEDIATE, saved = LimitState(hours(2), null))
        check(fourHoursPending, hours(2), LimitChange.IMMEDIATE, saved = LimitState(hours(2), null))
    }

    @Test
    fun `지금과 같고 예약이 있으면 예약만 지운다`() {
        check(fourHoursPending, hours(3), LimitChange.CANCEL_PENDING_ONLY, saved = threeHours)
    }

    @Test
    fun `지금과 같고 예약이 없으면 변화가 없다`() {
        check(threeHours, hours(3), LimitChange.NONE, saved = threeHours)
    }

    @Test
    fun `적용 시각이 지난 예약은 지금 값으로 보고 분류한다`() {
        val fourHours = LimitState(hours(4), null)
        check(fourHoursPending, hours(4), LimitChange.NONE, saved = fourHours, at = nextReset)
        check(fourHoursPending, hours(3), LimitChange.IMMEDIATE, saved = threeHours, at = nextReset)
    }

    @Test
    fun `범위를 벗어난 값은 범위 안으로 맞춘 값으로 분류한다`() {
        val longest = LimitState(hours(24), null)
        val shortest = LimitState(Duration.ofMinutes(15), null)
        check(longest, hours(30), LimitChange.NONE, saved = longest)
        check(shortest, Duration.ofMinutes(1), LimitChange.NONE, saved = shortest)
    }
}
