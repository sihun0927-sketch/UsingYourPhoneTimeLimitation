package app.phonelimit.core

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitInputTest {
    private fun minutes(n: Long) = Duration.ofMinutes(n)

    private fun checkAccepted(hours: String, minutes: String, limit: Duration) {
        assertEquals(limit, LimitInput(hours, minutes).limit)
        assertNull(LimitInput(hours, minutes).rejection)
    }

    private fun checkRejected(hours: String, minutes: String, rejection: LimitRejection) {
        assertEquals(rejection, LimitInput(hours, minutes).rejection)
        assertNull(LimitInput(hours, minutes).limit)
    }

    @Test
    fun `두 칸을 더해 1분 단위의 일일 한도로 읽는다`() {
        checkAccepted("2", "40", minutes(160))
        checkAccepted("2", "41", minutes(161))
    }

    @Test
    fun `빈 칸은 0으로 본다`() {
        checkAccepted("", "30", minutes(30))
        checkAccepted("3", "", minutes(180))
        checkRejected("", "", LimitRejection.TOO_SHORT)
    }

    @Test
    fun `15분부터 24시간까지 받는다`() {
        checkRejected("0", "14", LimitRejection.TOO_SHORT)
        checkAccepted("0", "15", minutes(15))
        checkAccepted("24", "0", minutes(1440))
        checkRejected("24", "1", LimitRejection.TOO_LONG)
    }

    @Test
    fun `분 칸이 60 이상이면 합이 범위 안이어도 거절한다`() {
        checkAccepted("0", "59", minutes(59))
        checkRejected("0", "60", LimitRejection.MINUTES_TOO_LARGE)
        checkRejected("25", "75", LimitRejection.MINUTES_TOO_LARGE)
    }

    @Test
    fun `시간 칸에 아무리 큰 수를 쳐도 24시간보다 큰 것으로 거절한다`() {
        checkRejected("99999999999999999999", "0", LimitRejection.TOO_LONG)
    }

    @Test
    fun `숫자가 아닌 글자는 입력되지 않는다`() {
        assertEquals(LimitInput("12", "0"), LimitInput("1", "0").withHours("1시2"))
        assertEquals(LimitInput("1", "5"), LimitInput("1", "5").withMinutes("5."))
    }

    @Test
    fun `분 칸은 두 자리까지만 쳐진다`() {
        assertEquals(LimitInput("1", "40"), LimitInput("1", "40").withMinutes("405"))
        assertEquals(LimitInput("100", "0"), LimitInput("10", "0").withHours("100"))
    }

    @Test
    fun `0만 있는 칸에 이어 치면 앞의 0이 빠진다`() {
        val typed = LimitInput("0", "0").withMinutes("04")
        assertEquals(LimitInput("0", "4"), typed)
        assertEquals(LimitInput("0", "40"), typed.withMinutes("40"))
        assertEquals(LimitInput("0", "0"), typed.withMinutes("0"))
        assertEquals(LimitInput("0", ""), typed.withMinutes(""))
    }

    @Test
    fun `일일 한도를 두 칸의 글자로 바꾼다`() {
        assertEquals(LimitInput("2", "40"), LimitInput.of(minutes(160)))
        assertEquals(LimitInput("24", "0"), LimitInput.of(minutes(1440)))
    }

    @Test
    fun `15분 단추는 두 칸의 값을 15분씩 바꾼다`() {
        assertEquals(LimitInput("2", "55"), LimitInput("2", "40").increased())
        assertEquals(LimitInput("3", "10"), LimitInput("2", "55").increased())
        assertEquals(LimitInput("2", "25"), LimitInput("2", "40").decreased())
        assertEquals(LimitInput("0", "15"), LimitInput("", "30").decreased())
    }

    @Test
    fun `15분 단추는 허용 범위를 벗어나지 않는다`() {
        assertNull(LimitInput("0", "29").decreased())
        assertNull(LimitInput("23", "46").increased())
        assertEquals(LimitInput("24", "0"), LimitInput("23", "45").increased())
    }

    @Test
    fun `받을 수 없는 값에서는 15분 단추를 쓸 수 없다`() {
        listOf(LimitInput("0", "10"), LimitInput("24", "5"), LimitInput("2", "75")).forEach {
            assertNull(it.decreased())
            assertNull(it.increased())
        }
    }
}
