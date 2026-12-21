package app.phonelimit.text

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTextTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val newYork = ZoneId.of("America/New_York")
    private val reset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST, 12-20 14:00 뉴욕

    @Test
    fun `시간은 시간과 분으로 적는다`() {
        assertEquals("0시간 0분", formatDuration(Duration.ZERO))
        assertEquals("2시간 5분", formatDuration(Duration.ofMinutes(125)))
        assertEquals("24시간 0분", formatDuration(Duration.ofHours(24)))
    }

    @Test
    fun `시각은 받은 시간대의 현지 시각으로 적는다`() {
        assertEquals("04:00", formatTime(reset, kst))
        assertEquals("14:00", formatTime(reset, newYork))
    }

    @Test
    fun `적용 시각이 오늘이면 오늘로, 아니면 내일로 적는다`() {
        assertEquals("오늘 04:00", formatDayAndTime(reset, LocalDate.of(2026, 12, 21), kst))
        assertEquals("내일 04:00", formatDayAndTime(reset, LocalDate.of(2026, 12, 20), kst))
    }

    @Test
    fun `적용 시각이 오늘인지는 받은 시간대의 날짜로 가른다`() {
        assertEquals("오늘 14:00", formatDayAndTime(reset, LocalDate.of(2026, 12, 20), newYork))
    }
}
