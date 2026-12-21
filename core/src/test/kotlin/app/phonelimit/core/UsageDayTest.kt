package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageDayTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun `4시 직전은 전날의 사용일`() {
        val day = UsageDay.at(Instant.parse("2026-12-20T18:59:00Z"), kst) // 12-21 03:59 KST
        assertEquals(Instant.parse("2026-12-19T19:00:00Z"), day.start) // 12-20 04:00 KST
        assertEquals(Instant.parse("2026-12-20T19:00:00Z"), day.end)
        assertEquals(LocalDate.of(2026, 12, 20), day.key)
    }

    @Test
    fun `정확히 4시는 새 사용일`() {
        assertEquals(LocalDate.of(2026, 12, 21), UsageDay.at(Instant.parse("2026-12-20T19:00:00Z"), kst).key)
    }

    @Test
    fun `next와 previous는 이어진다`() {
        val day = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), kst)
        assertEquals(day.end, day.next(kst).start)
        assertEquals(day.start, day.previous(kst).end)
    }

    @Test
    fun `시간대가 바뀌면 새 시간대의 4시가 경계다`() {
        val day = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), newYork) // 12-19 22:00 EST
        assertEquals(Instant.parse("2026-12-19T09:00:00Z"), day.start)
    }

    @Test
    fun `서머타임이 시작되는 사용일은 현지 4시에서 4시까지 23시간이다`() {
        val day = UsageDay.at(Instant.parse("2026-03-08T07:30:00Z"), newYork) // 03-08 03:30 EDT
        assertEquals(LocalDate.of(2026, 3, 7), day.key)
        assertEquals(Instant.parse("2026-03-07T09:00:00Z"), day.start) // 04:00 EST
        assertEquals(Instant.parse("2026-03-08T08:00:00Z"), day.end) // 04:00 EDT
        assertEquals(Duration.ofHours(23), Duration.between(day.start, day.end))
    }

    @Test
    fun `서머타임이 끝나는 사용일은 현지 4시에서 4시까지 25시간이다`() {
        val day = UsageDay.at(Instant.parse("2026-11-01T08:30:00Z"), newYork) // 11-01 03:30 EST
        assertEquals(LocalDate.of(2026, 10, 31), day.key)
        assertEquals(Instant.parse("2026-10-31T08:00:00Z"), day.start) // 04:00 EDT
        assertEquals(Instant.parse("2026-11-01T09:00:00Z"), day.end) // 04:00 EST
        assertEquals(Duration.ofHours(25), Duration.between(day.start, day.end))
    }
}
