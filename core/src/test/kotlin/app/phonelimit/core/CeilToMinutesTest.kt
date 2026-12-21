package app.phonelimit.core

import java.time.Duration
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class CeilToMinutesTest {
    @Test
    fun `1분이 안 되는 나머지는 1분으로 올림한다`() {
        assertEquals(Duration.ofMinutes(30), Duration.ofMinutes(29).plusSeconds(59).ceilToMinutes())
        assertEquals(Duration.ofMinutes(1), Duration.ofSeconds(1).ceilToMinutes())
        assertEquals(Duration.ofMinutes(1), Duration.ofMillis(1).ceilToMinutes())
    }

    @Test
    fun `분으로 떨어지면 그대로다`() {
        assertEquals(Duration.ofMinutes(30), Duration.ofMinutes(30).ceilToMinutes())
        assertEquals(Duration.ZERO, Duration.ZERO.ceilToMinutes())
    }

    @Test
    fun `올림한 남은 시간은 분으로 내린 사용 시간과 더하면 일일 한도가 된다`() {
        val limit = Duration.ofHours(3)
        val usage = Duration.ofMinutes(60).plusSeconds(30)
        assertEquals(limit, usage.truncatedTo(ChronoUnit.MINUTES) + (limit - usage).ceilToMinutes())
    }
}
