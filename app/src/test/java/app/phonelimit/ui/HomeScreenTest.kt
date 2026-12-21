package app.phonelimit.ui

import app.phonelimit.core.DayRecord
import java.time.Duration
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeScreenTest {
    private fun day(date: Int) = LocalDate.of(2026, 12, date)

    private fun minutes(n: Long) = Duration.ofMinutes(n)

    @Test
    fun `지난 7 사용일을 오래된 것부터 보여 주고 기록이 없거나 0분인 날은 비운다`() {
        val history = listOf(DayRecord(day(15), minutes(90)), DayRecord(day(20), Duration.ZERO))
        assertEquals(
            listOf(
                PastDay(day(14), null),
                PastDay(day(15), minutes(90)),
                PastDay(day(16), null),
                PastDay(day(17), null),
                PastDay(day(18), null),
                PastDay(day(19), null),
                PastDay(day(20), null),
            ),
            pastDays(today = day(21), history),
        )
    }

    @Test
    fun `이번 사용일과 7 사용일보다 오래된 기록은 보여 주지 않는다`() {
        val history = listOf(DayRecord(day(13), minutes(90)), DayRecord(day(21), minutes(10)))
        assertEquals(List(7) { null }, pastDays(today = day(21), history).map { it.usage })
    }

    @Test
    fun `남은 시간은 분으로 올림해 사용 시간과 더하면 일일 한도가 된다`() {
        // 한도 3시간에서 1시간 0분 30초를 썼다. 사용 시간은 1시간 0분으로 보인다.
        assertEquals(minutes(120), shownRemaining(Duration.ofSeconds(7170)))
    }

    @Test
    fun `남은 시간이 분으로 떨어지면 그대로 보여 준다`() {
        assertEquals(minutes(30), shownRemaining(minutes(30)))
        assertEquals(Duration.ZERO, shownRemaining(Duration.ZERO))
    }

    @Test
    fun `띠는 꺼진 권한에 따라 다른 문구를 보여 준다`() {
        val allOn = PermissionStatus(usageAccess = true, overlay = true, notifications = true, battery = true)
        fun banner(status: PermissionStatus) = status.problem?.message
        assertEquals("측정이 멈췄습니다", banner(allOn.copy(usageAccess = false)))
        assertEquals("차단 화면을 띄울 수 없습니다", banner(allOn.copy(overlay = false)))
        assertEquals("사전 경고를 보낼 수 없습니다", banner(allOn.copy(notifications = false)))
    }

    @Test
    fun `필수 권한이 모두 켜져 있으면 배터리 최적화 제외가 꺼져 있어도 띠가 없다`() {
        assertNull(PermissionStatus(usageAccess = true, overlay = true, notifications = true, battery = false).problem)
    }
}
