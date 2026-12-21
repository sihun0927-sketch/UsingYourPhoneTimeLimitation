package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LimitRulesTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-20T06:00:00Z") // 12-20 15:00 KST
    private val nextReset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST

    private fun hours(n: Long) = Duration.ofHours(n)

    private val threeHours = LimitState(hours(3), null)
    private val fourHoursPending = LimitState(hours(3), PendingLimit(hours(4), nextReset))

    @Test
    fun `한도증가변경은 다음 사용일부터 적용되도록 예약된다`() {
        assertEquals(fourHoursPending, LimitRules.change(threeHours, hours(4), now, kst))
    }

    @Test
    fun `예약된 한도증가변경은 초기화 시각에 적용된다`() {
        assertEquals(fourHoursPending, LimitRules.resolve(fourHoursPending, nextReset.minusSeconds(1)))
        assertEquals(LimitState(hours(4), null), LimitRules.resolve(fourHoursPending, nextReset))
    }

    @Test
    fun `한도감소변경은 즉시 적용된다`() {
        assertEquals(LimitState(hours(2), null), LimitRules.change(threeHours, hours(2), now, kst))
    }

    @Test
    fun `예약이 있어도 한도감소변경을 하면 예약이 사라진다`() {
        assertEquals(LimitState(hours(2), null), LimitRules.change(fourHoursPending, hours(2), now, kst))
    }

    @Test
    fun `현재 값으로 되돌리면 예약이 취소된다`() {
        assertEquals(threeHours, LimitRules.change(fourHoursPending, hours(3), now, kst))
    }

    @Test
    fun `예약을 취소하면 현재 값만 남는다`() {
        assertEquals(threeHours, LimitRules.cancelPending(fourHoursPending))
    }

    @Test
    fun `범위를 벗어난 값은 범위 안으로 맞춘다`() {
        assertEquals(Duration.ofMinutes(15), LimitRules.change(threeHours, Duration.ofMinutes(1), now, kst).current)
        assertEquals(hours(24), LimitRules.change(threeHours, hours(30), now, kst).pending!!.value)
    }

    @Test
    fun `적용 시각이 지난 예약은 적용된 값으로 보고 바꾼다`() {
        val state = LimitRules.change(fourHoursPending, Duration.ofMinutes(210), nextReset, kst)
        assertEquals(LimitState(Duration.ofMinutes(210), null), state)
    }
}
