package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UsageDayStatusTest {
    private val counting = EngineState(
        day = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), ZoneId.of("Asia/Seoul")),
        usage = Duration.ofHours(1),
        limit = Duration.ofHours(3),
        remaining = Duration.ofHours(2),
        blocked = false,
        cover = false,
        warningMinutes = null,
        measuring = true,
        foreground = null,
    )
    private val blocked = counting.copy(usage = Duration.ofMinutes(200), remaining = Duration.ZERO, blocked = true)

    // 사용일은 다음 날 현지 시각 4시에 끝난다.
    private val dayEnd = Instant.parse("2026-12-20T19:00:00Z")

    @Test
    fun `판단이 아직 없으면 확인 중이다`() {
        assertEquals(UsageDayStatus.Checking, UsageDayStatus.of(null))
    }

    @Test
    fun `차단이 아니고 사용 시간을 모르면 알 수 없음이다`() {
        val unknown = counting.copy(usage = null, remaining = null, measuring = false)
        assertEquals(UsageDayStatus.Unknown, UsageDayStatus.of(unknown))
    }

    @Test
    fun `차단이 아니고 사용 시간을 알면 측정이 멈춰도 세는 중이다`() {
        val expected = UsageDayStatus.Counting(usage = Duration.ofHours(1), remaining = Duration.ofHours(2))
        assertEquals(expected, UsageDayStatus.of(counting))
        assertEquals(expected, UsageDayStatus.of(counting.copy(measuring = false)))
    }

    @Test
    fun `차단 중이면 마지막 사용 시간과 풀리는 시각을 담는다`() {
        val expected = UsageDayStatus.Blocked(usage = Duration.ofMinutes(200), until = dayEnd)
        assertEquals(expected, UsageDayStatus.of(blocked))
        assertEquals(expected, UsageDayStatus.of(blocked.copy(measuring = false)))
    }

    @Test
    fun `차단 중에 마지막 값이 없어 사용 시간이 일일 한도로 와도 그대로 담는다`() {
        val noLastUsage = blocked.copy(usage = blocked.limit, measuring = false)
        assertEquals(
            UsageDayStatus.Blocked(usage = Duration.ofHours(3), until = dayEnd),
            UsageDayStatus.of(noLastUsage),
        )
    }

    @Test
    fun `차단 중인데 사용 시간이 없으면 예외를 낸다`() {
        assertThrows(IllegalStateException::class.java) { UsageDayStatus.of(blocked.copy(usage = null)) }
    }

    @Test
    fun `사용 시간은 분으로 내리고 남은 시간은 분으로 올린다`() {
        fun status(usage: Duration, remaining: Duration) =
            UsageDayStatus.of(counting.copy(usage = usage, remaining = remaining))

        fun minutes(usage: Long, remaining: Long) =
            UsageDayStatus.Counting(Duration.ofMinutes(usage), Duration.ofMinutes(remaining))

        val hour = Duration.ofMinutes(60)
        val twoHours = Duration.ofMinutes(120)
        assertEquals(minutes(59, 121), status(hour.minusMillis(1), twoHours.plusMillis(1)))
        assertEquals(minutes(60, 120), status(hour, twoHours))
        assertEquals(minutes(60, 120), status(hour.plusMillis(1), twoHours.minusMillis(1)))
        assertEquals(minutes(179, 1), status(Duration.ofMinutes(180).minusMillis(1), Duration.ofMillis(1)))
    }

    @Test
    fun `차단 중의 사용 시간도 분으로 내린다`() {
        assertEquals(
            UsageDayStatus.Blocked(usage = Duration.ofMinutes(200), until = dayEnd),
            UsageDayStatus.of(blocked.copy(usage = Duration.ofMinutes(201).minusMillis(1))),
        )
    }
}
