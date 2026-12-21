package app.phonelimit.core

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class CeilToMinutesTest {
    @Test
    fun `1분이 안 되는 나머지는 1분으로 올림한다`() {
        assertEquals(Duration.ofMinutes(30), Duration.ofMinutes(29).plusSeconds(59).ceilToMinutes())
        assertEquals(Duration.ofMinutes(1), Duration.ofSeconds(1).ceilToMinutes())
    }

    @Test
    fun `분으로 떨어지면 그대로다`() {
        assertEquals(Duration.ofMinutes(30), Duration.ofMinutes(30).ceilToMinutes())
        assertEquals(Duration.ZERO, Duration.ZERO.ceilToMinutes())
    }

    @Test
    fun `올림한 남은 시간은 분으로 내린 사용 시간과 더하면 일일 한도가 된다`() {
        // 한도 3시간에서 1시간 0분 30초를 썼다. 사용 시간은 1시간 0분으로 보인다.
        assertEquals(Duration.ofHours(2), Duration.ofSeconds(7170).ceilToMinutes())
    }
}
